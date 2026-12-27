package no.kasseth.ttlauncher.feature.traffic

import no.kasseth.ttlauncher.feature.speed.GeoPoint

/**
 * A closure is checked against the route when its display point is this near the route ahead: a long
 * closure has one point only, which may lie far from where the route meets it.
 */
const val ClosureNearRouteMeters = 40_000.0

/** Other messages are checked when their display point is this near the route ahead. */
const val OtherNearRouteMeters = 2_000.0

/** At most this many sequence shapes are kept, in memory only. */
private const val MaxShapes = 400

/** How many records near the route were checked, and what came of it: for the log, counts only. */
data class MatchCounts(val near: Int, val sure: Int, val unsure: Int, val waiting: Int)

/** The records the route surely runs along, the sequences whose shape is wanted from NVDB, and the counts. */
data class RouteMatches(val places: Map<String, RoutePlace.Sure>, val wanted: List<Long>, val counts: MatchCounts)

/**
 * Matches road messages to the route Google drives, by the shape of each place's road link sequence (see
 * [matchPlace]). A shape comes from the road tiles when they hold all of the place, otherwise from NVDB,
 * asked for by the sequence id alone; shapes are kept in memory, never on disk. Results are kept until the
 * route changes. Not thread safe: one call at a time.
 */
class RouteMatcher {
    private var version: Int? = null
    private var line: RouteLine? = null
    private data class Judged(val near: Boolean, val place: RoutePlace)

    private val results = HashMap<String, Judged>()
    private val shapes = object : LinkedHashMap<Long, List<ShapePart>?>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, List<ShapePart>?>) = size > MaxShapes
    }

    fun hasShape(sequence: Long) = sequence in shapes

    /** The parts NVDB gave for [sequence], or null when it gave none or has not been asked. */
    fun shape(sequence: Long): List<ShapePart>? = shapes[sequence]

    /** NVDB's answer for [sequence]: its parts, or null when it gave none that can be used. */
    fun putShape(sequence: Long, parts: List<ShapePart>?) {
        shapes[sequence] = parts?.takeIf { it.isNotEmpty() }
    }

    /** The route to match against; a new [routeVersion] forgets the results for the old one. */
    fun setRoute(routeVersion: Int, route: RouteLine) {
        if (routeVersion == version) return
        version = routeVersion
        line = route
        results.clear()
    }

    fun clearRoute() {
        version = null
        line = null
        results.clear()
    }

    /**
     * Matches [records] near the route ahead of [carAlong]. [tileShape] gives a sequence's parts from the
     * road tiles when they hold the whole place.
     */
    fun update(
        carAlong: Double,
        records: List<RoadMessage>,
        tileShape: (sequence: Long, from: Double, to: Double) -> List<ShapePart>?,
    ): RouteMatches {
        val route = line ?: return RouteMatches(emptyMap(), emptyList(), MatchCounts(0, 0, 0, 0))
        val places = HashMap<String, RoutePlace.Sure>()
        val wanted = LinkedHashSet<Long>()
        var near = 0
        var sure = 0
        var unsure = 0
        var waiting = 0
        for (record in records) {
            if (!isAlerted(record.kind) || record.places.isEmpty()) continue
            val cacheKey = "${record.key}#${record.version}"
            val judged = results[cacheKey] ?: run {
                if (!nearRoute(record, route, carAlong)) Judged(false, RoutePlace.None) else judge(record, route, tileShape, wanted)?.let { Judged(true, it) }
            }?.also { results[cacheKey] = it }
            if (judged == null) {
                near++
                waiting++
                continue
            }
            if (!judged.near) continue
            near++
            when (val result = judged.place) {
                is RoutePlace.Sure -> {
                    sure++
                    places[record.key] = result
                }
                RoutePlace.Unsure -> unsure++
                RoutePlace.None -> Unit
            }
        }
        return RouteMatches(places, wanted.toList(), MatchCounts(near, sure, unsure, waiting))
    }

    /**
     * What [route] says about [record] with the shapes known now, without asking for more; null when a shape
     * is missing. For the reason given when the route changes.
     */
    fun judgeKnown(record: RoadMessage, route: RouteLine, tileShape: (Long, Double, Double) -> List<ShapePart>?): RoutePlace? =
        judge(record, route, tileShape, wanted = null)

    private fun judge(
        record: RoadMessage,
        route: RouteLine,
        tileShape: (Long, Double, Double) -> List<ShapePart>?,
        wanted: MutableSet<Long>?,
    ): RoutePlace? {
        var best: RoutePlace = RoutePlace.None
        var missing = false
        for (place in record.places) {
            val r = if (record.kind.isFerry) {
                // Only NVDB's own answer says which segments are ferry; the place is already the crossing.
                if (place.sequence !in shapes) {
                    missing = true
                    wanted?.add(place.sequence)
                    continue
                }
                val crossing = shapes[place.sequence]?.let { crossingAt(it, place.from) } ?: continue
                matchFerry(route, crossing, place.travel)
            } else {
                val parts = tileShape(place.sequence, place.from, place.to) ?: run {
                    if (place.sequence in shapes) shapes[place.sequence] else null.also { missing = true; wanted?.add(place.sequence) }
                } ?: continue
                val line = placeLine(parts, place.from, place.to, PlacePadMeters) ?: continue
                matchPlace(route, line, place.travel)
            }
            when (r) {
                is RoutePlace.Sure -> if (best.let { it !is RoutePlace.Sure || r.entry < it.entry }) best = r
                RoutePlace.Unsure -> if (best == RoutePlace.None) best = r
                RoutePlace.None -> Unit
            }
        }
        if (best is RoutePlace.Sure) return best
        return if (missing) null else best
    }

    private fun nearRoute(record: RoadMessage, route: RouteLine, carAlong: Double): Boolean {
        val lat = record.lat ?: return false
        val lon = record.lon ?: return false
        // A ferry's point lies out on the water, maybe far from Google's line over it.
        val wide = record.kind == MessageKind.CLOSED || record.kind.isFerry
        val limit = if (wide) ClosureNearRouteMeters else OtherNearRouteMeters
        val step = if (wide) 2_000.0 else 500.0
        return route.roughDistance(GeoPoint(lat, lon), from = (carAlong - 1_000).coerceAtLeast(0.0), step = step) <= limit + step
    }
}
