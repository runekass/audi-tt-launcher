package no.kasseth.ttlauncher.feature.speed

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot

/** Roads closer than this are always considered; beyond it only within the position's accuracy. */
const val MinReachMeters = 20.0
const val MaxReachMeters = 50.0

/** A road whose direction differs more than this from the car's is a crossing or parallel road, not ours. */
const val BearingToleranceDegrees = 40.0

/** Another road with a different limit this much further away than the nearest makes the match unsure. */
const val AmbiguousMeters = 8.0

private const val EarthRadius = 6_371_000.0

/** [bearing] in degrees from north, only when moving fast enough for it to mean something. */
data class Fix(val lat: Double, val lon: Double, val accuracyMeters: Float, val bearing: Float? = null)

sealed interface Match {
    data class Limit(val kmh: Int, val distanceMeters: Double) : Match

    /** No road with a known limit near enough. */
    data object NoRoad : Match

    /** Roads with different limits are equally likely, such as a ramp beside a motorway. */
    data object Unsure : Match
}

/**
 * The limit of the road the car is most likely on. Prefers saying [Match.Unsure] over guessing, since a
 * wrong limit is worse than none.
 */
fun matchLimit(fix: Fix, stretches: Collection<LimitStretch>): Match {
    val reach = fix.accuracyMeters.toDouble().coerceIn(MinReachMeters, MaxReachMeters)
    val candidates = stretches.mapNotNull { stretch ->
        val nearest = stretch.lines.mapNotNull { nearestOnLine(fix, it) }.minByOrNull { it.distance }
            ?: return@mapNotNull null
        if (nearest.distance > reach) return@mapNotNull null
        if (fix.bearing != null && roadAngle(fix.bearing.toDouble(), nearest.bearing) > BearingToleranceDegrees) {
            return@mapNotNull null
        }
        stretch.kmh to nearest.distance
    }
    val best = candidates.minByOrNull { it.second } ?: return Match.NoRoad
    val rival = candidates.any { it.first != best.first && it.second - best.second < AmbiguousMeters }
    return if (rival) Match.Unsure else Match.Limit(best.first, best.second)
}

private class Nearest(val distance: Double, val bearing: Double)

/** Distance from the fix to the line and the line's direction there, on a flat projection around the fix. */
private fun nearestOnLine(fix: Fix, line: List<GeoPoint>): Nearest? {
    val metersPerLat = EarthRadius * PI / 180
    val metersPerLon = metersPerLat * cos(fix.lat * PI / 180)
    var best: Nearest? = null
    for (i in 0 until line.size - 1) {
        val ax = (line[i].lon - fix.lon) * metersPerLon
        val ay = (line[i].lat - fix.lat) * metersPerLat
        val bx = (line[i + 1].lon - fix.lon) * metersPerLon
        val by = (line[i + 1].lat - fix.lat) * metersPerLat
        val dx = bx - ax
        val dy = by - ay
        val lengthSquared = dx * dx + dy * dy
        if (lengthSquared == 0.0) continue
        val t = (-(ax * dx + ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
        val distance = hypot(ax + t * dx, ay + t * dy)
        if (best == null || distance < best.distance) {
            best = Nearest(distance, (atan2(dx, dy) * 180 / PI + 360) % 360)
        }
    }
    return best
}

/** The angle between a heading and a road, which can be driven either way: 0 to 90 degrees. */
fun roadAngle(heading: Double, road: Double): Double {
    val difference = abs(heading - road) % 180
    return minOf(difference, 180 - difference)
}
