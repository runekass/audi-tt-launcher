package no.kasseth.ttlauncher.feature.traffic

/** Road messages are fetched this far along the route ahead. */
const val RouteAheadMeters = 200_000.0

/** At most this many boxes for the route, besides the car's own. */
const val MaxRouteBoxes = 3

/** A point of the route counts as covered when it is this far inside a box. */
private const val CoverMarginMeters = 5_000.0

/** The route is checked this often for a point no box covers. */
private const val RouteStepMeters = 5_000.0

/**
 * A new box is centred this far along the route past the first point not covered, so it reaches ahead.
 * The point stays well inside: it is at most this far in a straight line, the box reaches 50 km each way,
 * and rounding moves the centre at most about 3 km.
 */
private const val BoxAheadMeters = 40_000.0

/**
 * The boxes to fetch for the route ahead from [fromAlong] metres along it, up to [RouteAheadMeters], where
 * the car's box ([carBox]) does not reach: at most [MaxRouteBoxes], the nearest first. Each is the usual
 * box around a rounded point (see [trafficBox]), so only boxes of about 100 km are sent, never the route.
 *
 * A box in [held] (the ones wanted last time) is kept while it still covers part of the route ahead that
 * the car's box does not, and a new box is added only where none covers. Worked out afresh each time, the
 * boxes would shift with the car's box every few kilometres and be fetched again (review of #15: 378
 * fetches on a simulated 5-hour drive).
 */
fun routeBoxes(route: RouteLine, fromAlong: Double, carBox: TrafficBox?, held: List<TrafficBox> = emptyList()): List<TrafficBox> {
    val boxes = mutableListOf<TrafficBox>()
    val end = minOf(route.length, fromAlong + RouteAheadMeters)
    var along = fromAlong.coerceAtLeast(0.0)
    while (along <= end) {
        val p = route.pointAt(along)
        val covered = (carBox?.reachMeters(p.lat, p.lon) ?: -1.0) >= CoverMarginMeters ||
            boxes.any { it.reachMeters(p.lat, p.lon) >= CoverMarginMeters }
        if (!covered) {
            if (boxes.size == MaxRouteBoxes) break
            val kept = held.firstOrNull { it !in boxes && it.reachMeters(p.lat, p.lon) >= CoverMarginMeters }
            boxes += kept ?: route.pointAt(minOf(along + BoxAheadMeters, route.length)).let { trafficBox(it.lat, it.lon) }
        }
        along += RouteStepMeters
    }
    return boxes
}

/** A road message with the age of the copy it came from. */
data class AgedMessage(val message: RoadMessage, val ageMillis: Long?)

/** One route box's copy of the messages, in memory only. */
data class RouteCopy(val fetchedAt: Long, val box: TrafficBox, val messages: List<RoadMessage>)

/**
 * The messages from the route boxes that the car's box does not already give. The car's box wins where
 * both cover a message: it is fetched every 5 minutes, so a record it has, or a record whose place lies
 * inside it, comes from it alone, and is left out here even when the car's box no longer has it. When the
 * car's box is too old to use ([carUsable] false) the route boxes give everything they have. A record in
 * two route boxes is taken once, from the newest copy.
 */
fun routeOnlyMessages(
    carMessages: List<RoadMessage>,
    carBox: TrafficBox?,
    carUsable: Boolean,
    copies: List<RouteCopy>,
    nowMillis: Long,
): List<AgedMessage> {
    val carKeys = if (carUsable) carMessages.mapTo(HashSet()) { it.key } else emptySet()
    val seen = HashSet<String>()
    val out = mutableListOf<AgedMessage>()
    for (copy in copies.sortedByDescending { it.fetchedAt }) {
        val age = copyAgeMillis(copy.fetchedAt, nowMillis)
        for (message in copy.messages) {
            if (message.key in carKeys || !seen.add(message.key)) continue
            val lat = message.lat
            val lon = message.lon
            if (carUsable && carBox != null && lat != null && lon != null && carBox.contains(lat, lon)) continue
            out += AgedMessage(message, age)
        }
    }
    return out
}
