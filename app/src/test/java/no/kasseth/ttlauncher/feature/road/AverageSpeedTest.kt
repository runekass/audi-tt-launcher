package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AverageSpeedTest {
    // The reading: L = 3,000 m at 80 km/h (22.2 m/s), so 135 s are allowed in all.

    @Test
    fun targetIsTheSpeedThatEndsTheAverageAtTheLimit() {
        // 1,000 m in 40 s (90 km/h): 45 s allowed for it, 90 s for the rest, 95 s left for 2,000 m.
        val reading = averageReading(3_000.0, 1_000.0, 40_000, allowedSoFarSeconds = 45.0, limitKmh = 80, estimated = false)
        assertEquals(90, reading.averageKmh)
        assertEquals(75, reading.targetKmh)
        assertFalse(reading.slowDown)
    }

    @Test
    fun aTargetOverTheLimitIsNeverSuggested() {
        // Slow so far (60 km/h): 96 km/h would still end at the limit, but the limit is what is shown.
        val reading = averageReading(3_000.0, 1_000.0, 60_000, allowedSoFarSeconds = 45.0, limitKmh = 80, estimated = false)
        assertEquals(60, reading.averageKmh)
        assertEquals(80, reading.targetKmh)
    }

    @Test
    fun noTimeLeftSaysSlowDownWithoutANumber() {
        val reading = averageReading(3_000.0, 1_000.0, 140_000, allowedSoFarSeconds = 45.0, limitKmh = 80, estimated = false)
        assertTrue(reading.slowDown)
        assertNull(reading.targetKmh)
    }

    @Test
    fun anUnreasonablyLowTargetSaysSlowDown() {
        // 2,000 m in 40 s (180 km/h): 95 s left for 1,000 m is 37.9 km/h, under half the limit.
        val low = averageReading(3_000.0, 2_000.0, 40_000, allowedSoFarSeconds = 90.0, limitKmh = 80, estimated = false)
        assertTrue(low.slowDown)
        assertNull(low.targetKmh)
        // In 50 s: 85 s left, 42 km/h, still shown.
        assertEquals(42, averageReading(3_000.0, 2_000.0, 50_000, 90.0, 80, false).targetKmh)
    }

    @Test
    fun aLimitThatChangesCountsEachPartAtItsOwnLimit() {
        // The first 1,000 m at 60 km/h allowed 60 s; the rest at 80: 150 s in all, 100 s left after 50 s.
        val reading = averageReading(3_000.0, 1_000.0, 50_000, allowedSoFarSeconds = 60.0, limitKmh = 80, estimated = false)
        assertEquals(72, reading.targetKmh)
    }

    @Test
    fun withoutALimitOnlyTheAverageAndNotInTheFirstSeconds() {
        val reading = averageReading(3_000.0, 1_000.0, 40_000, 0.0, limitKmh = null, estimated = true)
        assertEquals(90, reading.averageKmh)
        assertNull(reading.targetKmh)
        assertFalse(reading.slowDown)
        assertTrue(reading.estimated)
        assertNull(averageReading(3_000.0, 100.0, 4_000, 4.5, 80, false).averageKmh)
    }

    // The tracker, on made-up roads: a road north in two links of 500 m on sequence 100, and a road 25 m east.

    private val lat0 = 59.83
    private val lon0 = 10.84
    private val metersPerLat = 6_371_000.0 * PI / 180
    private val metersPerLon = metersPerLat * cos(lat0 * PI / 180)
    private fun p(x: Double, y: Double) = GeoPoint(lat0 + y / metersPerLat, lon0 + x / metersPerLon)

    private fun link(id: String, sequence: Long, from: Double, to: Double, start: String, end: String, x: Double, y0: Double, y1: Double) =
        RoadLink(
            id = id, sequence = sequence, from = from, to = to, startNode = start, endNode = end,
            kind = LinkKind.ROAD, category = RoadCategory.R, road = "Rv 4", street = null,
            points = listOf(p(x, y0), p(x, y1)),
        )

    private val a = link("A", 100, 0.0, 0.5, "n0", "n1", 0.0, 0.0, 500.0)
    private val b = link("B", 100, 0.5, 1.0, "n1", "n2", 0.0, 500.0, 1000.0)
    private val q = link("Q", 400, 0.0, 1.0, "q0", "q1", 25.0, 0.0, 1000.0)
    private val graph = RoadGraph(listOf(a, b, q))

    /** From 200 m to 800 m, controlled northwards. */
    private fun check(travel: Travel = Travel.WITH) = RoadObject(9, RoadObjectKind.AVERAGE_SPEED, 100, 0.2, 0.8, travel, lengthMeters = 600.0)

    private fun on(y: Double, certainty: Certainty = Certainty.SURE, road: String = "main") = when {
        road == "other" -> RoadPosition(q, y, true, 25f, certainty, 5.0, 0L)
        y < 500 -> RoadPosition(a, y, true, 25f, certainty, 5.0, 0L)
        else -> RoadPosition(b, y - 500, true, 25f, certainty, 5.0, 0L)
    }

    private fun AverageSpeedTracker.at(second: Int, position: RoadPosition, objects: List<RoadObject>, limit: Int? = 80): AverageUpdate {
        val index = RoadObjectIndex(objects)
        val ahead = objectsAhead(roadAhead(position, graph, 500.0), index)
        return update(position, ahead, index, limit, now = second * 1_000L)
    }

    @Test
    fun aDriveThroughIsAlertedStartedFollowedAndEnded() {
        val tracker = AverageSpeedTracker()
        val objects = listOf(check())
        // Coming up: like a camera, 200 m to the start.
        val coming = tracker.at(0, on(0.0), objects).posts.single()
        assertEquals(AlertType.AVERAGE_SPEED, coming.type)
        assertEquals(averageKey(9), coming.key)
        assertEquals(200, coming.metersAway)
        assertNull(coming.average)
        var last: AverageUpdate? = null
        for (second in 1..32) {
            last = tracker.at(second, on(second * 25.0), objects)
        }
        // At 800 m: 600 m in 24 s since the start at 200 m, 90 km/h; the limit is 80.
        val running = last!!.posts.single()
        assertEquals(averageKey(9), running.key)
        assertEquals(0, running.metersAway)
        assertEquals(90, running.average!!.averageKmh)
        assertEquals(9L, tracker.runningId)
        // Out at the end: over, and not again.
        val end = tracker.at(33, on(825.0), objects)
        assertEquals(listOf(averageKey(9)), end.passed)
        assertNull(tracker.runningId)
        assertTrue(tracker.at(34, on(850.0), objects).posts.isEmpty())
    }

    @Test
    fun halfWayTheTargetBringsTheAverageDownToTheLimit() {
        val tracker = AverageSpeedTracker()
        val objects = listOf(check())
        var update: AverageUpdate? = null
        for (second in 0..20) update = tracker.at(second, on(second * 25.0), objects)
        // 300 m in 12 s at 90 km/h; 13.5 s allowed for it and 13.5 s for the 300 m left: 15 s left, 72 km/h.
        val reading = update!!.posts.single().average!!
        assertEquals(300, update.posts.single().metersAway)
        // Rounded down, and the made-up links are a hair off 500 m: 71.99.. gives 71.
        assertTrue("${reading.targetKmh}", reading.targetKmh in 71..72)
        assertFalse(reading.estimated)
    }

    private fun AverageSpeedTracker.lost(second: Int) = update(null, emptyList(), RoadObjectIndex(listOf(check())), 80, second * 1_000L)

    @Test
    fun losingTheRoadAtTheStartStillStartsItWhereTheCarIsInside() {
        // As at a tunnel mouth: the start last seen 100 m ahead, then no road for 7 s, found again 100 m in.
        val tracker = AverageSpeedTracker()
        val objects = listOf(check())
        for (second in 0..4) tracker.at(second, on(second * 25.0), objects)
        for (second in 5..11) tracker.lost(second)
        val found = tracker.at(12, on(300.0), objects).posts.single()
        assertEquals(9L, tracker.runningId)
        assertEquals(500, found.metersAway)
        // Crossed 4 s before, by where the car is: 125 m in 5 s at 13 s.
        assertEquals(90, tracker.at(13, on(325.0), objects).posts.single().average!!.averageKmh)
    }

    @Test
    fun foundFarFurtherInThanTheCarCouldHaveDrivenItIsNotStarted() {
        // The start seen 100 m ahead, then 2 s later 500 m in: not the same drive along the road.
        val tracker = AverageSpeedTracker()
        val objects = listOf(check())
        for (second in 0..4) tracker.at(second, on(second * 25.0), objects)
        tracker.lost(5)
        assertTrue(tracker.at(6, on(700.0), objects).posts.none { it.average != null })
        assertNull(tracker.runningId)
    }

    @Test
    fun aCheckForTheOtherDirectionIsNeverStarted() {
        val tracker = AverageSpeedTracker()
        val objects = listOf(check(Travel.AGAINST))
        for (second in 0..20) assertTrue(tracker.at(second, on(second * 25.0), objects).posts.isEmpty())
        assertNull(tracker.runningId)
    }

    @Test
    fun aParallelRoadDoesNotStartIt() {
        val tracker = AverageSpeedTracker()
        val objects = listOf(check())
        for (second in 0..20) assertTrue(tracker.at(second, on(second * 25.0, road = "other"), objects).posts.isEmpty())
        assertNull(tracker.runningId)
    }

    @Test
    fun leavingTheRoadWellBeforeTheEndGivesItUp() {
        val tracker = AverageSpeedTracker()
        val objects = listOf(check())
        for (second in 0..12) tracker.at(second, on(second * 25.0), objects)
        assertEquals(9L, tracker.runningId)
        // Onto the other road, sure, three times in a row.
        assertTrue(tracker.at(13, on(325.0, road = "other"), objects).passed.isEmpty())
        assertTrue(tracker.at(14, on(350.0, road = "other"), objects).passed.isEmpty())
        assertEquals(listOf(averageKey(9)), tracker.at(15, on(375.0, road = "other"), objects).passed)
        assertNull(tracker.runningId)
    }

    @Test
    fun unsurePositionsDoNotGiveItUp() {
        val tracker = AverageSpeedTracker()
        val objects = listOf(check())
        for (second in 0..12) tracker.at(second, on(second * 25.0), objects)
        for (second in 13..18) {
            assertTrue(tracker.at(second, on(second * 25.0, Certainty.UNSURE, road = "other"), objects).passed.isEmpty())
        }
        assertEquals(9L, tracker.runningId)
    }

    @Test
    fun aTunnelGoesOnAndMarksTheAverageEstimated() {
        val tracker = AverageSpeedTracker()
        val objects = listOf(check())
        for (second in 0..12) tracker.at(second, on(second * 25.0), objects)
        val inTunnel = tracker.at(13, on(325.0, Certainty.ESTIMATED), objects).posts.single().average
        assertNotNull(inTunnel)
        assertTrue(inTunnel!!.estimated)
        // And it stays marked once out again, since part of it was estimated.
        assertTrue(tracker.at(14, on(350.0), objects).posts.single().average!!.estimated)
    }
}
