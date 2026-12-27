package no.kasseth.ttlauncher.feature.traffic

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import no.kasseth.ttlauncher.feature.speed.GeoPoint

private const val MetersPerLat = 6_371_000.0 * PI / 180

/** The grid's cells, in metres, for finding the route's pieces near a point. */
private const val CellMeters = 250.0

/** Where a point lies against the route: [distance] metres off it, [along] metres from its start, the route's [bearing] there. */
data class RouteHit(val distance: Double, val along: Double, val bearing: Double)

/**
 * The route Google drives, as a line of points from where it starts to the destination, with the metres
 * along it and a grid to find quickly what lies near a point. Kept in memory only: the route is never saved
 * or logged.
 */
class RouteLine(val points: List<GeoPoint>) {
    private val refLat = points.firstOrNull()?.lat ?: 0.0
    private val metersPerLon = MetersPerLat * cos(refLat * PI / 180)
    private val xs = DoubleArray(points.size) { (points[it].lon) * metersPerLon }
    private val ys = DoubleArray(points.size) { (points[it].lat) * MetersPerLat }
    private val sums = DoubleArray(points.size).also { s ->
        for (i in 1 until points.size) s[i] = s[i - 1] + hypot(xs[i] - xs[i - 1], ys[i] - ys[i - 1])
    }
    private val grid: Map<Long, IntArray> = buildGrid()

    val length: Double get() = sums.lastOrNull() ?: 0.0

    private fun cell(cx: Int, cy: Int): Long = (cx.toLong() shl 32) or (cy.toLong() and 0xffffffffL)

    private fun buildGrid(): Map<Long, IntArray> {
        val cells = HashMap<Long, MutableList<Int>>()
        for (i in 0 until points.size - 1) {
            val x0 = floor(minOf(xs[i], xs[i + 1]) / CellMeters).toInt()
            val x1 = floor(maxOf(xs[i], xs[i + 1]) / CellMeters).toInt()
            val y0 = floor(minOf(ys[i], ys[i + 1]) / CellMeters).toInt()
            val y1 = floor(maxOf(ys[i], ys[i + 1]) / CellMeters).toInt()
            for (cx in x0..x1) for (cy in y0..y1) cells.getOrPut(cell(cx, cy)) { mutableListOf() } += i
        }
        return cells.mapValues { it.value.toIntArray() }
    }

    /**
     * The route's pieces within [within] metres of [p] (at most one cell's size), each as its nearest point.
     * Several when the route passes the same place twice.
     */
    fun hits(p: GeoPoint, within: Double): List<RouteHit> {
        if (points.size < 2) return emptyList()
        val x = p.lon * metersPerLon
        val y = p.lat * MetersPerLat
        val cx = floor(x / CellMeters).toInt()
        val cy = floor(y / CellMeters).toInt()
        val seen = HashSet<Int>()
        val found = mutableListOf<RouteHit>()
        for (dx in -1..1) for (dy in -1..1) {
            val list = grid[cell(cx + dx, cy + dy)] ?: continue
            for (i in list) {
                if (!seen.add(i)) continue
                val hit = segmentHit(i, x, y)
                if (hit.distance <= within) found += hit
            }
        }
        return found
    }

    /** The nearest point of the route to [p] within [within] metres, preferring the first at or after [after] metres along it. */
    fun locate(p: GeoPoint, within: Double, after: Double = 0.0): RouteHit? {
        val hits = hits(p, within)
        return hits.filter { it.along >= after }.minByOrNull { it.along } ?: hits.minByOrNull { it.distance }
    }

    /** The shortest distance from [p] to the route from [from] metres along it on, checked every [step] metres; for a first, rough filter. */
    fun roughDistance(p: GeoPoint, from: Double = 0.0, step: Double = 500.0): Double {
        var best = Double.MAX_VALUE
        var along = from
        while (along <= length) {
            best = minOf(best, metersBetween(pointAt(along), p))
            along += step
        }
        return minOf(best, metersBetween(pointAt(length), p))
    }

    /** The point [along] metres from the start. */
    fun pointAt(along: Double): GeoPoint {
        if (points.size == 1) return points[0]
        val i = segmentAt(along)
        val span = sums[i + 1] - sums[i]
        val t = if (span <= 0.0) 0.0 else ((along.coerceIn(0.0, length) - sums[i]) / span).coerceIn(0.0, 1.0)
        val a = points[i]
        val b = points[i + 1]
        return GeoPoint(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    /** The route's direction [along] metres from the start, in degrees from north. */
    fun bearingAt(along: Double): Double {
        if (points.size < 2) return 0.0
        val i = segmentAt(along)
        return bearingOf(xs[i + 1] - xs[i], ys[i + 1] - ys[i])
    }

    private fun segmentAt(along: Double): Int {
        val target = along.coerceIn(0.0, length)
        var low = 0
        var high = points.size - 2
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (sums[mid] <= target) low = mid else high = mid - 1
        }
        return low
    }

    private fun segmentHit(i: Int, x: Double, y: Double): RouteHit {
        val ax = xs[i] - x
        val ay = ys[i] - y
        val dx = xs[i + 1] - xs[i]
        val dy = ys[i + 1] - ys[i]
        val lengthSquared = dx * dx + dy * dy
        val t = if (lengthSquared == 0.0) 0.0 else (-(ax * dx + ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
        return RouteHit(hypot(ax + t * dx, ay + t * dy), sums[i] + t * (sums[i + 1] - sums[i]), bearingOf(dx, dy))
    }
}

private fun bearingOf(dx: Double, dy: Double) = (atan2(dx, dy) * 180 / PI + 360) % 360

/** Metres between two points on a flat projection, good for the distances here. */
internal fun metersBetween(a: GeoPoint, b: GeoPoint): Double {
    val metersPerLon = MetersPerLat * cos((a.lat + b.lat) / 2 * PI / 180)
    return hypot((b.lon - a.lon) * metersPerLon, (b.lat - a.lat) * MetersPerLat)
}

/** The smallest angle between two directions, 0 to 180 degrees. */
internal fun angleBetween(a: Double, b: Double): Double {
    val d = abs(a - b) % 360
    return if (d > 180) 360 - d else d
}
