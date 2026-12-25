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
    fun noTimeLeftMeansTheAverageCannotEndOverTheLimitSoTheLimitIsKept() {
        // 1,000 m in 140 s: more than the 135 s allowed for all of it, so even the limit cannot bring it over.
        val reading = averageReading(3_000.0, 1_000.0, 140_000, allowedSoFarSeconds = 45.0, limitKmh = 80, estimated = false)
        assertFalse(reading.slowDown)
        assertEquals(80, reading.targetKmh)
    }

    @Test
    fun afterAThreeMinuteQueueInAnEightyZoneTheLimitIsKept() {
        // 2,400 m in 220 s with three minutes in a queue: about 39 km/h. 108 s were allowed for it and 27 s
        // for the 600 m left, so the time is long gone and the average ends under the limit at any speed up to it.
        val reading = averageReading(3_000.0, 2_400.0, 220_000, allowedSoFarSeconds = 108.0, limitKmh = 80, estimated = false)
        assertEquals(39, reading.averageKmh)
        assertEquals(80, reading.targetKmh)
        assertFalse(reading.slowDown)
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
    private fun check(travel: Travel = Travel.WITH) =
        RoadObject(9, RoadObjectKind.AVERAGE_SPEED, 100, 0.2, 0.8, travel, lengthMeters = 600.0, startMeters = 0.0, pieceMeters = 600.0)

    private fun on(y: Double, certainty: Certainty = Certainty.SURE, road: String = "main") = when {
        road == "other" -> RoadPosition(q, y, true, 25f, certainty, 5.0, 0L)
        y < 500 -> RoadPosition(a, y, true, 25f, certainty, 5.0, 0L)
        else -> RoadPosition(b, y - 500, true, 25f, certainty, 5.0, 0L)
    }

    private fun AverageSpeedTracker.at(
        second: Int,
        position: RoadPosition,
        objects: List<RoadObject>,
        limit: Int? = 80,
        roads: RoadGraph = graph,
    ): AverageUpdate {
        val index = RoadObjectIndex(objects)
        val ahead = objectsAhead(roadAhead(position, roads, 500.0), index)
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

    private fun AverageSpeedTracker.lost(second: Int, objects: List<RoadObject> = listOf(check()), limit: Int? = 80) =
        update(null, emptyList(), RoadObjectIndex(objects), limit, second * 1_000L)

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

    // A check in two pieces, as NVDB places one over two sequences: the last 200 m of sequence 300, a link of
    // 400 m, then 3,000 m of sequence 200, which runs on north in links of 500 m. 3,200 m in all, from y = 200.

    private val p = link("P", 300, 0.0, 1.0, "s0", "m0", 0.0, 0.0, 400.0)
    private val northwards = (0 until 8).map { i ->
        link("L$i", 200, i / 8.0, (i + 1) / 8.0, "m$i", "m${i + 1}", 0.0, 400.0 + 500 * i, 900.0 + 500 * i)
    }
    private val longGraph = RoadGraph(listOf(p) + northwards)

    private val firstPiece = RoadObject(7, RoadObjectKind.AVERAGE_SPEED, 300, 0.5, 1.0, Travel.WITH, 3200.0, startMeters = 0.0, pieceMeters = 200.0)
    private val secondPiece = RoadObject(7, RoadObjectKind.AVERAGE_SPEED, 200, 0.0, 0.75, Travel.WITH, 3200.0, startMeters = 200.0, pieceMeters = 3000.0)

    /** As NVDB may list them: the second piece first. */
    private val pieces = listOf(secondPiece, firstPiece)

    /** On the long road, [y] metres north of its south end. */
    private fun along(y: Double, certainty: Certainty = Certainty.SURE, speed: Float = 25f): RoadPosition {
        if (y < 400) return RoadPosition(p, y, true, speed, certainty, 5.0, 0L)
        val i = ((y - 400) / 500).toInt().coerceAtMost(7)
        return RoadPosition(northwards[i], y - 400 - 500 * i, true, speed, certainty, 5.0, 0L)
    }

    private fun AverageSpeedTracker.drive(second: Int, position: RoadPosition, objects: List<RoadObject> = pieces, limit: Int? = 80) =
        at(second, position, objects, limit, longGraph)

    /** From the south end at 25 m/s (90 km/h) to [y]: the check starts at second 8. */
    private fun AverageSpeedTracker.driveTo(y: Double, objects: List<RoadObject> = pieces) {
        for (second in 0..(y / 25).toInt()) drive(second, along(second * 25.0), objects)
    }

    @Test
    fun aCheckInPiecesIsMeasuredFromItsFirstPieceInTheOrderDriven() {
        val tracker = AverageSpeedTracker()
        // Coming up: the first piece's start, 200 m ahead.
        assertEquals(200, tracker.drive(0, along(0.0)).posts.single().metersAway)
        for (second in 1..4) tracker.drive(second, along(second * 25.0))
        // Lost from 100 m before the start, as at a tunnel mouth; found 400 m in, 200 m into the second piece.
        for (second in 5..23) tracker.lost(second, pieces)
        val found = tracker.drive(24, along(600.0)).posts.single()
        assertEquals(7L, tracker.runningId)
        assertEquals(2800.0, found.metersAway!!.toDouble(), 2.0)
    }

    @Test
    fun afterTheTrueStartACheckIsNeverStartedNotEvenAtItsNextPiece() {
        // Joined 150 m in, on the first piece, and on over the second piece's entry: nothing at all.
        val joined = AverageSpeedTracker()
        for (second in 0..40) {
            assertTrue("second $second", joined.drive(second, along(350.0 + second * 25.0)).posts.isEmpty())
        }
        assertNull(joined.runningId)
        // Started at its start, then started over, as after a restart of the app, just before the second piece.
        val restarted = AverageSpeedTracker()
        restarted.driveTo(300.0)
        assertEquals(7L, restarted.runningId)
        restarted.reset()
        for (second in 13..30) {
            assertTrue("second $second", restarted.drive(second, along(second * 25.0)).posts.isEmpty())
        }
        assertNull(restarted.runningId)
    }

    @Test
    fun aSurePositionCorrectsATunnelEstimateThatRanAhead() {
        val tracker = AverageSpeedTracker()
        tracker.driveTo(1_000.0)
        // In the tunnel the estimate runs at 50 m/s for 12 s: 300 m ahead of the car by the end.
        for (second in 41..52) tracker.drive(second, along(1_000.0 + 50 * (second - 40), Certainty.ESTIMATED, speed = 50f))
        // Out at 1,325 m: 1,125 m driven in 45 s, still 90 km/h, and marked estimated.
        val out = tracker.drive(53, along(1_325.0)).posts.single()
        assertEquals(2075.0, out.metersAway!!.toDouble(), 3.0)
        assertEquals(90, out.average!!.averageKmh)
        assertTrue(out.average!!.estimated)
    }

    @Test
    fun aQueueWithGpsNoiseAddsNoDistance() {
        val tracker = AverageSpeedTracker()
        tracker.driveTo(1_000.0)
        // Three minutes at walking pace, the GPS 8 m to either side of the car every second.
        for (second in 41..220) {
            val noise = if (second % 2 == 0) 8.0 else -8.0
            tracker.drive(second, along(1_000.0 + 0.5 * (second - 40) + noise, speed = 0.5f))
        }
        val after = tracker.drive(221, along(1_090.5, speed = 0.5f)).posts.single()
        assertEquals(7L, tracker.runningId)
        assertEquals(2309.5, after.metersAway!!.toDouble(), 3.0)
        // Far behind the time allowed: the limit, never "Slow down".
        assertEquals(80, after.average!!.targetKmh)
        assertFalse(after.average!!.slowDown)
    }

    @Test
    fun withoutARoadTheAverageIsHiddenUntilTheRoadIsBack() {
        val tracker = AverageSpeedTracker()
        tracker.driveTo(1_000.0)
        for (second in 41..49) {
            val reading = tracker.lost(second, pieces).posts.single().average!!
            assertNull("second $second", reading.averageKmh)
            assertNull("second $second", reading.targetKmh)
        }
        // Back at 1,250 m: 1,050 m in 42 s.
        val back = tracker.drive(50, along(1_250.0)).posts.single().average!!
        assertEquals(90, back.averageKmh)
        assertNotNull(back.targetKmh)
    }

    @Test
    fun anUnknownLimitShowsTheAverageWithoutASpeedToKeep() {
        val tracker = AverageSpeedTracker()
        tracker.driveTo(1_000.0)
        for (second in 41..50) {
            val alert = tracker.drive(second, along(second * 25.0), limit = null).posts.single()
            assertEquals(90, alert.average!!.averageKmh)
            assertNull("second $second", alert.average!!.targetKmh)
            assertFalse(alert.average!!.slowDown)
            assertNull(alert.limitKmh)
        }
        // The same limit on both sides: the part between had it too.
        assertNotNull(tracker.drive(51, along(51 * 25.0)).posts.single().average!!.targetKmh)
        // Another limit after it: what the part between allowed cannot be known, so no speed to the end.
        val other = AverageSpeedTracker()
        other.driveTo(1_000.0)
        for (second in 41..50) other.drive(second, along(second * 25.0), limit = null)
        for (second in 51..60) {
            val alert = other.drive(second, along(second * 25.0), limit = 60).posts.single()
            assertEquals(90, alert.average!!.averageKmh)
            assertNull("second $second", alert.average!!.targetKmh)
        }
    }

    @Test
    fun theChecksOwnCamerasAreFoldedIntoIt() {
        fun camera(id: Long, sequence: Long, at: Double, travel: Travel = Travel.WITH) =
            RoadObject(id, RoadObjectKind.SPEED_CAMERA, sequence, at, at, travel)
        val start = camera(101, 300, 0.5)
        val end = camera(102, 200, 0.75)
        val middle = camera(103, 200, 0.4)
        val linked = camera(104, 200, 0.5)
        val otherWay = camera(105, 200, 0.75, Travel.AGAINST)
        val check = pieces.map { it.copy(cameras = listOf(104L)) }
        val objects = check + listOf(start, end, middle, linked, otherWay)
        val tracker = AverageSpeedTracker()
        // Coming up and under way: its start and end cameras and the one NVDB links to it, not the others.
        assertEquals(setOf(101L, 102L, 104L), tracker.drive(0, along(0.0), objects).folded)
        for (second in 1..60) tracker.drive(second, along(second * 25.0), objects)
        assertEquals(7L, tracker.runningId)
        assertEquals(setOf(101L, 102L, 104L), tracker.drive(61, along(61 * 25.0), objects).folded)
    }
}
