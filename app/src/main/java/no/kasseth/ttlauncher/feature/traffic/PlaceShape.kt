package no.kasseth.ttlauncher.feature.traffic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import no.kasseth.ttlauncher.feature.road.RoadLink
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.NvdbBase

/*
 * A message's place on the route is found from the shape of its road link sequence. Checked against a real
 * answer (2026-12-27): `/vegnett/api/v4/veglenkesekvenser/segmentert/72360?srid=4326` gives the sequence's
 * segments, each with `startposisjon`, `sluttposisjon` and a `LINESTRING Z (lat lon z, ...)` in the sequence's
 * own direction, 2.8 KB for 7.2 km of Fv 715. Only the sequence id, which the message itself gives, is sent:
 * never the route or the car's position.
 */

/**
 * One segment of a road link sequence: relative positions [from] to [to], its [points] in the sequence's
 * direction. [ferry] for a ferry link (`typeVeg_sosi` "bilferje" or "passasjerferje"), known only from NVDB.
 */
data class ShapePart(val from: Double, val to: Double, val points: List<GeoPoint>, val ferry: Boolean = false)

private val FerryTypes = setOf("bilferje", "passasjerferje")

/** Where to ask NVDB for a sequence's segments with their shape. */
fun shapeUrl(sequence: Long): String = "$NvdbBase/vegnett/api/v4/veglenkesekvenser/segmentert/$sequence?srid=4326"

private val json = Json { ignoreUnknownKeys = true }

/**
 * The segments of [sequence] in NVDB's answer, lowest position first. Segments that have ended (a
 * `sluttdato`) are left out. Null when the answer is not readable; empty when it has no usable segment.
 */
fun parseShape(text: String, sequence: Long): List<ShapePart>? = try {
    val root = json.parseToJsonElement(text)
    val items = (root as? JsonArray) ?: ((root as? JsonObject)?.get("objekter") as? JsonArray)
    items?.mapNotNull { item ->
        val o = item as? JsonObject ?: return@mapNotNull null
        if ((o["veglenkesekvensid"] as? JsonPrimitive)?.content?.toLongOrNull() != sequence) return@mapNotNull null
        val ended = (o["metadata"] as? JsonObject)?.get("sluttdato") as? JsonPrimitive
        if (ended != null && ended.content != "null") return@mapNotNull null
        val from = (o["startposisjon"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
        val to = (o["sluttposisjon"] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
        val wkt = ((o["geometri"] as? JsonObject)?.get("wkt") as? JsonPrimitive)?.content ?: return@mapNotNull null
        val points = parseLineString(wkt) ?: return@mapNotNull null
        val ferry = (o["typeVeg_sosi"] as? JsonPrimitive)?.content in FerryTypes
        if (points.size < 2 || to <= from) null else ShapePart(from, to, points, ferry)
    }?.sortedBy { it.from }
} catch (_: Exception) {
    null
}

/** "LINESTRING Z (63.45 10.20 2.1, ...)" with latitude first, as NVDB gives it with srid 4326. */
internal fun parseLineString(wkt: String): List<GeoPoint>? {
    val open = wkt.indexOf('(')
    val close = wkt.lastIndexOf(')')
    if (open < 0 || close <= open) return null
    return wkt.substring(open + 1, close).split(',').map { pair ->
        val p = pair.trim().split(' ').filter { it.isNotEmpty() }
        val lat = p.getOrNull(0)?.toDoubleOrNull() ?: return null
        val lon = p.getOrNull(1)?.toDoubleOrNull() ?: return null
        GeoPoint(lat, lon)
    }
}

/**
 * The parts of [sequence] from the road tiles, when the tiles hold all of it from [from] to [to]; null
 * otherwise, so a place half outside the tiles is asked of NVDB rather than matched on half its shape.
 */
fun shapeFromLinks(links: Collection<RoadLink>, sequence: Long, from: Double, to: Double): List<ShapePart>? {
    val own = links.filter { it.sequence == sequence && it.points.size >= 2 && it.to > it.from }.sortedBy { it.from }
    if (own.isEmpty()) return null
    var reached = from
    for (link in own) {
        if (link.from > reached + 1e-6) break
        reached = maxOf(reached, link.to)
        if (reached >= to - 1e-6) break
    }
    if (reached < to - 1e-6 || own.first().from > from + 1e-6) return null
    return own.map { ShapePart(it.from, it.to, it.points) }
}

/**
 * The line of a place from [from] to [to] on a sequence of [parts], in the sequence's direction. A point
 * place, or one shorter than twice [padMeters], is widened to [padMeters] each way, so its direction can be
 * judged. Null when the parts do not reach the place.
 */
fun placeLine(parts: List<ShapePart>, from: Double, to: Double, padMeters: Double = 0.0): PlaceLine? {
    if (parts.isEmpty()) return null
    val pieces = parts.map { part -> part to lengths(part.points) }
    // Metres per unit of relative position, from the part that holds the place.
    fun metersAt(position: Double): Double? {
        var before = 0.0
        for ((part, sums) in pieces) {
            val length = sums.last()
            if (position <= part.to + 1e-9 && position >= part.from - 1e-9) {
                val share = ((position - part.from) / (part.to - part.from)).coerceIn(0.0, 1.0)
                return before + share * length
            }
            before += length
        }
        return null
    }
    val start = metersAt(from) ?: return null
    val end = metersAt(to) ?: return null
    val placeLength = end - start
    val pad = if (placeLength < 2 * padMeters) padMeters else 0.0
    val all = pieces.flatMap { (part, _) -> part.points }
    val allSums = lengths(all)
    val a = (start - pad).coerceAtLeast(0.0)
    val b = (end + pad).coerceAtMost(allSums.last())
    if (b <= a && placeLength > 0.0) return null
    val points = mutableListOf(pointOn(all, allSums, a))
    for (i in all.indices) if (allSums[i] > a && allSums[i] < b) points += all[i]
    points += pointOn(all, allSums, b)
    return PlaceLine(points, placeStart = start - a, placeLength = placeLength)
}

/**
 * A place's line in the sequence's direction: [placeStart] metres in, the place itself begins, and it is
 * [placeLength] metres long (0 for a point); the rest is padding to judge the direction.
 */
data class PlaceLine(val points: List<GeoPoint>, val placeStart: Double, val placeLength: Double)

private fun lengths(points: List<GeoPoint>): DoubleArray = DoubleArray(points.size).also { s ->
    for (i in 1 until points.size) s[i] = s[i - 1] + metersBetween(points[i - 1], points[i])
}

private fun pointOn(points: List<GeoPoint>, sums: DoubleArray, at: Double): GeoPoint {
    if (points.size == 1) return points[0]
    var i = 1
    while (i < points.size - 1 && sums[i] < at) i++
    val span = sums[i] - sums[i - 1]
    val t = if (span <= 0.0) 0.0 else ((at - sums[i - 1]) / span).coerceIn(0.0, 1.0)
    val p = points[i - 1]
    val q = points[i]
    return GeoPoint(p.lat + (q.lat - p.lat) * t, p.lon + (q.lon - p.lon) * t)
}
