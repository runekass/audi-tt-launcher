package no.kasseth.ttlauncher.feature.speed

import java.time.LocalDateTime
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

/**
 * A variable limit on the car's road. [active] is true when its schedule says it holds now, null when that
 * cannot be known, such as an environmental limit switched on only on bad-air days.
 */
data class VariableNote(val kind: VariableKind, val active: Boolean?)

sealed interface Match {
    /** [roadKmh] is the road's ordinary limit, which differs from [kmh] while a variable limit holds. */
    data class Limit(
        val kmh: Int,
        val distanceMeters: Double,
        val variable: VariableNote? = null,
        val roadKmh: Int = kmh,
    ) : Match

    /** No road with a known limit near enough. */
    data object NoRoad : Match

    /** Roads with different limits are equally likely, such as a ramp beside a motorway. */
    data object Unsure : Match
}

/**
 * The limit of the road the car is most likely on. Prefers saying [Match.Unsure] over guessing, since a
 * wrong limit is worse than none.
 *
 * A limit that holds one way only counts when the car's heading is known and goes that way; without a
 * heading the two directions of a road are rivals, so the answer is unsure. A variable limit (type 721) on
 * the same road replaces the ordinary one while its schedule holds; when the schedule cannot be known, the
 * ordinary limit is kept and the note says another may apply.
 *
 * [previous] is the ordinary limit of the road the car was just on. When roads with different limits compete and
 * one of them has that limit, the car is taken to still be on its road, as when it passes a ramp beside
 * the motorway; once it takes the ramp, the ramp's road is the only one near and wins.
 */
fun matchLimit(
    fix: Fix,
    stretches: Collection<LimitStretch>,
    now: LocalDateTime = LocalDateTime.now(),
    previous: Int? = null,
): Match {
    val reach = fix.accuracyMeters.toDouble().coerceIn(MinReachMeters, MaxReachMeters)
    val candidates = stretches.mapNotNull { stretch -> candidate(fix, stretch, reach) }
    val ordinary = candidates.filter { it.stretch.rule == null }
    val nearest = ordinary.minByOrNull { it.distance } ?: return Match.NoRoad
    val competing = ordinary.filter { it.distance - nearest.distance < AmbiguousMeters }
    val best = if (competing.all { it.stretch.kmh == nearest.stretch.kmh }) {
        nearest
    } else {
        competing.filter { it.stretch.kmh == previous }.minByOrNull { it.distance } ?: return Match.Unsure
    }

    val variable = candidates.filter { it.stretch.rule != null && it.distance - best.distance < AmbiguousMeters }
    val active = variable.filter { it.stretch.rule!!.appliesAt(now) == true }.minByOrNull { it.stretch.kmh }
    if (active != null) {
        return Match.Limit(
            active.stretch.kmh,
            best.distance,
            VariableNote(active.stretch.rule!!.kind, true),
            roadKmh = best.stretch.kmh,
        )
    }
    val possible = variable.firstOrNull { it.stretch.rule!!.appliesAt(now) == null }
    return Match.Limit(best.stretch.kmh, best.distance, possible?.let { VariableNote(it.stretch.rule!!.kind, null) })
}

private class Candidate(val stretch: LimitStretch, val distance: Double)

private fun candidate(fix: Fix, stretch: LimitStretch, reach: Double): Candidate? {
    val nearest = stretch.lines.mapNotNull { nearestOnLine(fix, it) }.minByOrNull { it.distance } ?: return null
    if (nearest.distance > reach) return null
    val heading = fix.bearing?.toDouble()
    if (heading != null && roadAngle(heading, nearest.bearing) > BearingToleranceDegrees) return null
    if (stretch.travel != Travel.BOTH) {
        // One way only: without a heading it stays a candidate, so the other way makes the match unsure.
        if (heading != null) {
            val way = if (stretch.travel == Travel.WITH) nearest.bearing else (nearest.bearing + 180) % 360
            if (headingAngle(heading, way) > BearingToleranceDegrees) return null
        }
    }
    return Candidate(stretch, nearest.distance)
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

/** The angle between two headings: 0 to 180 degrees. */
fun headingAngle(heading: Double, other: Double): Double {
    val difference = abs(heading - other) % 360
    return minOf(difference, 360 - difference)
}
