package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel

private const val EarthRadius = 6_371_000.0
private const val MetersPerLat = EarthRadius * PI / 180

enum class LinkKind { ROAD, RAMP, ROUNDABOUT, OTHER }

/** Public roads: European, national, county and municipal. The rest are private or forest roads. */
enum class RoadCategory { E, R, F, K, OTHER }

/**
 * Where a carriageway of a divided road lies on the road's centre line, which most of NVDB's objects
 * (cameras, signs, limits) are placed on. [with] is true when the carriageway runs the centre line's way.
 */
data class ParentPlacement(val sequence: Long, val from: Double, val to: Double, val with: Boolean)

/**
 * Where a link lies in NVDB's road reference ('vegsystemreferanse'): [road] such as "FV715" or "EV6", in
 * [county], section [section] and subsection [subsection], from [fromMeter] to [toMeter]. [metering] is
 * true when the metres grow in the sequence's own direction ('retning' MED). Only for the road itself, never
 * an arm such as a ramp, and only for roads in use ('fase' V). Checked against a real answer for Fv 715
 * (2026-12-26): "FV715 S3D1 m0-3391".
 */
data class RoadSection(
    val road: String,
    val county: Int?,
    val section: Int,
    val subsection: Int,
    val fromMeter: Double,
    val toMeter: Double,
    val metering: Boolean,
) {
    /** The metre where a point [share] of the way along the link's points lies. */
    fun meterAt(share: Double): Double {
        val t = share.coerceIn(0.0, 1.0)
        return if (metering) fromMeter + (toMeter - fromMeter) * t else toMeter - (toMeter - fromMeter) * t
    }
}

/**
 * One piece of NVDB's road network that a car can drive on: a segment of a road link sequence, from
 * relative position [from] to [to] on [sequence], between two nodes. The [points] run from [startNode] to
 * [endNode], in the sequence's own direction. [road] is a short name such as "E6" or "Fv 152", [street]
 * the address name where there is one. [travel] says whether it is one-way, as each carriageway of a
 * divided road is: [Travel.WITH] in the order of the points. [section] is its place in the road reference.
 */
data class RoadLink(
    val id: String,
    val sequence: Long,
    val from: Double,
    val to: Double,
    val startNode: String,
    val endNode: String,
    val kind: LinkKind,
    val category: RoadCategory,
    val road: String?,
    val street: String?,
    val points: List<GeoPoint>,
    val parent: ParentPlacement? = null,
    val travel: Travel = Travel.BOTH,
    val section: RoadSection? = null,
) {
    /** Metres from the first point to each point. */
    private val distances: DoubleArray = DoubleArray(points.size).also { sums ->
        for (i in 1 until points.size) sums[i] = sums[i - 1] + meters(points[i - 1], points[i])
    }

    val length: Double get() = distances.lastOrNull() ?: 0.0

    val south = points.minOf { it.lat }
    val north = points.maxOf { it.lat }
    val west = points.minOf { it.lon }
    val east = points.maxOf { it.lon }

    /** The relative position on [sequence] of the point [offset] metres from the start. */
    fun positionAt(offset: Double): Double {
        if (length <= 0.0) return from
        return from + (to - from) * (offset / length).coerceIn(0.0, 1.0)
    }

    /** The point [offset] metres along the link. */
    fun pointAt(offset: Double): GeoPoint {
        if (points.size == 1) return points[0]
        val target = offset.coerceIn(0.0, length)
        var i = 1
        while (i < points.size - 1 && distances[i] < target) i++
        val a = points[i - 1]
        val b = points[i]
        val span = distances[i] - distances[i - 1]
        val t = if (span <= 0.0) 0.0 else (target - distances[i - 1]) / span
        return GeoPoint(a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
    }

    /** The link's direction at [offset] metres, in degrees from north, in the order of its points. */
    fun bearingAt(offset: Double): Double {
        val target = offset.coerceIn(0.0, length)
        var i = 1
        while (i < points.size - 1 && distances[i] < target) i++
        return bearing(points[i - 1], points[i])
    }

    /** Whether [lat], [lon] is within [margin] metres of the link's bounding box. */
    fun near(lat: Double, lon: Double, margin: Double): Boolean {
        val dLat = margin / MetersPerLat
        val dLon = dLat / cos(lat * PI / 180).coerceAtLeast(0.1)
        return lat in (south - dLat)..(north + dLat) && lon in (west - dLon)..(east + dLon)
    }

    /** The nearest point on the link: its distance in metres, offset along the link, and direction there. */
    fun project(lat: Double, lon: Double): Projection {
        val metersPerLon = MetersPerLat * cos(lat * PI / 180)
        var best = Projection(Double.MAX_VALUE, 0.0, 0.0)
        for (i in 0 until points.size - 1) {
            val ax = (points[i].lon - lon) * metersPerLon
            val ay = (points[i].lat - lat) * MetersPerLat
            val bx = (points[i + 1].lon - lon) * metersPerLon
            val by = (points[i + 1].lat - lat) * MetersPerLat
            val dx = bx - ax
            val dy = by - ay
            val lengthSquared = dx * dx + dy * dy
            if (lengthSquared == 0.0) continue
            val t = (-(ax * dx + ay * dy) / lengthSquared).coerceIn(0.0, 1.0)
            val distance = hypot(ax + t * dx, ay + t * dy)
            if (distance < best.distance) {
                val span = distances[i + 1] - distances[i]
                best = Projection(distance, distances[i] + t * span, (atan2(dx, dy) * 180 / PI + 360) % 360)
            }
        }
        return best
    }

    /** The node the car leaves by when driving [forward], and the one it came in by. */
    fun exitNode(forward: Boolean) = if (forward) endNode else startNode

    fun entryNode(forward: Boolean) = if (forward) startNode else endNode

    /** Whether the two links meet at a node. */
    fun touches(other: RoadLink) =
        startNode == other.startNode || startNode == other.endNode || endNode == other.startNode || endNode == other.endNode

    /** Whether a car may drive the link the way of its points ([forward]) or against them. */
    fun allows(forward: Boolean) = travel == Travel.BOTH || (travel == Travel.WITH) == forward

    /** A public road of category E, R, F or K. */
    val public: Boolean get() = category != RoadCategory.OTHER

    /** The road-reference metre at [offset] metres along the link, if the link has a section. */
    fun meterAt(offset: Double): Double? = section?.meterAt(if (length <= 0.0) 0.0 else offset / length)

    /** Whether the metres grow when the link is driven [forward]; null without a section. */
    fun metresGrow(forward: Boolean): Boolean? = section?.let { it.metering == forward }
}

data class Projection(val distance: Double, val offset: Double, val bearing: Double)

/** Metres between two points, on a flat projection, good for the short distances along a road. */
fun meters(a: GeoPoint, b: GeoPoint): Double {
    val metersPerLon = MetersPerLat * cos((a.lat + b.lat) / 2 * PI / 180)
    return hypot((b.lon - a.lon) * metersPerLon, (b.lat - a.lat) * MetersPerLat)
}

/** The direction from [a] to [b] in degrees from north. */
fun bearing(a: GeoPoint, b: GeoPoint): Double {
    val metersPerLon = MetersPerLat * cos((a.lat + b.lat) / 2 * PI / 180)
    return (atan2((b.lon - a.lon) * metersPerLon, (b.lat - a.lat) * MetersPerLat) * 180 / PI + 360) % 360
}
