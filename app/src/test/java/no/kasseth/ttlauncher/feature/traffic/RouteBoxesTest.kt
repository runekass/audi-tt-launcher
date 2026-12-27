package no.kasseth.ttlauncher.feature.traffic

import java.time.Instant
import kotlin.math.abs
import kotlin.math.round
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteBoxesTest {
    /** About 300 km due north from near Oslo, a point every kilometre. */
    private val route = RouteLine((0..300).map { GeoPoint(59.9 + it / 111.2, 10.75) })
    private val carBox = trafficBox(59.9, 10.75)

    @Test
    fun boxesCoverTheRouteAhead() {
        val boxes = routeBoxes(route, 0.0, carBox)
        assertTrue(boxes.size in 1..MaxRouteBoxes)
        var along = 0.0
        while (along <= RouteAheadMeters) {
            val p = route.pointAt(along)
            assertTrue("covered at ${along / 1000} km", (listOf(carBox) + boxes).any { it.contains(p.lat, p.lon) })
            along += 1_000.0
        }
    }

    @Test
    fun boxesAreRoundedAndAtMostThree() {
        val boxes = routeBoxes(route, 0.0, carBox = null)
        assertTrue(boxes.size <= MaxRouteBoxes)
        boxes.forEach { box ->
            val centreLat = (box.south + box.north) / 2
            val centreLon = (box.west + box.east) / 2
            assertEquals("centre on the 0.05° grid", 0.0, abs(centreLat / 0.05 - round(centreLat / 0.05)), 1e-6)
            assertEquals("centre on the 0.1° grid", 0.0, abs(centreLon / 0.1 - round(centreLon / 0.1)), 1e-6)
        }
    }

    @Test
    fun nothingWhereTheCarsBoxReaches() {
        // A short route inside the car's box needs no box of its own.
        val short = RouteLine((0..20).map { GeoPoint(59.9 + it / 111.2, 10.75) })
        assertTrue(routeBoxes(short, 0.0, carBox).isEmpty())
    }

    @Test
    fun onlyAheadOfTheCar() {
        val fromStart = routeBoxes(route, 0.0, carBox)
        val lateOn = routeBoxes(route, 250_000.0, carBox)
        assertTrue(lateOn.size <= fromStart.size)
        val p = route.pointAt(250_000.0)
        assertTrue(lateOn.any { it.contains(p.lat, p.lon) })
    }

    private fun message(id: String, lat: Double, lon: Double) = RoadMessage(
        id, "$id-r", 1, MessageKind.CLOSED, listOf(NvdbPlace(1L, 0.1, 0.2, Travel.BOTH)), emptySet(), null, null,
        Validity(Instant.parse("2026-12-26T10:00:00Z"), null), lat = lat, lon = lon,
    )

    @Test
    fun theCarsBoxWins() {
        val inCarBox = message("A", 59.95, 10.75)
        val farAhead = message("B", 61.5, 10.75)
        val alsoInCar = message("C", 61.6, 10.75)
        val routeBox = trafficBox(61.5, 10.75)
        val older = RouteCopy(1_000L, routeBox, listOf(inCarBox, farAhead, alsoInCar))
        val newer = RouteCopy(2_000L, routeBox, listOf(farAhead.copy(version = 2)))
        val only = routeOnlyMessages(listOf(alsoInCar), carBox, carUsable = true, copies = listOf(older, newer), nowMillis = 3_000L)
        // A: inside the car's box, so the car's box decides (it no longer has it). C: the car's box has it.
        assertEquals(listOf("B/B-r"), only.map { it.message.key })
        assertEquals("taken once, from the newest copy", 2, only.single().message.version)
        assertEquals(1_000L, only.single().ageMillis)
        // When the car's box is too old to use, the route boxes give all they have.
        val all = routeOnlyMessages(listOf(alsoInCar), carBox, carUsable = false, copies = listOf(older), nowMillis = 3_000L)
        assertEquals(setOf("A/A-r", "B/B-r", "C/C-r"), all.map { it.message.key }.toSet())
    }

    @Test
    fun routeBoxesHaveTheirOwnAge() {
        assertEquals(Freshness.FRESH, RouteMessagesAge.freshness(20 * 60_000L))
        assertEquals(Freshness.OLD, RouteMessagesAge.freshness(40 * 60_000L))
        assertEquals(Freshness.NOT_CHECKED, RouteMessagesAge.freshness(90 * 60_000L))
        assertTrue(!RouteMessagesAge.mayBeSpoken(16 * 60_000L))
        // The car's box would already call 20 minutes old.
        assertEquals(Freshness.OLD, RoadMessagesAge.freshness(20 * 60_000L))
    }
}
