package no.kasseth.ttlauncher.feature.traffic

import android.content.Context
import android.os.SystemClock
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertCentre
import no.kasseth.ttlauncher.feature.alerts.AlertLevel
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.maps.Guidance
import no.kasseth.ttlauncher.feature.maps.GuidanceRoute
import no.kasseth.ttlauncher.feature.radio.fetchText
import no.kasseth.ttlauncher.feature.road.RoadState
import no.kasseth.ttlauncher.feature.road.RoadTracker
import no.kasseth.ttlauncher.feature.road.roadAhead
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.NvdbClient
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private const val Tag = "RoadMessages"

/** While parked the messages are fetched this seldom; they are fetched again at once on driving off. */
private const val ParkedIntervalMillis = 30 * 60_000L

/** The car counts as driving for this long after it last moved faster than [DrivingMps]. */
private const val DrivingForMillis = 3 * 60_000L
private const val DrivingMps = 3f

/** After a failed fetch, the next try comes this soon. */
private const val RetryMillis = 60_000L

/** At most this many NVDB lookups each second, so a new box does not send a burst of requests. */
private const val LookUpsPerTick = 4

/** A failed NVDB lookup is not tried again for this long. */
private const val LookUpRetryMillis = 5 * 60_000L

/** The road messages are read this far along the road ahead. */
private const val AheadMeters = EarlyNoticeMeters + 1_000

/** The car counts as on the route this near it. */
private const val OnRouteMeters = 50.0

/** The route boxes wanted are worked out again this often, as the car moves on. */
private const val RouteBoxesEveryMillis = 30_000L

private val ArrivalFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** How old the copy of the road messages is, for the alerts screen. [minutes] is null when never fetched. */
data class TrafficStatus(val freshness: Freshness = Freshness.NOT_CHECKED, val minutes: Int? = null)

/**
 * Statens vegvesen's road messages (DATEX situations through their map service), for as long as the app
 * runs: fetched for a box of about 100 km around a rounded point near the car every 5 minutes while
 * driving, and at once when the car nears the box's edge. In a tunnel the box follows the estimated
 * position. Once a second the messages on the road ahead go to the alert centre ([TrafficAlertPlanner]),
 * and a temporary speed limit where the car is goes to the speed sign. Positions are never logged.
 */
class TrafficModel(
    context: Context,
    private val road: RoadTracker,
    private val alerts: AlertCentre,
    private val guidance: Guidance? = null,
) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = TrafficStore(File(app.cacheDir, "road-messages"))
    private val refs = RoadRefCache(
        dir = File(app.cacheDir, "road-messages-refs"),
        fetch = { url -> fetchText(url, timeoutMs = 15_000, headers = mapOf("X-Client" to NvdbClient)) },
    )
    private val planner by lazy { TrafficAlertPlanner(labels) }

    private var copy: TrafficCopy? = null
    private var fetching = false
    private var lookingUp = false
    private var nextTry = 0L
    private var lastMoving = Long.MIN_VALUE
    private val missingSections = LinkedHashSet<Triple<String, Int, Int>>()
    private val failedLookUps = HashMap<String, Long>()
    private var started = false

    // The route Google drives, and its messages: in memory only, never saved or logged.
    private val matcher = RouteMatcher()
    private val changeRule = RouteChangeRule()
    private var routeVersion: Int? = null
    private var routeLine: RouteLine? = null
    private var routeAlong = 0.0
    private var routePlaces: Map<String, RoutePlace.Sure> = emptyMap()
    private var lastOffRoute: Long? = null
    private val routeCopies = LinkedHashMap<String, RouteCopy>()
    private var wantedBoxes: List<TrafficBox> = emptyList()
    private var boxesAt: Long? = null
    private var routeFetching = false
    private var routeNextTry = 0L
    private val missingShapes = LinkedHashSet<Long>()
    private var lastCounts: String? = null
    private val labels = AndroidTrafficLabels(app)

    private val _status = MutableStateFlow(TrafficStatus())
    val status: StateFlow<TrafficStatus> = _status.asStateFlow()

    private val _temporaryLimit = MutableStateFlow<TemporaryLimit?>(null)

    /** A temporary speed limit from a road message where the car is now, for the speed sign. */
    val temporaryLimit: StateFlow<TemporaryLimit?> = _temporaryLimit.asStateFlow()

    /** Safe to call again. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            withContext(Dispatchers.IO) { refs.loadSaved() }
            copy = withContext(Dispatchers.IO) { store.load() }
            while (isActive) {
                tick()
                delay(1_000)
            }
        }
    }

    private fun ageMillis(): Long? = copy?.let { copyAgeMillis(it.fetchedAt, System.currentTimeMillis()) }

    private fun tick() {
        val elapsed = SystemClock.elapsedRealtime()
        val position = (road.state.value as? RoadState.OnRoad)?.position
        if ((position?.speedMps ?: road.speedMps ?: 0f) >= DrivingMps) lastMoving = elapsed
        // In a tunnel the estimated position on the road, otherwise the newest fix.
        val here = position?.point
        val lat = here?.lat ?: road.location.value?.latitude
        val lon = here?.lon ?: road.location.value?.longitude
        if (lat != null && lon != null) maybeFetch(lat, lon, elapsed)

        val age = ageMillis()
        val freshness = RoadMessagesAge.freshness(age)
        _status.value = TrafficStatus(freshness, age?.let(::minutesOld))
        val current = copy
        val pieces = position?.let { roadAhead(it, road.graph, AheadMeters) }.orEmpty()
        val now = Instant.now()
        _temporaryLimit.value = current?.let { temporaryLimitAt(pieces, it.messages, now, freshness) }
        // Ferry records are placed on their whole crossing, and wait until its shape is known.
        val carMessages = crossings(current?.messages.orEmpty())

        val routeInput = routeTick(elapsed, here ?: road.location.value?.let { GeoPoint(it.latitude, it.longitude) }, pieces, current, carMessages, freshness, now)

        val plan = planner.update(
            TrafficInput(
                now = now,
                elapsed = elapsed,
                position = position,
                pieces = pieces,
                messages = carMessages,
                unplaced = current?.unplaced.orEmpty(),
                ageMillis = age,
                roadRef = refs::ref,
                lengths = { roadName, county, section ->
                    refs.lengths(roadName, county, section).also {
                        if (!refs.hasLengths(roadName, county, section)) missingSections += Triple(roadName, county, section)
                    }
                },
                route = routeInput,
            ),
        )
        plan.posts.forEach(alerts::post)
        plan.passed.forEach(alerts::passed)

        val refsToAsk = if (position != null && here != null && current != null && freshness != Freshness.NOT_CHECKED) {
            refsWanted(carRef(position), here, pieces, carMessages)
        } else {
            emptyList()
        }
        lookUp(refsToAsk, elapsed)
    }

    /**
     * The route's part of a tick: follows Google's route, tells a new one, fetches its boxes and matches its
     * messages. Null when no route runs.
     */
    private fun routeTick(
        elapsed: Long,
        here: GeoPoint?,
        pieces: List<no.kasseth.ttlauncher.feature.road.AheadPiece>,
        current: TrafficCopy?,
        carMessages: List<RoadMessage>,
        freshness: Freshness,
        now: Instant,
    ): RouteInput? {
        val snapshot = guidance?.route?.value
        guidance?.offRouteAt?.value?.let { at ->
            if (at != lastOffRoute) {
                lastOffRoute = at
                changeRule.offRoute(at)
            }
        }
        if (snapshot == null) {
            if (routeLine != null) {
                routeLine = null
                routeVersion = null
                routePlaces = emptyMap()
                routeCopies.clear()
                wantedBoxes = emptyList()
                matcher.clearRoute()
            }
            return null
        }
        if (snapshot.version != routeVersion) onNewRoute(snapshot, elapsed, now)
        val line = routeLine ?: return null
        val hit = here?.let { line.locate(it, OnRouteMeters, after = routeAlong - 200) }
        if (hit != null) routeAlong = hit.along

        if (boxesAt.let { it == null || elapsed - it >= RouteBoxesEveryMillis }) {
            boxesAt = elapsed
            wantedBoxes = routeBoxes(line, routeAlong, current?.box)
            val keep = wantedBoxes.map { it.encode() }.toSet()
            routeCopies.keys.retainAll(keep)
        }
        maybeFetchRoute(elapsed)

        val carUsable = freshness != Freshness.NOT_CHECKED
        val fromBoxes = routeOnlyMessages(carMessages, current?.box, carUsable, routeCopies.values.toList(), System.currentTimeMillis())
        val widened = crossings(fromBoxes.map { it.message }).associateBy { it.key }
        val routeOnly = fromBoxes.mapNotNull { aged -> widened[aged.message.key]?.let { aged.copy(message = it) } }
        val records = (if (carUsable) carMessages else emptyList()) + routeOnly.map { it.message }
        val matches = matcher.update(routeAlong, records, ::tileShape)
        routePlaces = matches.places
        missingShapes += matches.wanted
        val counts = matches.counts
        val summary = "near ${counts.near}, sure ${counts.sure}, unsure ${counts.unsure}, waiting for shape ${counts.waiting}; route boxes ${routeCopies.size} of ${wantedBoxes.size}"
        if (summary != lastCounts) {
            lastCounts = summary
            // Counts only, never positions, so a real drive shows how well the matching works.
            Log.i(Tag, "Messages near the route: $summary")
        }
        val turn = guidance?.nextTurn?.value
        return RouteInput(
            along = routeAlong,
            onRoute = hit != null,
            secondsLeft = turn?.secondsLeft ?: snapshot.secondsLeft,
            metersLeft = turn?.metersLeft ?: snapshot.metersLeft,
            places = matches.places,
            followsRoad = { meters -> roadFollowsRoute(pieces, line, routeAlong, meters) },
            messages = routeOnly,
        )
    }

    /** A new route from Google: told when [RouteChangeRule] says so, with a reason only when a message explains it. */
    private fun onNewRoute(snapshot: GuidanceRoute, elapsed: Long, now: Instant) {
        val old = routeLine
        val oldAlong = routeAlong
        val oldPlaces = routePlaces
        val line = RouteLine(snapshot.points)
        routeVersion = snapshot.version
        routeLine = line
        routeAlong = 0.0
        boxesAt = null
        matcher.setRoute(snapshot.version, line)
        if (!changeRule.tell(elapsed, snapshot.session, line, old, oldAlong)) return
        val seconds = snapshot.secondsLeft ?: return
        val arrival = ArrivalFormat.format(ZonedDateTime.ofInstant(now.plusSeconds(seconds.toLong()), NorwegianTime))
        // A closure or accident the old route ran into, ahead of the car, that the new one does not.
        val records = copy?.messages.orEmpty() + routeCopies.values.flatMap { it.messages }
        val reason = records.asSequence()
            .filter { it.kind == MessageKind.CLOSED || it.kind == MessageKind.ACCIDENT }
            .filter { record -> oldPlaces[record.key]?.let { it.exit >= oldAlong } == true }
            .filter { record -> matcher.judgeKnown(record, line, ::tileShape) !is RoutePlace.Sure }
            .minByOrNull { it.kind.ordinal }
            ?.let { record -> listOfNotNull(labels.kind(record.kind), record.roads.firstOrNull()?.let(::displayRoad)).joinToString(", ") }
        alerts.post(
            Alert(
                key = "route:changed:${snapshot.session}:${snapshot.version}",
                type = AlertType.ROUTE_CHANGED,
                expiresAt = elapsed + RouteChangeShowMillis,
                wants = AlertLevel.CHIME,
                title = app.getString(R.string.route_changed, arrival),
                detail = reason,
            ),
        )
    }

    /** [messages] with ferry records on their whole crossing; those whose shape is missing wait for it. */
    private fun crossings(messages: List<RoadMessage>): List<RoadMessage> =
        withCrossings(messages, matcher::hasShape, matcher::shape, missingShapes)

    /** A sequence's shape from the road tiles, when they hold the whole place. */
    private fun tileShape(sequence: Long, from: Double, to: Double): List<ShapePart>? = shapeFromLinks(road.graph.links, sequence, from, to)

    /** Fetches the route's boxes that are missing or 15 minutes old, one at a time, after the car's own. */
    private fun maybeFetchRoute(elapsed: Long) {
        if (fetching || routeFetching || elapsed < routeNextTry) return
        val wallNow = System.currentTimeMillis()
        val box = wantedBoxes.firstOrNull { box ->
            val held = routeCopies[box.encode()]
            fetchDue(held?.let { copyAgeMillis(it.fetchedAt, wallNow) }, RouteMessagesAge.intervalMillis, needsNewBox = false)
        } ?: return
        routeFetching = true
        scope.launch {
            val fetchedAt = System.currentTimeMillis()
            // Read straight from the connection: the route's messages are never written to disk.
            val answer = withContext(Dispatchers.IO) { fetchSituations(box.url()) }
            routeFetching = false
            if (answer is SituationAnswer.Messages) {
                if (wantedBoxes.any { it.encode() == box.encode() }) routeCopies[box.encode()] = RouteCopy(fetchedAt, box, answer.messages)
                routeNextTry = 0
            } else {
                routeNextTry = SystemClock.elapsedRealtime() + RetryMillis
                Log.i(Tag, if (answer == null) "Route box fetch failed" else "Broken route box answer")
            }
        }
    }

    /** Every 5 minutes while driving, every 30 while parked, and at once when the box no longer reaches far enough. */
    private fun maybeFetch(lat: Double, lon: Double, elapsed: Long) {
        if (fetching || elapsed < nextTry) return
        val driving = lastMoving != Long.MIN_VALUE && elapsed - lastMoving < DrivingForMillis
        val interval = if (driving) RoadMessagesAge.intervalMillis else ParkedIntervalMillis
        val age = ageMillis()
        val due = fetchDue(age, interval, needsNewBox(copy?.box, lat, lon))
        if (!due) return
        val box = trafficBox(lat, lon)
        fetching = true
        scope.launch {
            val fetchedAt = System.currentTimeMillis()
            val answer = withContext(Dispatchers.IO) {
                val file = store.downloadFile()
                if (download(box.url(), file)) store.receive(file, box, fetchedAt) else null.also { file.delete() }
            }
            fetching = false
            if (answer is SituationAnswer.Messages) {
                copy = TrafficCopy(fetchedAt, box, answer.messages, answer.unplaced)
                nextTry = 0
                // Only counts by kind: what was left out for lacking an NVDB place, so an accident is never dropped unseen.
                if (answer.dropped.isNotEmpty() || answer.unplaced.isNotEmpty()) {
                    Log.i(Tag, "Without NVDB place: ${answer.unplaced.size} accidents kept for the road number; left out: ${answer.dropped}")
                }
            } else {
                // A broken or failed answer: the last good copy stays, and grows old.
                nextTry = SystemClock.elapsedRealtime() + RetryMillis
                Log.i(Tag, if (answer == null) "Fetch failed" else "Broken answer, last good copy kept")
            }
        }
    }

    /** Asks NVDB for the road references and section lengths not known yet, a few each second. */
    private fun lookUp(wanted: List<Pair<Long, Double>>, elapsed: Long) {
        if (lookingUp) return
        failedLookUps.entries.removeAll { elapsed - it.value > LookUpRetryMillis }
        val refsToAsk = wanted.filter { (seq, pos) -> !refs.hasRef(seq, pos) && "$seq@$pos" !in failedLookUps }.take(LookUpsPerTick)
        val sectionsToAsk = missingSections.filter { (r, c, s) -> !refs.hasLengths(r, c, s) && "$r $c $s" !in failedLookUps }
            .take((LookUpsPerTick - refsToAsk.size).coerceAtLeast(0))
        missingSections.clear()
        val shapesToAsk = missingShapes.filter { !matcher.hasShape(it) && "shape $it" !in failedLookUps }
            .take((LookUpsPerTick - refsToAsk.size - sectionsToAsk.size).coerceAtLeast(0))
        missingShapes.clear()
        if (refsToAsk.isEmpty() && sectionsToAsk.isEmpty() && shapesToAsk.isEmpty()) return
        lookingUp = true
        scope.launch {
            try {
                refsToAsk.forEach { (seq, pos) ->
                    if (!refs.lookUpRef(seq, pos)) failedLookUps["$seq@$pos"] = SystemClock.elapsedRealtime()
                }
                sectionsToAsk.forEach { (r, c, s) ->
                    if (!refs.lookUpLengths(r, c, s)) failedLookUps["$r $c $s"] = SystemClock.elapsedRealtime()
                }
                shapesToAsk.forEach { sequence ->
                    // Only the sequence id, which the message itself gives, is sent.
                    val text = fetchText(shapeUrl(sequence), timeoutMs = 15_000, headers = mapOf("X-Client" to NvdbClient))
                    val parts = text?.let { parseShape(it, sequence) }
                    if (text == null || parts == null) failedLookUps["shape $sequence"] = SystemClock.elapsedRealtime() else matcher.putShape(sequence, parts)
                }
            } finally {
                lookingUp = false
            }
        }
    }
}

/**
 * Downloads [url] into [file] as it arrives, without holding it whole: Oslo's answer is 2.8 MB unpacked.
 * The connection unpacks gzip by itself. False for any failure, or an answer other than 200.
 */
private fun download(url: String, file: File): Boolean = try {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Accept", "application/json")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) {
            false
        } else {
            connection.inputStream.use { input -> file.outputStream().use { input.copyTo(it) } }
            true
        }
    } finally {
        connection.disconnect()
    }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}

/** Reads a box's messages straight from the connection, never to a file. Null for any failure, or an answer other than 200. */
private fun fetchSituations(url: String): SituationAnswer? = try {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Accept", "application/json")
        if (connection.responseCode != HttpURLConnection.HTTP_OK) null else connection.inputStream.buffered().use(::parseSituations)
    } finally {
        connection.disconnect()
    }
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}

private class AndroidTrafficLabels(private val context: Context) : TrafficLabels {
    override fun kind(kind: MessageKind): String = context.getString(
        when (kind) {
            MessageKind.ACCIDENT -> R.string.traffic_accident
            MessageKind.CLOSED -> R.string.traffic_closed
            MessageKind.LANDSLIDE -> R.string.traffic_landslide
            MessageKind.FLOOD -> R.string.traffic_flood
            MessageKind.CONVOY -> R.string.traffic_convoy
            MessageKind.WIND -> R.string.traffic_wind
            MessageKind.ANIMALS -> R.string.traffic_animals
            MessageKind.SHORT_CLOSURES -> R.string.traffic_short_closures
            MessageKind.LANES -> R.string.traffic_lanes
            MessageKind.ROAD_WORKS, MessageKind.SPEED_LIMIT, MessageKind.DIVERSION -> R.string.traffic_road_works
            MessageKind.FERRY_STOPPED -> R.string.traffic_ferry_cancelled
            MessageKind.FERRY_DELAYED -> R.string.traffic_ferry_delayed
            MessageKind.FERRY_CHANGED -> R.string.traffic_ferry_changed
            MessageKind.OBSTRUCTION, MessageKind.FERRY, MessageKind.OTHER -> R.string.traffic_obstruction
        },
    )

    override fun unplacedAccident(road: String) = context.getString(R.string.traffic_unplaced_accident, road)
    override fun from(clock: String) = context.getString(R.string.traffic_from, clock)
    override fun age(minutes: Int) = context.getString(R.string.traffic_age, minutes)
    override fun here() = context.getString(R.string.traffic_here)
}
