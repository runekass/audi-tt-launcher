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
import no.kasseth.ttlauncher.feature.alerts.AlertCentre
import no.kasseth.ttlauncher.feature.radio.fetchText
import no.kasseth.ttlauncher.feature.road.RoadState
import no.kasseth.ttlauncher.feature.road.RoadTracker
import no.kasseth.ttlauncher.feature.road.roadAhead
import no.kasseth.ttlauncher.feature.speed.NvdbClient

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
) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val store = TrafficStore(File(app.cacheDir, "road-messages"))
    private val refs = RoadRefCache(
        dir = File(app.cacheDir, "road-messages-refs"),
        fetch = { url -> fetchText(url, timeoutMs = 15_000, headers = mapOf("X-Client" to NvdbClient)) },
    )
    private val planner = TrafficAlertPlanner(AndroidTrafficLabels(app))

    private var copy: TrafficCopy? = null
    private var fetching = false
    private var lookingUp = false
    private var nextTry = 0L
    private var lastMoving = Long.MIN_VALUE
    private val missingSections = LinkedHashSet<Triple<String, Int, Int>>()
    private val failedLookUps = HashMap<String, Long>()
    private var started = false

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

    private fun ageMillis(): Long? = copy?.let { (System.currentTimeMillis() - it.fetchedAt).coerceAtLeast(0) }

    private fun tick() {
        val elapsed = SystemClock.elapsedRealtime()
        val position = (road.state.value as? RoadState.OnRoad)?.position
        if ((position?.speedMps ?: road.location.value?.speed ?: 0f) >= DrivingMps) lastMoving = elapsed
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

        val plan = planner.update(
            TrafficInput(
                now = now,
                elapsed = elapsed,
                position = position,
                pieces = pieces,
                messages = current?.messages.orEmpty(),
                unplaced = current?.unplaced.orEmpty(),
                ageMillis = age,
                roadRef = refs::ref,
                lengths = { roadName, county, section ->
                    refs.lengths(roadName, county, section).also {
                        if (!refs.hasLengths(roadName, county, section)) missingSections += Triple(roadName, county, section)
                    }
                },
            ),
        )
        plan.posts.forEach(alerts::post)
        plan.passed.forEach(alerts::passed)

        if (position != null && here != null && current != null && freshness != Freshness.NOT_CHECKED) {
            lookUp(refsWanted(carRef(position), here, pieces, current.messages), elapsed)
        }
    }

    /** Every 5 minutes while driving, every 30 while parked, and at once when the box no longer reaches far enough. */
    private fun maybeFetch(lat: Double, lon: Double, elapsed: Long) {
        if (fetching || elapsed < nextTry) return
        val driving = lastMoving != Long.MIN_VALUE && elapsed - lastMoving < DrivingForMillis
        val interval = if (driving) RoadMessagesAge.intervalMillis else ParkedIntervalMillis
        val age = ageMillis()
        val due = age == null || age >= interval || needsNewBox(copy?.box, lat, lon)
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
        if (refsToAsk.isEmpty() && sectionsToAsk.isEmpty()) return
        lookingUp = true
        scope.launch {
            try {
                refsToAsk.forEach { (seq, pos) ->
                    if (!refs.lookUpRef(seq, pos)) failedLookUps["$seq@$pos"] = SystemClock.elapsedRealtime()
                }
                sectionsToAsk.forEach { (r, c, s) ->
                    if (!refs.lookUpLengths(r, c, s)) failedLookUps["$r $c $s"] = SystemClock.elapsedRealtime()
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
            MessageKind.OBSTRUCTION, MessageKind.FERRY, MessageKind.OTHER -> R.string.traffic_obstruction
        },
    )

    override fun unplacedAccident(road: String) = context.getString(R.string.traffic_unplaced_accident, road)
    override fun from(clock: String) = context.getString(R.string.traffic_from, clock)
    override fun age(minutes: Int) = context.getString(R.string.traffic_age, minutes)
    override fun here() = context.getString(R.string.traffic_here)
}
