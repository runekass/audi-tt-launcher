package no.kasseth.ttlauncher.feature.traffic

import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.feature.alerts.Alert
import no.kasseth.ttlauncher.feature.alerts.AlertLevel
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.road.AheadPiece
import no.kasseth.ttlauncher.feature.road.RoadPosition
import no.kasseth.ttlauncher.feature.road.meters
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel

/** The early notice: as soon as a message is this far ahead or nearer, while there is still time to turn or choose another road. */
const val EarlyNoticeMeters = 20_000.0

/** The close alert, this long ahead at the car's speed, and never nearer than [CloseAlertMinMeters]. */
const val CloseAlertSeconds = 60.0
const val CloseAlertMinMeters = 500.0

/** The early notice is shown this long, then goes by itself. */
const val EarlyShowMillis = 20_000L

/** An accident without an NVDB place is shown only on the car's own road number, and only this near. */
const val UnplacedAccidentMeters = 20_000.0

/** Alerts posted each tick stay this long without a new post. */
private const val TickExpiryMillis = 3_000L

/** Remembered early notices are forgotten after this long, so a message still there on a later trip is given again. */
private const val ForgetAfterMillis = 2 * 60 * 60_000L

/** For when a message begins, the car is taken to drive at least this fast (30 km/h), so a queue does not push it hours ahead. */
private const val SlowestForArrivalMps = 8.3

private val ClockFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** The words shown, kept out of the planner so it can be tested without Android. */
interface TrafficLabels {
    fun kind(kind: MessageKind): String
    fun unplacedAccident(road: String): String
    fun from(clock: String): String
    fun age(minutes: Int): String
    fun here(): String
}

/** The text shown for a message kind. */
internal fun kindLabel(kind: MessageKind): Int = when (kind) {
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
    MessageKind.FERRY_SOME_CANCELLED -> R.string.traffic_ferry_some_cancelled
    MessageKind.FERRY_DELAYED -> R.string.traffic_ferry_delayed
    MessageKind.FERRY_FULLY_BOOKED -> R.string.traffic_ferry_fully_booked
    MessageKind.FERRY_TIMETABLE -> R.string.traffic_ferry_timetable
    MessageKind.FERRY_CAPACITY -> R.string.traffic_ferry_capacity
    MessageKind.FERRY_LONG_VEHICLES -> R.string.traffic_ferry_long_vehicles
    MessageKind.OBSTRUCTION, MessageKind.FERRY, MessageKind.OTHER -> R.string.traffic_obstruction
}

/** How a message kind is alerted: the type, and the most each step may give. */
private data class Handling(val type: AlertType, val early: AlertLevel, val close: AlertLevel, val spoken: Boolean = false)

/**
 * Accidents and full closures (a landslide that closes the road is a closure) are spoken at the early notice;
 * convoy driving, animals, floods, strong wind and landslides that leave the road open chime; road works,
 * lanes, short closures and obstructions are an icon at the early notice. The close alert only chimes.
 */
private fun handling(kind: MessageKind): Handling? = when (kind) {
    MessageKind.ACCIDENT -> Handling(AlertType.ACCIDENT, AlertLevel.SPEECH, AlertLevel.CHIME, spoken = true)
    MessageKind.CLOSED -> Handling(AlertType.ROAD_CLOSED, AlertLevel.SPEECH, AlertLevel.CHIME, spoken = true)
    MessageKind.LANDSLIDE, MessageKind.FLOOD, MessageKind.CONVOY, MessageKind.WIND ->
        Handling(AlertType.ROAD_WARNING, AlertLevel.CHIME, AlertLevel.CHIME)
    MessageKind.ANIMALS -> Handling(AlertType.WILDLIFE, AlertLevel.CHIME, AlertLevel.CHIME)
    MessageKind.SHORT_CLOSURES, MessageKind.LANES, MessageKind.ROAD_WORKS, MessageKind.OBSTRUCTION ->
        Handling(AlertType.ROAD_WORKS, AlertLevel.ICON, AlertLevel.CHIME)
    MessageKind.FERRY_STOPPED -> Handling(AlertType.FERRY_CANCELLED, AlertLevel.SPEECH, AlertLevel.CHIME, spoken = true)
    MessageKind.FERRY_SOME_CANCELLED, MessageKind.FERRY_DELAYED -> Handling(AlertType.FERRY, AlertLevel.CHIME, AlertLevel.CHIME)
    MessageKind.FERRY_FULLY_BOOKED, MessageKind.FERRY_TIMETABLE, MessageKind.FERRY_CAPACITY, MessageKind.FERRY_LONG_VEHICLES ->
        Handling(AlertType.FERRY, AlertLevel.ICON, AlertLevel.ICON)
    MessageKind.SPEED_LIMIT, MessageKind.DIVERSION, MessageKind.FERRY, MessageKind.OTHER -> null
}

/** Whether a record of this kind is alerted on its own; the others only change the speed sign, or nothing. */
fun isAlerted(kind: MessageKind): Boolean = handling(kind) != null

/**
 * Everything the planner needs for one tick. [now] is the wall clock, for the messages' times; [elapsed] is
 * the alert centre's clock. [ageMillis] is how old the copy of the messages is. [roadRef] gives the road
 * reference of a sequence position when NVDB has been asked, and [lengths] a section's subsection lengths.
 */
data class TrafficInput(
    val now: Instant,
    val elapsed: Long,
    val position: RoadPosition?,
    val pieces: List<AheadPiece>,
    val messages: List<RoadMessage>,
    val unplaced: List<RoadMessage>,
    val ageMillis: Long?,
    val roadRef: (sequence: Long, position: Double) -> RoadRef? = { _, _ -> null },
    val lengths: (road: String, county: Int, section: Int) -> SubsectionLengths? = { _, _, _ -> null },
    val age: SourceAge = RoadMessagesAge,
    val route: RouteInput? = null,
)

/**
 * The route Google drives, while one runs: the car is [along] metres along it, and [onRoute] while it
 * follows it. [secondsLeft] and [metersLeft] are Google's, to estimate when the car reaches a place.
 * [places] are the records the route surely runs along, by record key. [followsRoad] tells whether the
 * route follows the car's road ahead this many metres. [messages] are the records only the route's boxes
 * have, each with its copy's age.
 */
data class RouteInput(
    val along: Double,
    val onRoute: Boolean,
    val secondsLeft: Int?,
    val metersLeft: Int?,
    val places: Map<String, RoutePlace.Sure>,
    val followsRoad: (meters: Double) -> Boolean,
    val messages: List<AgedMessage> = emptyList(),
    val age: SourceAge = RouteMessagesAge,
)

data class TrafficPlan(val posts: List<Alert>, val passed: List<String>)

/** A message ahead: [meters] along the road or route, [inside] when the car is on it; [byRoute] when the route found it. */
private data class Found(val meters: Double, val inside: Boolean, val byRoute: Boolean = false)

/** A record and the copy it came from: its age, and the limits for that source. */
private data class Sourced(val message: RoadMessage, val ageMillis: Long?, val age: SourceAge, val fromCarBox: Boolean)

/** A record found ahead, with whether it holds now. */
private data class Ahead(val source: Sourced, val found: Found, val holdsNow: Boolean, val arrival: Instant)

/** Kinds given at any distance on the route, not only within [EarlyNoticeMeters]: the way is closed. */
private val AnyDistanceOnRoute = setOf(MessageKind.CLOSED, MessageKind.FERRY_STOPPED)

/**
 * The road messages on the car's road ahead, for the alert centre, in two steps: an early notice when first
 * found within [EarlyNoticeMeters], and a close alert within a minute. Each step sounds once. A message is
 * given again only when its meaning changes (its kind, whether it holds now, or where it is), never for a
 * new version that says the same. Not thread safe: one tick at a time.
 */
class TrafficAlertPlanner(private val labels: TrafficLabels) {
    private val early = HashMap<String, Long>()
    private var near = setOf<String>()

    fun update(input: TrafficInput): TrafficPlan {
        val posts = mutableListOf<Alert>()
        val passed = mutableListOf<String>()
        val freshness = input.age.freshness(input.ageMillis)
        val position = input.position
        val route = input.route?.takeIf { it.onRoute }
        early.entries.removeAll { input.elapsed - it.value > ForgetAfterMillis }
        val carUsable = freshness != Freshness.NOT_CHECKED
        val records = buildList {
            if (carUsable) input.messages.forEach { add(Sourced(it, input.ageMillis, input.age, fromCarBox = true)) }
            route?.messages?.forEach { aged ->
                if (route.age.freshness(aged.ageMillis) != Freshness.NOT_CHECKED) add(Sourced(aged.message, aged.ageMillis, route.age, fromCarBox = false))
            }
        }
        if ((!carUsable && records.isEmpty()) || position == null) {
            passed += near
            near = emptySet()
            return TrafficPlan(posts, passed)
        }
        val speed = position.speedMps?.toDouble()
        val closeMeters = max(CloseAlertMinMeters, (speed ?: 0.0) * CloseAlertSeconds)
        val car = carRef(position)
        val nowNear = mutableSetOf<String>()

        for ((situationId, sourced) in records.groupBy { it.message.situationId }) {
            val all = sourced.map { it.message }
            // Each alerted record ahead. On the route it must hold when the car gets there; on the road, now
            // or by then. Either way the key below is the same, so a record never gives two alerts.
            val ahead = sourced.mapNotNull { source ->
                val record = source.message
                handling(record.kind) ?: return@mapNotNull null
                val found = find(source, input, car, route) ?: return@mapNotNull null
                val far = found.byRoute && record.kind in AnyDistanceOnRoute
                if (!far && found.meters > EarlyNoticeMeters) return@mapNotNull null
                val arrival = arrivalAt(input, route.takeIf { found.byRoute }, found.meters, speed)
                val holdsNow = record.validity.holdsAt(input.now)
                val holds = if (found.byRoute) {
                    record.validity.holdsAt(arrival)
                } else {
                    holdsNow || record.validity.firstHolding(input.now, arrival) != null
                }
                if (holds) Ahead(source, found, holdsNow, arrival) else null
            }
            if (ahead.isEmpty()) continue
            val chosen = ahead.minWith(compareBy({ it.source.message.kind.ordinal }, { it.found.meters }))
            val best = chosen.source.message
            val found = chosen.found
            val holdsNow = chosen.holdsNow
            val sourceFreshness = chosen.source.age.freshness(chosen.source.ageMillis)
            val spokenAllowed = sourceFreshness == Freshness.FRESH && chosen.source.age.mayBeSpoken(chosen.source.ageMillis)
            val ageNote = if (sourceFreshness == Freshness.OLD) chosen.source.ageMillis?.let { labels.age(minutesOld(it)) } else null
            val how = handling(best.kind) ?: continue
            // From all the situation's records of that kind, not only those found ahead: NVDB places them one
            // by one, and the car passes them one by one, and neither is a new meaning.
            val meaning = "${best.kind}|$holdsNow|${all.filter { it.kind == best.kind }.flatMap { it.places }.toSet().hashCode()}"
            val base = "traffic:$situationId:$meaning"
            val title = if (how.spoken) null else labels.kind(best.kind)
            // A ferry's crossing by name, such as "Flakk-Rørvik", shown but never spoken.
            val ferry = if (best.kind.isFerry) ferryName(best.placeText) else null

            // The early notice, once, while it is being shown.
            val earlyKey = "$base:early"
            val shownAt = early.getOrPut(earlyKey) { input.elapsed }
            if (input.elapsed - shownAt < EarlyShowMillis && !found.inside) {
                val startsLater = if (holdsNow) null else best.validity.firstHolding(input.now, maxOf(chosen.arrival, input.now.plusSeconds(3_600)))
                val detail = listOfNotNull(
                    ferry,
                    startsLater?.let { labels.from(ClockFormat.format(it.atZone(NorwegianTime))) },
                    ageNote,
                ).joinToString("  ·  ").ifEmpty { null }
                val level = if (how.spoken && !spokenAllowed) minOf(how.early, AlertLevel.CHIME) else how.early
                posts += Alert(
                    key = earlyKey,
                    type = how.type,
                    expiresAt = shownAt + EarlyShowMillis,
                    wants = level,
                    metersAway = found.meters.roundToInt(),
                    title = title,
                    detail = detail,
                )
            }

            // The close alert, only for what holds now.
            if (holdsNow && found.meters <= closeMeters) {
                val nearKey = "$base:near"
                nowNear += nearKey
                posts += Alert(
                    key = nearKey,
                    type = how.type,
                    expiresAt = input.elapsed + TickExpiryMillis,
                    wants = how.close,
                    metersAway = if (found.inside) null else found.meters.roundToInt(),
                    secondsAway = speed?.takeIf { it > 1.0 && !found.inside }?.let { (found.meters / it).roundToInt() },
                    title = title,
                    detail = listOfNotNull(ferry, if (found.inside) labels.here() else null, ageNote).joinToString("  ·  ").ifEmpty { null },
                )
            }
        }

        // Accidents without a place come from the car's road only, also while a route runs.
        if (carUsable) {
            val carAgeNote = if (freshness == Freshness.OLD) input.ageMillis?.let { labels.age(minutesOld(it)) } else null
            unplacedAccidents(input, position, carAgeNote, posts)
        }

        passed += near - nowNear
        near = nowNear
        return TrafficPlan(posts, passed)
    }

    /**
     * Where a record is ahead. While the car follows a route: where the route surely runs along it, or else,
     * for a record of the car's own box, where the car's road has it, but only if the route follows the road
     * that far, so nothing 4a-1 finds is lost and nothing on a road the route leaves (or past the
     * destination) is given. Without a route, or off it: the car's road, as before.
     */
    private fun find(source: Sourced, input: TrafficInput, car: CarRef?, route: RouteInput?): Found? {
        val record = source.message
        if (route != null) {
            route.places[record.key]?.let { sure ->
                return when {
                    sure.exit < route.along - 1.0 -> null
                    sure.entry <= route.along -> Found(0.0, inside = sure.exit - sure.entry > 1.0, byRoute = true)
                    else -> Found(sure.entry - route.along, inside = false, byRoute = true)
                }
            }
            if (!source.fromCarBox) return null
            val onRoad = nearest(record, input, car) ?: return null
            return onRoad.takeIf { route.followsRoad(it.meters) }
        }
        return if (source.fromCarBox) nearest(record, input, car) else null
    }

    /**
     * When the car gets [meters] ahead: on the route, Google's time left in proportion to the distance;
     * otherwise at the car's speed, never taken as slower than 30 km/h.
     */
    private fun arrivalAt(input: TrafficInput, route: RouteInput?, meters: Double, speed: Double?): Instant {
        val seconds = route?.secondsLeft
        val left = route?.metersLeft
        val estimate = if (seconds != null && left != null && left > 0) {
            seconds * (meters / left).coerceAtMost(1.0)
        } else {
            meters / max(speed ?: 0.0, SlowestForArrivalMps)
        }
        return input.now.plusSeconds(estimate.roundToInt().toLong())
    }

    /** The nearest of the record's places ahead: on the road tiles by sequence, beyond them by the road reference. */
    private fun nearest(record: RoadMessage, input: TrafficInput, car: CarRef?): Found? =
        record.places.mapNotNull { place ->
            placeAhead(input.pieces, place)?.let { return@mapNotNull Found(it.meters, it.inside) }
            if (car == null) return@mapNotNull null
            val a = input.roadRef(place.sequence, place.from) ?: return@mapNotNull null
            val b = if (place.to == place.from) a else input.roadRef(place.sequence, place.to) ?: return@mapNotNull null
            val county = car.at.county ?: return@mapNotNull null
            // Traffic along the sequence has growing metres where the metering runs the sequence's way.
            val along = place.travel != Travel.AGAINST
            val against = place.travel != Travel.WITH
            val meters = metersAheadOnRoad(
                car, a, b,
                forGrowing = if (a.metering) along else against,
                forFalling = if (a.metering) against else along,
                lengths = { section -> input.lengths(car.at.road, county, section) },
            ) ?: return@mapNotNull null
            Found(meters, inside = meters == 0.0 && place.from < place.to)
        }.minByOrNull { it.meters }

    /**
     * An accident without an NVDB place: only on the car's own road number and within about 20 km, a chime
     * with its place in words. Never spoken, since where it is on the road is not known.
     */
    private fun unplacedAccidents(input: TrafficInput, position: RoadPosition, ageNote: String?, posts: MutableList<Alert>) {
        val road = position.link.section?.road ?: return
        val here = position.point
        for (accident in input.unplaced) {
            if (accident.kind != MessageKind.ACCIDENT || road !in accident.roads) continue
            val lat = accident.lat ?: continue
            val lon = accident.lon ?: continue
            if (meters(here, GeoPoint(lat, lon)) > UnplacedAccidentMeters) continue
            if (!accident.validity.holdsAt(input.now)) continue
            val key = "traffic:${accident.situationId}:${accident.recordId}:unplaced"
            val shownAt = early.getOrPut(key) { input.elapsed }
            if (input.elapsed - shownAt >= EarlyShowMillis) continue
            posts += Alert(
                key = key,
                type = AlertType.ACCIDENT,
                expiresAt = shownAt + EarlyShowMillis,
                wants = AlertLevel.CHIME,
                title = labels.unplacedAccident(displayRoad(road)),
                detail = listOfNotNull(accident.placeText, ageNote).joinToString("  ·  ").ifEmpty { null },
            )
        }
    }
}

/** NVDB's "FV715" as on the signs: "Fv 715"; "EV6" as "E6", "RV13" as "Rv 13", "KV8270" as "Kv 8270". */
fun displayRoad(road: String): String {
    val number = road.drop(2)
    return when (road.take(2)) {
        "EV" -> "E$number"
        "RV" -> "Rv $number"
        "FV" -> "Fv $number"
        "KV" -> "Kv $number"
        else -> road
    }
}

/** A temporary speed limit where the car is; [kmh] is null when the message gives no number. */
data class TemporaryLimit(val kmh: Int?)

/**
 * The temporary limit of a speed restriction that holds now on the car's own piece of road, the car inside
 * it and driving the way it holds. The lowest when there are several. Null when there is none, or when the
 * messages are too old to use.
 */
fun temporaryLimitAt(pieces: List<AheadPiece>, messages: List<RoadMessage>, now: Instant, freshness: Freshness): TemporaryLimit? {
    if (freshness == Freshness.NOT_CHECKED || pieces.isEmpty()) return null
    val here = pieces.take(1)
    val holding = messages.filter { message ->
        message.kind == MessageKind.SPEED_LIMIT &&
            message.validity.holdsAt(now) &&
            message.places.any { placeAhead(here, it)?.inside == true }
    }
    if (holding.isEmpty()) return null
    return TemporaryLimit(holding.mapNotNull { it.speedLimitKmh }.minOrNull())
}
