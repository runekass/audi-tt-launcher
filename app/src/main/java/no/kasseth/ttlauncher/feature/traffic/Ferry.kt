package no.kasseth.ttlauncher.feature.traffic

import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel

/*
 * Ferry messages. Checked against real answers (2026-12-27): DATEX 3.1's TransitInformation gives the kind of
 * service and one value of `transitServiceInformation`; it has no field for how long a delay is, and its only
 * time is the timetabled departure. Every ferry message seen is a point in the middle of the ferry's road link
 * sequence (`bilferje` in NVDB), BOTH ways, and stands for the whole crossing. So the place is widened to the
 * crossing, quay to quay, once the sequence's shape is known, and not given before.
 */

/** The route counts as using a quay when it passes this near NVDB's end of the ferry link. */
const val QuayMeters = 30.0

/** The way from quay to quay along the route may be at most this many times the straight line, plus [CrossingSlackMeters]. */
private const val CrossingDetour = 2.0
private const val CrossingSlackMeters = 500.0

/**
 * What a ferry message's `transitServiceInformation` value means; null and unknown values give nothing.
 * DATEX 3.1 defines "cancellations" as "services are cancelled", not the service: it may be some departures
 * only, so it is not taken as the ferry stopped. "serviceWithdrawn" is "the specified service has been cancelled".
 * "loadCapacityChanged" says changed, not less.
 */
internal fun ferryKind(value: String?): MessageKind = when (value) {
    "serviceSuspended", "serviceWithdrawn", "serviceNotOperating", "serviceNotOperatingSubstituteServiceAvailable",
    -> MessageKind.FERRY_STOPPED
    "cancellations" -> MessageKind.FERRY_SOME_CANCELLED
    "serviceDelays", "serviceDelaysOfUncertainDuration", "irregularServiceDelays", "delayedUntilFurtherNotice",
    "delayDueToBadWeather", "delayDueToRepairs", "delaysDueToFlotsam",
    -> MessageKind.FERRY_DELAYED
    "serviceFullyBooked" -> MessageKind.FERRY_FULLY_BOOKED
    "temporaryChangesToTimetables" -> MessageKind.FERRY_TIMETABLE
    "loadCapacityChanged" -> MessageKind.FERRY_CAPACITY
    "restrictionsForLongerVehicles" -> MessageKind.FERRY_LONG_VEHICLES
    else -> MessageKind.FERRY
}

/** A ferry crossing on its sequence: relative positions [from] to [to], and its quays at each end. */
data class Crossing(val from: Double, val to: Double, val start: GeoPoint, val end: GeoPoint)

/**
 * The run of ferry segments in [parts] that holds [position], from quay to quay; null when no ferry segment
 * holds it. A sequence is split into several segments at nodes that are not quays.
 */
fun crossingAt(parts: List<ShapePart>, position: Double): Crossing? {
    val sorted = parts.sortedBy { it.from }
    val at = sorted.indexOfFirst { it.ferry && position >= it.from - 1e-9 && position <= it.to + 1e-9 }
    if (at < 0) return null
    var first = at
    while (first > 0 && sorted[first - 1].ferry && sorted[first - 1].to >= sorted[first].from - 1e-6) first--
    var last = at
    while (last < sorted.size - 1 && sorted[last + 1].ferry && sorted[last + 1].from <= sorted[last].to + 1e-6) last++
    return Crossing(sorted[first].from, sorted[last].to, sorted[first].points.first(), sorted[last].points.last())
}

/**
 * [messages] with each ferry record's places widened to the whole crossing. A ferry record whose shape is
 * not known yet is held back and its sequence added to [wanted]; one whose shape has no ferry there is left
 * out. Other records are as they were.
 */
fun withCrossings(
    messages: List<RoadMessage>,
    known: (Long) -> Boolean,
    shape: (Long) -> List<ShapePart>?,
    wanted: MutableCollection<Long>,
): List<RoadMessage> = messages.mapNotNull { record ->
    if (!record.kind.isFerry) return@mapNotNull record
    var waiting = false
    val places = record.places.mapNotNull { place ->
        if (!known(place.sequence)) {
            wanted += place.sequence
            waiting = true
            return@mapNotNull null
        }
        val crossing = shape(place.sequence)?.let { crossingAt(it, place.from) } ?: return@mapNotNull null
        NvdbPlace(place.sequence, crossing.from, crossing.to, place.travel)
    }.distinct()
    if (waiting || places.isEmpty()) null else record.copy(places = places)
}

/**
 * Whether [route] takes the ferry [crossing]: it passes within [QuayMeters] of one quay and later of the
 * other, the way [travel] allows, not much longer than the crossing itself. Google's line over the water
 * need not follow NVDB's, so only the quays are matched. Unsure when the route comes to one quay only.
 */
fun matchFerry(route: RouteLine, crossing: Crossing, travel: Travel): RoutePlace {
    val atStart = route.hits(crossing.start, QuayMeters).map { it.along }
    val atEnd = route.hits(crossing.end, QuayMeters).map { it.along }
    if (atStart.isEmpty() && atEnd.isEmpty()) return RoutePlace.None
    val straight = metersBetween(crossing.start, crossing.end)
    val longest = straight * CrossingDetour + CrossingSlackMeters
    var best: RoutePlace.Sure? = null
    fun consider(board: Double, leave: Double) {
        val span = leave - board
        if (span <= 0.0 || span > longest || span < straight * 0.5) return
        if (best.let { it == null || board < it.entry }) best = RoutePlace.Sure(entry = board, exit = leave)
    }
    // With the sequence: from its start quay to its end quay.
    if (travel != Travel.AGAINST) for (a in atStart) for (b in atEnd) consider(a, b)
    if (travel != Travel.WITH) for (b in atEnd) for (a in atStart) consider(b, a)
    return best ?: RoutePlace.Unsure
}

/** "Flakk-Rørvik" from "Fv. 715 (ferge) Ferjestrekningen Flakk-Rørvik (ferje) i Trondheim, Trøndelag"; null otherwise. */
fun ferryName(placeText: String?): String? {
    val text = placeText ?: return null
    val match = Regex("""Ferjestrekningen\s+(.+?)\s*(\(ferje\)|\bi\b|,|$)""").find(text) ?: return null
    return match.groupValues[1].trim().takeIf { it.isNotEmpty() && it.length <= 40 }
}
