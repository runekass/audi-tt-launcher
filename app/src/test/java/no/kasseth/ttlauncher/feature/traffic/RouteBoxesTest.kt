package no.kasseth.ttlauncher.feature.traffic

import java.time.Instant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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

    /** Route-box fetches on a drive, and the most kilometres of the 200 km ahead ever left uncovered. */
    private data class Drive(val fetches: Int, val worstGapKm: Int)

    /**
     * A 400 km drive at 80 km/h, five hours: 250 km north, then 150 km north-east. As in the app, the route's
     * boxes are worked out every 30 s, the car's box moves to the car every 5 minutes, and a route box is
     * fetched when it is new or its copy is 15 minutes old. [keep] false works the boxes out afresh each time,
     * as before the fix.
     */
    private fun drive(keep: Boolean): Drive {
        val turn = GeoPoint(59.9 + 250 / 111.2, 10.75)
        val east = 0.7071 / (111.2 * cos(turn.lat * PI / 180))
        val line = RouteLine(
            (0..250).map { GeoPoint(59.9 + it / 111.2, 10.75) } +
                (1..150).map { GeoPoint(turn.lat + it * 0.7071 / 111.2, turn.lon + it * east) },
        )
        val metersPerMilli = 80_000.0 / 3_600_000.0
        var carBox: TrafficBox? = null
        var wanted = emptyList<TrafficBox>()
        val fetchedAt = HashMap<TrafficBox, Long>()
        var fetches = 0
        var worstGap = 0
        var t = 0L
        while (t * metersPerMilli <= line.length) {
            val along = t * metersPerMilli
            if (t % (5 * 60_000L) == 0L) carBox = line.pointAt(along).let { trafficBox(it.lat, it.lon) }
            wanted = routeBoxes(line, along, carBox, held = if (keep) wanted else emptyList())
            fetchedAt.keys.retainAll(wanted.toSet())
            for (box in wanted) {
                val at = fetchedAt[box]
                if (at == null || t - at >= RouteMessagesAge.intervalMillis) {
                    fetchedAt[box] = t
                    fetches++
                }
            }
            var gap = 0
            var ahead = along
            while (ahead <= minOf(line.length, along + RouteAheadMeters)) {
                val p = line.pointAt(ahead)
                if ((listOfNotNull(carBox) + wanted).none { it.contains(p.lat, p.lon) }) gap++
                ahead += 1_000.0
            }
            worstGap = maxOf(worstGap, gap)
            t += 30_000L
        }
        return Drive(fetches, worstGap)
    }

    @Test
    fun heldBoxesAreKeptAsTheCarsBoxMoves() {
        val before = drive(keep = false)
        val after = drive(keep = true)
        // Five hours of 15-minute refreshes of at most 3 boxes is 60. Measured: 39 kept, 304 afresh.
        assertTrue("$after fetches with the held boxes kept, $before without", after.fetches <= 60)
        assertTrue("worked out afresh, the boxes shift with the car's box: $before", before.fetches > 2 * after.fetches)
        assertEquals("no part of the 200 km ahead left uncovered", 0, after.worstGapKm)
    }

    @Test
    fun aHeldBoxGoesOnceTheRouteAheadHasLeftIt() {
        // From the start: boxes at about 35-135 km and 120-220 km along. At 150 km the car's box reaches
        // to about 200 km: the first box covers nothing ahead any more, the second still does.
        val first = routeBoxes(route, 0.0, carBox)
        val at = route.pointAt(150_000.0)
        val later = routeBoxes(route, 150_000.0, trafficBox(at.lat, at.lon), held = first)
        assertTrue(first[0] !in later)
        assertEquals(first[1], later.first())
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
