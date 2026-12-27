package no.kasseth.ttlauncher.feature.traffic

import java.time.Instant
import no.kasseth.ttlauncher.feature.speed.Travel
import no.kasseth.ttlauncher.feature.traffic.RouteTestGeometry.line
import no.kasseth.ttlauncher.feature.traffic.RouteTestGeometry.p
import no.kasseth.ttlauncher.feature.traffic.RouteTestGeometry.sequence
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The route runs 40 km straight north from (0, 0); roads are made up around it. */
class RouteMatchTest {
    private val route = RouteLine(line(0.0 to 0.0, 0.0 to 40_000.0))

    private fun match(parts: List<ShapePart>, from: Double, to: Double, travel: Travel = Travel.BOTH) =
        matchPlace(route, placeLine(parts, from, to, PlacePadMeters)!!, travel)

    private val alongRoute = sequence(line(0.0 to 1_000.0, 0.0 to 2_000.0, step = 20.0))

    @Test
    fun stretchOnTheRoute() {
        val sure = match(alongRoute, 0.2, 0.4) as RoutePlace.Sure
        assertEquals(1_200.0, sure.entry, 10.0)
        assertEquals(1_400.0, sure.exit, 10.0)
    }

    @Test
    fun shortClosureOfTwentyMetres() {
        // Shorter than 50 m: the whole place is enough.
        val sure = match(alongRoute, 0.50, 0.52) as RoutePlace.Sure
        assertEquals(1_500.0, sure.entry, 6.0)
    }

    @Test
    fun pointOnTheRoute() {
        val sure = match(sequence(line(0.0 to 3_000.0, 0.0 to 4_000.0, step = 20.0)), 0.5, 0.5) as RoutePlace.Sure
        assertEquals(3_500.0, sure.entry, 6.0)
    }

    @Test
    fun crossingRoadIsNoMatch() {
        // A road east–west across the route, as at a bridge or a junction.
        val crossing = sequence(line(-500.0 to 5_000.0, 500.0 to 5_000.0, step = 20.0))
        assertTrue(match(crossing, 0.4, 0.6) !is RoutePlace.Sure)
        assertTrue(match(crossing, 0.5, 0.5) !is RoutePlace.Sure)
    }

    @Test
    fun parallelRoadIsNoMatch() {
        val beside = sequence(line(40.0 to 1_000.0, 40.0 to 2_000.0, step = 20.0))
        assertEquals(RoutePlace.None, match(beside, 0.2, 0.4))
    }

    @Test
    fun onlyTheWayItHolds() {
        // The sequence runs north as the route does: a place for traffic against it is not the route's.
        assertEquals(RoutePlace.None, match(alongRoute, 0.2, 0.4, Travel.AGAINST))
        assertTrue(match(alongRoute, 0.2, 0.4, Travel.WITH) is RoutePlace.Sure)
        // A sequence drawn south: the route drives against it.
        val southward = sequence(line(0.0 to 2_000.0, 0.0 to 1_000.0, step = 20.0))
        assertTrue(match(southward, 0.2, 0.4, Travel.AGAINST) is RoutePlace.Sure)
        assertEquals(RoutePlace.None, match(southward, 0.2, 0.4, Travel.WITH))
    }

    @Test
    fun touchingTheRouteForLessThanFiftyMetresIsUnsure() {
        // A road that joins the route and leaves again after 30 m: not surely the route's road.
        val brief = sequence(line(-1_000.0 to 9_000.0, 0.0 to 10_000.0, 0.0 to 10_030.0, 1_000.0 to 11_030.0, step = 10.0))
        assertTrue(match(brief, 0.0, 1.0) !is RoutePlace.Sure)
    }

    @Test
    fun longClosureWhosePointIsFarFromTheRoute() {
        // A 30 km closure: 10 km along the route from y = 20 km, then 20 km away east. Its one display point
        // is at the far end's middle, 10 km from the route: a 2 km first filter would miss it.
        val shape = sequence(line(0.0 to 20_000.0, 0.0 to 30_000.0, 20_000.0 to 30_000.0, step = 50.0))
        val closure = RoadMessage(
            "S9", "S9-r", 1, MessageKind.CLOSED, listOf(NvdbPlace(77L, 0.0, 1.0, Travel.BOTH)), setOf("FV715"),
            null, null, Validity(Instant.parse("2026-12-26T10:00:00Z"), null),
            lat = p(10_000.0, 30_000.0).lat, lon = p(10_000.0, 30_000.0).lon,
        )
        val works = closure.copy(situationId = "S8", recordId = "S8-r", kind = MessageKind.ROAD_WORKS)
        val matcher = RouteMatcher()
        matcher.setRoute(1, route)
        val first = matcher.update(0.0, listOf(closure, works), tileShape = { _, _, _ -> null })
        assertEquals("the closure's shape is asked for", listOf(77L), first.wanted)
        assertEquals("road works that far are not checked", 1, first.counts.near)
        matcher.putShape(77L, shape)
        val second = matcher.update(0.0, listOf(closure, works), tileShape = { _, _, _ -> null })
        val sure = second.places.getValue(closure.key)
        assertEquals(20_000.0, sure.entry, 10.0)
        assertEquals(MatchCounts(near = 1, sure = 1, unsure = 0, waiting = 0), second.counts)
    }

    @Test
    fun shapeFromTheSavedNvdbAnswer() {
        val text = javaClass.getResource("/nvdb/sequence-72360-segmented.json")!!.readText()
        val parts = parseShape(text, 72360L)!!
        assertEquals(2, parts.size)
        assertEquals(0.0, parts[0].from, 0.0)
        assertEquals(0.4550922, parts[0].to, 1e-7)
        assertEquals(63.45109211, parts[0].points.first().lat, 1e-8)
        assertEquals(10.20144974, parts[0].points.first().lon, 1e-8)
        assertTrue(parseShape(text, 1L)!!.isEmpty())
        assertEquals(null, parseShape("<html>", 72360L))
    }

    @Test
    fun placeLineIsCutFromTheParts() {
        val l = placeLine(alongRoute, 0.25, 0.75)!!
        assertEquals(500.0, l.placeLength, 1.0)
        assertEquals(0.0, l.placeStart, 1e-6)
        val point = placeLine(alongRoute, 0.5, 0.5, PlacePadMeters)!!
        assertEquals(0.0, point.placeLength, 1e-6)
        assertEquals(PlacePadMeters, point.placeStart, 0.5)
    }
}
