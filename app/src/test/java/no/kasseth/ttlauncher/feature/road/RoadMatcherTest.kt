package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Test drives on made-up roads, laid out in metres east (x) and north (y) of a point near Mastemyr. Each
 * drive replays GPS positions once a second, as the unit gets them.
 */
class RoadMatcherTest {
    private val lat0 = 59.83
    private val lon0 = 10.84
    private val metersPerLat = 6_371_000.0 * PI / 180
    private val metersPerLon = metersPerLat * cos(lat0 * PI / 180)

    private fun p(x: Double, y: Double) = GeoPoint(lat0 + y / metersPerLat, lon0 + x / metersPerLon)

    private fun link(
        id: String,
        start: String,
        end: String,
        vararg xy: Pair<Double, Double>,
        travel: Travel = Travel.BOTH,
        category: RoadCategory = RoadCategory.E,
        kind: LinkKind = LinkKind.ROAD,
    ) = RoadLink(
        id = id, sequence = id.hashCode().toLong(), from = 0.0, to = 1.0, startNode = start, endNode = end,
        kind = kind, category = category, road = "E6", street = null,
        points = xy.map { (x, y) -> p(x, y) }, travel = travel,
    )

    private fun fix(x: Double, y: Double, t: Int, bearing: Float? = 0f, speed: Float? = 25f, accuracy: Float = 5f): RoadFix {
        val point = p(x, y)
        return RoadFix(point.lat, point.lon, accuracy, bearing, speed, t * 1_000L)
    }

    /** A straight road north, in two links of 500 m. */
    private val a = link("A", "n0", "n1", 0.0 to 0.0, 0.0 to 500.0)
    private val b = link("B", "n1", "n2", 0.0 to 500.0, 0.0 to 1000.0)

    @Test
    fun straightRoadStaysSureThroughTheNode() {
        val graph = RoadGraph(listOf(a, b))
        val matcher = RoadMatcher()
        val noise = listOf(3.0, -4.0, 2.0, -1.0, 5.0)
        for (t in 0 until 36) {
            val y = t * 25.0 + 10
            val position = matcher.update(fix(noise[t % noise.size], y, t), graph)!!
            assertEquals(if (y < 500) "A" else "B", position.link.id)
            assertEquals(Certainty.SURE, position.certainty)
            assertEquals(true, position.forward)
        }
    }

    @Test
    fun parallelRoadMustWinSeveralTimesInARow() {
        val other = link("Q", "q0", "q1", 25.0 to 0.0, 25.0 to 1000.0)
        val graph = RoadGraph(listOf(a, b, other))
        val matcher = RoadMatcher()
        matcher.update(fix(0.0, 100.0, 0), graph)
        // Two poor positions nearer the other road do not move the car to it.
        assertEquals("A", matcher.update(fix(15.0, 125.0, 1), graph)!!.link.id)
        assertEquals("A", matcher.update(fix(16.0, 150.0, 2), graph)!!.link.id)
        assertEquals("A", matcher.update(fix(1.0, 175.0, 3), graph)!!.link.id)
        // Really on the other road, with a GPS too poor to rule out the first: it wins on the third position in a row.
        assertEquals("A", matcher.update(fix(25.0, 200.0, 4, accuracy = 30f), graph)!!.link.id)
        assertEquals("A", matcher.update(fix(25.0, 225.0, 5, accuracy = 30f), graph)!!.link.id)
        assertEquals("Q", matcher.update(fix(25.0, 250.0, 6, accuracy = 30f), graph)!!.link.id)
    }

    @Test
    fun rampBesideMotorwayIsUnsureUntilItLeaves() {
        // The ramp leaves the motorway at n1 and bends away to the east.
        val ramp = link("R", "n1", "r1", 0.0 to 500.0, 4.0 to 550.0, 15.0 to 600.0, 60.0 to 700.0)
        val graph = RoadGraph(listOf(a, b, ramp))
        val matcher = RoadMatcher()
        matcher.update(fix(0.0, 450.0, 0), graph)
        val atSplit = matcher.update(fix(1.0, 540.0, 1, bearing = 3f), graph)!!
        assertEquals(Certainty.UNSURE, atSplit.certainty)
        // Taking the ramp: once it is clearly apart, the car is on it and sure.
        matcher.update(fix(10.0, 580.0, 2, bearing = 15f), graph)
        val onRamp = matcher.update(fix(45.0, 668.0, 3, bearing = 25f), graph)!!
        assertEquals("R", onRamp.link.id)
        assertEquals(Certainty.SURE, onRamp.certainty)
    }

    @Test
    fun staysOnMotorwayPastTheRamp() {
        val ramp = link("R", "n1", "r1", 0.0 to 500.0, 4.0 to 550.0, 15.0 to 600.0, 60.0 to 700.0)
        val graph = RoadGraph(listOf(a, b, ramp))
        val matcher = RoadMatcher()
        for (t in 0 until 12) matcher.update(fix(0.0, 400.0 + t * 25, t), graph)
        val past = matcher.position!!
        assertEquals("B", past.link.id)
        assertEquals(Certainty.SURE, past.certainty)
    }

    @Test
    fun roadUnderTheBridgeIsNotTaken() {
        val below = link("U", "u0", "u1", -500.0 to 500.0, 500.0 to 500.0)
        val graph = RoadGraph(listOf(a, b, below))
        val matcher = RoadMatcher()
        for (t in 0 until 40) {
            val position = matcher.update(fix(0.0, 300.0 + t * 10, t, speed = 10f), graph)!!
            assertTrue(position.link.id in setOf("A", "B"))
        }
        // Slow on the bridge, without a heading: the road below is a rival, but the car stays on its road.
        val slow = RoadMatcher()
        slow.update(fix(0.0, 480.0, 0), graph)
        for (t in 1 until 6) {
            val position = slow.update(fix(2.0, 497.0 + t, t, bearing = null, speed = 1f), graph)!!
            assertTrue(position.link.id in setOf("A", "B"))
        }
    }

    @Test
    fun oppositeCarriagewayIsNeverTaken() {
        // A divided road: the northbound carriageway on the east side, as in Norway.
        val north = link("N", "a0", "a1", 8.0 to 0.0, 8.0 to 1000.0, travel = Travel.WITH)
        val south = link("S", "b0", "b1", -8.0 to 0.0, -8.0 to 1000.0, travel = Travel.WITH)
        val southbound = south.copy(points = south.points.reversed())
        val graph = RoadGraph(listOf(north, southbound))
        val matcher = RoadMatcher()
        // GPS a little west of the middle, nearer the southbound carriageway, while driving north.
        val position = matcher.update(fix(-2.0, 300.0, 0), graph)!!
        assertEquals("N", position.link.id)
        assertEquals(Certainty.SURE, position.certainty)
    }

    @Test
    fun privateRoadBesideTheRoadLosesToIt() {
        val driveway = link("P", "p0", "p1", 6.0 to 100.0, 6.0 to 200.0, category = RoadCategory.OTHER)
        val graph = RoadGraph(listOf(a, b, driveway))
        val position = RoadMatcher().update(fix(4.0, 150.0, 0), graph)!!
        assertEquals("A", position.link.id)
    }

    @Test
    fun tunnelIsEstimatedAlongTheRoadAndCaughtUpAfter() {
        val graph = RoadGraph(listOf(a, b))
        val matcher = RoadMatcher()
        for (t in 0..12) matcher.update(fix(0.0, t * 25.0, t), graph)
        // No GPS for 20 s at 25 m/s: the car is moved on through the node to B.
        var estimated: RoadPosition? = null
        for (t in 13..32) estimated = matcher.estimate(t * 1_000L, graph)
        estimated!!
        assertEquals("B", estimated.link.id)
        assertEquals(Certainty.ESTIMATED, estimated.certainty)
        assertEquals(800.0, 500.0 + estimated.offset, 1.0)
        assertTrue(estimated.uncertaintyMeters > 60)
        // The GPS is back 35 m further on than the estimate driven on: half the gap is closed each second.
        val back = matcher.update(fix(0.0, 860.0, 33), graph)!!
        assertEquals(Certainty.SURE, back.certainty)
        assertEquals(342.5, back.offset, 1.0)
        val next = matcher.update(fix(0.0, 885.0, 34), graph)!!
        assertEquals(376.25, next.offset, 1.0)
        // Within 10 m the GPS is taken as it is.
        val settled = matcher.update(fix(0.0, 910.0, 35), graph)!!
        assertEquals(410.0, settled.offset, 1.0)
    }

    @Test
    fun estimateStopsAtAnUnclearJunction() {
        val left = link("L", "n1", "l1", 0.0 to 500.0, -100.0 to 600.0)
        val right = link("R", "n1", "r1", 0.0 to 500.0, 100.0 to 600.0)
        val graph = RoadGraph(listOf(a, left, right))
        val matcher = RoadMatcher()
        for (t in 0..16) matcher.update(fix(0.0, t * 25.0, t), graph)
        val estimated = matcher.estimate(30_000, graph)!!
        assertEquals("A", estimated.link.id)
        assertEquals(500.0, estimated.offset, 0.1)
    }

    @Test
    fun estimateEndsAfterHalfAnHour() {
        val graph = RoadGraph(listOf(a, b))
        val matcher = RoadMatcher()
        matcher.update(fix(0.0, 100.0, 0, speed = 0f), graph)
        assertNotNull(matcher.estimate(MaxEstimateMillis, graph))
        assertNull(matcher.estimate(MaxEstimateMillis + 1_000, graph))
    }

    @Test
    fun noRoadNearGivesNothing() {
        assertNull(RoadMatcher().update(fix(300.0, 100.0, 0), RoadGraph(listOf(a, b))))
    }

    @Test
    fun drivingAgainstThePointsIsBackwards() {
        val position = RoadMatcher().update(fix(0.0, 300.0, 0, bearing = 180f), RoadGraph(listOf(a, b)))!!
        assertEquals(false, position.forward)
        assertEquals(180.0, position.heading!!, 0.5)
    }

    @Test
    fun roadAheadFollowsTheRoadThroughClearJunctions() {
        val side = link("C", "n1", "c1", 0.0 to 500.0, 300.0 to 500.0)
        val graph = RoadGraph(listOf(a, b, side))
        val position = RoadMatcher().update(fix(0.0, 300.0, 0), graph)!!
        val ahead = roadAhead(position, graph, 500.0)
        assertEquals(listOf("A", "B"), ahead.map { it.link.id })
        assertEquals(0.0, ahead[0].startMeters, 0.5)
        assertEquals(200.0, ahead[1].startMeters, 0.5)
        assertEquals(500.0, ahead.sumOf { it.lengthMeters }, 0.5)
        // 100 m into B is 300 m ahead of the car.
        assertEquals(300.0, ahead[1].metersTo(0.2)!!, 1.0)
    }

    @Test
    fun roadAheadStopsWhereTheWayOnIsUnclear() {
        val left = link("L", "n1", "l1", 0.0 to 500.0, -100.0 to 600.0)
        val right = link("R", "n1", "r1", 0.0 to 500.0, 100.0 to 600.0)
        val graph = RoadGraph(listOf(a, left, right))
        val position = RoadMatcher().update(fix(0.0, 300.0, 0), graph)!!
        assertEquals(listOf("A"), roadAhead(position, graph, 1_000.0).map { it.link.id })
    }

    @Test
    fun roadAheadGoesPastAMotorwayExit() {
        val exit = link("R", "n1", "r1", 0.0 to 500.0, 6.0 to 560.0, 40.0 to 700.0, travel = Travel.WITH, kind = LinkKind.RAMP)
        val graph = RoadGraph(listOf(a, b, exit))
        val position = RoadMatcher().update(fix(0.0, 300.0, 0), graph)!!
        assertEquals(listOf("A", "B"), roadAhead(position, graph, 500.0).map { it.link.id })
        // On a ramp that splits in two ramps, no way on is clear.
        val onRamp = link("O", "o0", "n1", 0.0 to 0.0, 0.0 to 500.0, kind = LinkKind.RAMP)
        assertNull(RoadGraph(listOf(onRamp, b, exit)).next(onRamp, true))
    }

    /** A two-lane road, A, that becomes divided at n1: N goes on north, S comes the other way. */
    private val north = link("N", "n1", "x1", 0.0 to 500.0, 8.0 to 560.0, 8.0 to 1500.0, travel = Travel.WITH)
    private val south = link("S", "y1", "n1", -8.0 to 1500.0, -8.0 to 560.0, 0.0 to 500.0, travel = Travel.WITH)

    @Test
    fun roadAheadTakesTheRightCarriagewayWhereTheRoadDivides() {
        val graph = RoadGraph(listOf(a, north, south))
        assertEquals("N", graph.next(a, true)?.first?.id)
        // And back again: from the southbound carriageway onto the two-lane road, against its points.
        assertEquals("A" to false, graph.next(south, true)?.let { it.first.id to it.second })
        // Drawn against the traffic, as NVDB may have it.
        val drawnBack = link("N", "x1", "n1", 8.0 to 1500.0, 8.0 to 560.0, 0.0 to 500.0, travel = Travel.AGAINST)
        assertEquals("N" to false, RoadGraph(listOf(a, drawnBack, south)).next(a, true)?.let { it.first.id to it.second })
    }

    @Test
    fun oneBadPositionDoesNotMoveTheCarToAParallelRoad() {
        val other = link("Q", "q0", "q1", 25.0 to 0.0, 25.0 to 1000.0)
        val graph = RoadGraph(listOf(a, b, other))
        val matcher = RoadMatcher()
        for (t in 0..4) matcher.update(fix(0.0, 100.0 + 25 * t, t), graph)
        // 25 m off, though the GPS claims 5 m: the car goes on along its own road, unsure.
        val bad = matcher.update(fix(25.0, 225.0, 5), graph)!!
        assertEquals("A", bad.link.id)
        assertEquals(225.0, bad.offset, 1.0)
        assertEquals(Certainty.UNSURE, bad.certainty)
        val good = matcher.update(fix(0.0, 250.0, 6), graph)!!
        assertEquals("A", good.link.id)
        assertEquals(Certainty.SURE, good.certainty)
        // Really on the other road: taken on the third position in a row.
        assertEquals("A", matcher.update(fix(25.0, 275.0, 7), graph)!!.link.id)
        assertEquals("A", matcher.update(fix(25.0, 300.0, 8), graph)!!.link.id)
        assertEquals("Q", matcher.update(fix(25.0, 325.0, 9), graph)!!.link.id)
    }

    @Test
    fun aStrayPositionAwayFromEveryRoadDoesNotLoseTheRoad() {
        val graph = RoadGraph(listOf(a, b))
        val matcher = RoadMatcher()
        for (t in 0..4) matcher.update(fix(0.0, 100.0 + 25 * t, t), graph)
        assertEquals("A", matcher.update(fix(80.0, 225.0, 5), graph)!!.link.id)
        assertEquals(true, matcher.position!!.forward)
        // Leaving the road for good, as into a car park, is believed on the third.
        assertEquals("A", matcher.update(fix(90.0, 225.0, 6), graph)!!.link.id)
        assertNull(matcher.update(fix(100.0, 225.0, 7), graph))
    }

    @Test
    fun shortLinksPassedBetweenTwoPositionsAreFollowedAtOnce() {
        val short = link("X", "n1", "n2", 0.0 to 500.0, 0.0 to 510.0)
        val turn = link("Y", "n2", "n3", 0.0 to 510.0, 300.0 to 510.0)
        val graph = RoadGraph(listOf(a, short, turn))
        val matcher = RoadMatcher()
        matcher.update(fix(0.0, 490.0, 0), graph)
        assertEquals("Y", matcher.update(fix(25.0, 510.0, 1, bearing = 90f), graph)!!.link.id)
    }

    @Test
    fun aPoorGpsIsNotSureBesideAnotherRoad() {
        val other = link("Q", "q0", "q1", 14.0 to 0.0, 14.0 to 1000.0)
        val graph = RoadGraph(listOf(a, b, other))
        assertEquals(Certainty.UNSURE, RoadMatcher().update(fix(0.0, 200.0, 0, accuracy = 45f), graph)!!.certainty)
        assertEquals(Certainty.SURE, RoadMatcher().update(fix(0.0, 200.0, 0, accuracy = 5f), graph)!!.certainty)
    }

    @Test
    fun aPoorGpsIsStillSureAmongShortLinksOfTheSameRoad() {
        val ways = listOf(Travel.BOTH, Travel.WITH)
        ways.forEach { way ->
            val road = (0 until 10).map { i ->
                link("L$i", "m$i", "m${i + 1}", 0.0 to i * 10.0, 0.0 to (i + 1) * 10.0, travel = way)
            }
            val position = RoadMatcher().update(fix(0.0, 45.0, 0, accuracy = 25f), RoadGraph(road))!!
            assertEquals("L4", position.link.id)
            assertEquals(Certainty.SURE, position.certainty)
        }
    }

    @Test
    fun tunnelUsesTheLastKnownSpeedWhenTheLastPositionHasNone() {
        val graph = RoadGraph(listOf(a, b))
        val matcher = RoadMatcher()
        for (t in 0..4) matcher.update(fix(0.0, t * 25.0, t), graph)
        matcher.update(fix(0.0, 125.0, 5, speed = null), graph)
        val estimated = matcher.estimate(15_000, graph)!!
        assertEquals(375.0, estimated.offset, 1.0)
        assertTrue(estimated.uncertaintyMeters > 30)
    }

    @Test
    fun aLongTunnelGoesOnWhenTheNextRoadsAreLoaded() {
        val far = link("F", "n2", "n9", 0.0 to 1000.0, 0.0 to 9000.0)
        val matcher = RoadMatcher()
        for (t in 0..4) matcher.update(fix(0.0, t * 25.0, t), RoadGraph(listOf(a, b)))
        for (t in 5..30) matcher.estimate(t * 1_000L, RoadGraph(listOf(a, b)))
        // The estimate asks for the tiles ahead of it, so their roads arrive before the loaded ones end.
        var last: RoadPosition? = null
        for (t in 31..300) last = matcher.estimate(t * 1_000L, RoadGraph(listOf(a, b, far)))
        assertEquals("F", last!!.link.id)
        assertEquals(6_500.0, last.offset, 1.0)
    }
}
