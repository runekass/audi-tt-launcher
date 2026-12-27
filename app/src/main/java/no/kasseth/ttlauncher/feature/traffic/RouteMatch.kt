package no.kasseth.ttlauncher.feature.traffic

import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel

/** The route counts as on a place's road this near its line: a divided road's centre line is up to about 15 m off. */
const val RouteNearMeters = 20.0

/** ... and only when it heads this close to the road's own direction, so a road that crosses the route never matches. */
const val RouteHeadingDegrees = 30.0

/** The route must run along a place for this long, or all of it when the place is shorter. */
const val RouteMatchMeters = 50.0

/** A point place is widened this much each way, to judge whether the route runs along its road. */
private const val PointPadMeters = 25.0

/** The place's line is checked this often. */
private const val SampleMeters = 5.0

/** What the route says about one place. */
sealed interface RoutePlace {
    /** The route runs along the place, the way it holds: from [entry] to [exit] metres along the route. */
    data class Sure(val entry: Double, val exit: Double) : RoutePlace

    /** The route comes near the place, but not surely along it: no alert from the route. */
    data object Unsure : RoutePlace

    /** The route does not pass the place, or passes it the way it does not hold. */
    data object None : RoutePlace
}

/**
 * Whether the route runs along a place, by its road link sequence's shape: the place's line, checked every
 * few metres, must lie within [RouteNearMeters] of the route with the route heading along it, for
 * [RouteMatchMeters] or the whole place, the route moving on steadily. Its direction along the sequence
 * must be one the place holds for ([travel]). Never by distance alone.
 */
fun matchPlace(route: RouteLine, line: PlaceLine, travel: Travel): RoutePlace {
    val samples = sample(line)
    if (samples.isEmpty()) return RoutePlace.None
    // For each sample: the route's hits running with the sequence, or against it.
    data class Hit(val index: Int, val along: Double, val with: Boolean)
    val hits = samples.mapIndexed { i, s ->
        // Only the nearest pieces: a neighbouring segment's end is near too, but is not where the route runs.
        val all = route.hits(s.point, RouteNearMeters)
        val nearest = all.minOfOrNull { it.distance } ?: 0.0
        all.filter { it.distance <= nearest + 5.0 }.mapNotNull { h ->
            val angle = angleBetween(h.bearing, s.bearing)
            when {
                angle <= RouteHeadingDegrees -> Hit(i, h.along, true)
                angle >= 180 - RouteHeadingDegrees -> Hit(i, h.along, false)
                else -> null
            }
        }
    }
    if (hits.all { it.isEmpty() }) {
        // Near the route at all, in any direction? Then it is unsure rather than none: a crossing road.
        val near = samples.any { route.hits(it.point, RouteNearMeters).isNotEmpty() }
        return if (near) RoutePlace.Unsure else RoutePlace.None
    }
    val placeFrom = line.placeStart
    val placeTo = line.placeStart + line.placeLength
    val needed = minOf(RouteMatchMeters, line.placeLength)
    var best: RoutePlace.Sure? = null
    var bestCovered = -1.0
    var wrongWay = false
    for (with in listOf(true, false)) {
        // Runs of samples in a row, each with a hit that follows the previous one along the route.
        var i = 0
        while (i < samples.size) {
            val first = hits[i].filter { it.with == with }.minByOrNull { it.along }
            if (first == null) { i++; continue }
            var j = i
            var last: Hit = first
            val run = mutableListOf(first)
            while (j + 1 < samples.size) {
                val step = samples[j + 1].at - samples[j].at
                val next = hits[j + 1].filter { it.with == with }
                    .filter { if (with) it.along >= last.along - 1 && it.along <= last.along + step * 3 + 5 else it.along <= last.along + 1 && it.along >= last.along - step * 3 - 5 }
                    .minByOrNull { kotlin.math.abs(it.along - last.along) } ?: break
                last = next
                run += next
                j++
            }
            // Where on the route the place itself lies: its samples only, not the padding; a point's nearest sample.
            val inPlace = run.filter { samples[it.index].at in (placeFrom - SampleMeters / 2)..(placeTo + SampleMeters / 2) }
                .ifEmpty { listOf(run.minBy { kotlin.math.abs(samples[it.index].at - placeFrom) }) }
            val lowAlong = inPlace.minOf { it.along }
            val highAlong = inPlace.maxOf { it.along }
            // How much of the place itself the run covers.
            val runFrom = samples[i].at
            val runTo = samples[j].at
            val covered = minOf(runTo, placeTo) - maxOf(runFrom, placeFrom)
            val coversPoint = line.placeLength == 0.0 && runFrom <= placeFrom + 1e-6 && runTo >= placeFrom - 1e-6 && runTo - runFrom >= SampleMeters
            val enough = if (line.placeLength == 0.0) coversPoint else covered >= needed - SampleMeters / 2
            if (enough && !travel.holdsAlong(with)) wrongWay = true
            if (enough && travel.holdsAlong(with) && covered > bestCovered) {
                bestCovered = covered
                best = RoutePlace.Sure(entry = lowAlong, exit = highAlong)
            }
            i = j + 1
        }
    }
    if (best != null) return best
    // Surely along the place, but driving the way it does not hold: not ours.
    return if (wrongWay) RoutePlace.None else RoutePlace.Unsure
}

private data class Sample(val at: Double, val point: GeoPoint, val bearing: Double)

/** Points along the line every [SampleMeters], with the line's direction at each. */
private fun sample(line: PlaceLine): List<Sample> {
    val pts = line.points
    if (pts.size < 2) return emptyList()
    val sums = DoubleArray(pts.size)
    for (k in 1 until pts.size) sums[k] = sums[k - 1] + metersBetween(pts[k - 1], pts[k])
    val total = sums.last()
    if (total <= 0.0) return emptyList()
    val out = mutableListOf<Sample>()
    var k = 1
    var at = 0.0
    while (true) {
        val target = minOf(at, total)
        while (k < pts.size - 1 && sums[k] < target) k++
        val span = sums[k] - sums[k - 1]
        val f = if (span <= 0.0) 0.0 else ((target - sums[k - 1]) / span).coerceIn(0.0, 1.0)
        val a = pts[k - 1]
        val b = pts[k]
        out += Sample(target, GeoPoint(a.lat + (b.lat - a.lat) * f, a.lon + (b.lon - a.lon) * f), no.kasseth.ttlauncher.feature.road.bearing(a, b))
        if (target >= total) break
        at += SampleMeters
    }
    return out
}

/** The road ahead is checked against the route this often. */
private const val FollowStepMeters = 25.0

/** The road ahead counts as the route while it stays this near it: Google's line and NVDB's may lie a little apart. */
private const val FollowNearMeters = 30.0

/**
 * Whether the route follows the car's road ahead ([pieces], the first starting at the car) for [meters] and a
 * little past, the car being [carAlong] metres along the route: every few metres of the road must lie near
 * the route, the route moving on. False where the road goes another way than the route, or on past the
 * destination.
 */
fun roadFollowsRoute(pieces: List<no.kasseth.ttlauncher.feature.road.AheadPiece>, route: RouteLine, carAlong: Double, meters: Double): Boolean {
    val roadEnd = pieces.maxOfOrNull { it.startMeters + it.lengthMeters } ?: return false
    val until = minOf(meters + FollowStepMeters, roadEnd)
    var last = carAlong - FollowNearMeters
    var at = 0.0
    while (at <= until) {
        val piece = pieces.firstOrNull { at >= it.startMeters - 1e-6 && at <= it.startMeters + it.lengthMeters + 1e-6 } ?: return false
        val into = at - piece.startMeters
        val offset = if (piece.toOffset >= piece.fromOffset) piece.fromOffset + into else piece.fromOffset - into
        val point = piece.link.pointAt(offset)
        val hit = route.locate(point, FollowNearMeters, after = last) ?: return false
        if (hit.along < last) return false
        last = hit.along - FollowNearMeters
        at += FollowStepMeters
    }
    return true
}

/** The padding for point places, for [placeLine]. */
const val PlacePadMeters = PointPadMeters
