package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.alerts.AlertLevel
import no.kasseth.ttlauncher.feature.alerts.AlertType
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Road alerts on made-up roads, in metres east (x) and north (y) of a point near Mastemyr. A sequence of
 * 1,000 m has relative position 0.1 every 100 m.
 */
class RoadAlertPlannerTest {
    private val lat0 = 59.83
    private val lon0 = 10.84
    private val metersPerLat = 6_371_000.0 * PI / 180
    private val metersPerLon = metersPerLat * cos(lat0 * PI / 180)

    private fun p(x: Double, y: Double) = GeoPoint(lat0 + y / metersPerLat, lon0 + x / metersPerLon)

    private fun link(
        id: String,
        sequence: Long,
        from: Double,
        to: Double,
        start: String,
        end: String,
        a: Pair<Double, Double>,
        b: Pair<Double, Double>,
        parent: ParentPlacement? = null,
        travel: Travel = Travel.BOTH,
    ) = RoadLink(
        id = id, sequence = sequence, from = from, to = to, startNode = start, endNode = end,
        kind = LinkKind.ROAD, category = RoadCategory.E, road = "E6", street = null,
        points = listOf(p(a.first, a.second), p(b.first, b.second)), parent = parent, travel = travel,
    )

    /** A road north, sequence 100, in two links of 500 m. */
    private val a = link("A", 100, 0.0, 0.5, "n0", "n1", 0.0 to 0.0, 0.0 to 500.0)
    private val b = link("B", 100, 0.5, 1.0, "n1", "n2", 0.0 to 500.0, 0.0 to 1000.0)
    private val graph = RoadGraph(listOf(a, b))

    /** A divided road: centre line 200, the east carriageway north along it, the west one south against it. */
    private val east = link("E", 300, 0.0, 1.0, "e0", "e1", 10.0 to 0.0, 10.0 to 1000.0, ParentPlacement(200, 0.0, 1.0, true), Travel.WITH)
    private val west = link("W", 301, 0.0, 1.0, "w0", "w1", -10.0 to 1000.0, -10.0 to 0.0, ParentPlacement(200, 0.0, 1.0, false), Travel.WITH)
    private val divided = RoadGraph(listOf(east, west))

    private fun at(
        link: RoadLink,
        offset: Double,
        speed: Float? = 25f,
        certainty: Certainty = Certainty.SURE,
        forward: Boolean = true,
    ) = RoadPosition(link, offset, forward, speed, certainty, 5.0, 0L)

    private fun obj(id: Long, kind: RoadObjectKind, position: Double, sequence: Long = 100, travel: Travel = Travel.BOTH, to: Double = position) =
        RoadObject(id, kind, sequence, position, to, travel)

    private fun ahead(position: RoadPosition, objects: List<RoadObject>, roads: RoadGraph = graph, planner: RoadAlertPlanner = RoadAlertPlanner()) =
        objectsAhead(roadAhead(position, roads, planner.lookaheadMeters(position.speedMps?.toDouble())), RoadObjectIndex(objects))

    private fun RoadAlertPlanner.drive(
        position: RoadPosition,
        objects: List<RoadObject>,
        roads: RoadGraph = graph,
        limit: Int? = 80,
        speed: Int? = 90,
        over: Boolean = false,
    ) = update(position, ahead(position, objects, roads, this), limit, speed, over, now = 1_000L)

    @Test
    fun cameraComesFifteenSecondsBeforeWithTheLimitAndSpeed() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.7)
        val planner = RoadAlertPlanner()
        // 25 m/s: 375 m before. From 340 m along, it is 360 m ahead, on the next link.
        assertTrue(planner.drive(at(a, 300.0), listOf(camera)).posts.isEmpty())
        val alert = planner.drive(at(a, 340.0), listOf(camera)).posts.single()
        assertEquals(AlertType.SPEED_CAMERA, alert.type)
        assertEquals(roadObjectKey(1), alert.key)
        assertEquals(360, alert.metersAway)
        assertEquals(14, alert.secondsAway)
        assertEquals(80, alert.limitKmh)
        assertEquals(90, alert.speedKmh)
    }

    @Test
    fun bumpComesSixSecondsBefore() {
        val bump = obj(2, RoadObjectKind.SPEED_BUMP, 0.2)
        val planner = RoadAlertPlanner()
        assertTrue(planner.drive(at(a, 130.0, speed = 10f), listOf(bump)).posts.isEmpty())
        val alert = planner.drive(at(a, 145.0, speed = 10f), listOf(bump)).posts.single()
        assertEquals(55, alert.metersAway)
        assertEquals(null, alert.limitKmh)
    }

    @Test
    fun withoutASpeedTheAlertComesFiftyMetresBefore() {
        val bump = obj(2, RoadObjectKind.SPEED_BUMP, 0.2)
        val planner = RoadAlertPlanner()
        assertTrue(planner.drive(at(a, 140.0, speed = null), listOf(bump)).posts.isEmpty())
        assertEquals(45, planner.drive(at(a, 155.0, speed = null), listOf(bump)).posts.single().metersAway)
    }

    @Test
    fun cameraForTheOtherDirectionIsNotAlerted() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.2, travel = Travel.AGAINST)
        assertTrue(RoadAlertPlanner().drive(at(a, 50.0), listOf(camera)).posts.isEmpty())
        // Driving south, it is.
        val south = RoadAlertPlanner().drive(at(b, 0.0, forward = false), listOf(camera))
        assertEquals(300, south.posts.single().metersAway)
    }

    @Test
    fun passedObjectGoesAtOnce() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.1)
        val planner = RoadAlertPlanner()
        assertEquals(1, planner.drive(at(a, 80.0), listOf(camera)).posts.size)
        val after = planner.drive(at(a, 105.0), listOf(camera))
        assertTrue(after.posts.isEmpty())
        assertEquals(listOf(roadObjectKey(1)), after.passed)
        // And once gone, not again.
        assertTrue(planner.drive(at(a, 130.0), listOf(camera)).passed.isEmpty())
    }

    @Test
    fun unsureOnTheSameLinkKeepsAlertsGivenButStartsNone() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.4)
        val bump = obj(2, RoadObjectKind.SPEED_BUMP, 0.27)
        val planner = RoadAlertPlanner()
        assertEquals(listOf(roadObjectKey(1)), planner.drive(at(a, 100.0), listOf(camera, bump)).posts.map { it.key })
        // Unsure, still on A: the camera counts down; the bump, now 145 m ahead, is not started.
        val unsure = planner.drive(at(a, 125.0, certainty = Certainty.UNSURE), listOf(camera, bump))
        assertEquals(listOf(roadObjectKey(1) to 275), unsure.posts.map { it.key to it.metersAway })
        assertTrue(unsure.passed.isEmpty())
        // Sure again: the bump starts.
        val sure = planner.drive(at(a, 150.0), listOf(camera, bump)).posts.map { it.key }
        assertEquals(listOf(roadObjectKey(1), roadObjectKey(2)), sure)
    }

    @Test
    fun unsureOnAnotherLinkAlertsNothingAndPassesNothing() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.6)
        val planner = RoadAlertPlanner()
        assertEquals(1, planner.drive(at(a, 300.0), listOf(camera)).posts.size)
        val unsure = planner.drive(at(b, 10.0, certainty = Certainty.UNSURE), listOf(camera))
        assertTrue(unsure.posts.isEmpty())
        assertTrue(unsure.passed.isEmpty())
    }

    @Test
    fun passingOneTwinPassesBoth() {
        val first = obj(1, RoadObjectKind.SPEED_CAMERA, 0.3)
        val second = obj(2, RoadObjectKind.SPEED_CAMERA, 0.32)
        val cameras = listOf(first, second)
        val planner = RoadAlertPlanner()
        assertEquals(listOf(roadObjectKey(1)), planner.drive(at(a, 0.0), cameras).posts.map { it.key })
        assertEquals(listOf(roadObjectKey(1)), planner.drive(at(a, 290.0), cameras).posts.map { it.key })
        // Past the first, 15 m before the second: both are passed, and the second is not alerted as new.
        val past = planner.drive(at(a, 305.0), cameras)
        assertTrue(past.posts.isEmpty())
        assertEquals(setOf(roadObjectKey(1), roadObjectKey(2)), past.passed.toSet())
        assertTrue(planner.drive(at(a, 312.0), cameras).posts.isEmpty())
    }

    @Test
    fun anObjectOnTwoSequencesIsPassedAtItsFirstPlacementAndAlertedOnce() {
        // C goes on north from A on another sequence; the stretch lies on both, so it has two entries.
        val c = link("C", 500, 0.0, 1.0, "n1", "n3", 0.0 to 500.0, 0.0 to 1000.0)
        val roads = RoadGraph(listOf(a, c))
        val stretch = listOf(
            RoadObject(8, RoadObjectKind.WILDLIFE, 100, 0.3, 0.5),
            RoadObject(8, RoadObjectKind.WILDLIFE, 500, 0.0, 0.4),
        )
        val planner = RoadAlertPlanner()
        assertEquals(140, planner.drive(at(a, 160.0), stretch, roads).posts.single().metersAway)
        assertEquals(10, planner.drive(at(a, 290.0), stretch, roads).posts.single().metersAway)
        // Inside the stretch, the next placement's entry at the join (190 m) is nearest now: passed, not moved on.
        val inside = planner.drive(at(a, 310.0), stretch, roads)
        assertTrue(inside.posts.isEmpty())
        assertEquals(listOf(roadObjectKey(8)), inside.passed)
        // Near the join it is not alerted again.
        assertTrue(planner.drive(at(a, 450.0), stretch, roads).posts.isEmpty())
    }

    @Test
    fun objectThatDropsOutFarAheadOnlyLapses() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.4)
        val planner = RoadAlertPlanner()
        assertEquals(1, planner.drive(at(a, 100.0), listOf(camera)).posts.size)
        // The road ahead is lost, as at an unclear junction: 300 m away is not passed.
        val lost = planner.update(at(a, 110.0), emptyList(), 80, 90, false, 2_000L)
        assertTrue(lost.passed.isEmpty())
    }

    @Test
    fun objectOnAParallelRoadIsNotAlerted() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.2, sequence = 400)
        assertTrue(RoadAlertPlanner().drive(at(a, 100.0), listOf(camera)).posts.isEmpty())
    }

    @Test
    fun dividedRoadFindsCentreLineObjectsForTheWayDriven() {
        val north = obj(1, RoadObjectKind.SPEED_CAMERA, 0.2, sequence = 200, travel = Travel.WITH)
        val south = obj(2, RoadObjectKind.SPEED_CAMERA, 0.8, sequence = 200, travel = Travel.AGAINST)
        val onEast = RoadAlertPlanner().drive(at(east, 0.0), listOf(north, south), divided).posts
        assertEquals(listOf(roadObjectKey(1) to 200), onEast.map { it.key to it.metersAway })
        // The west carriageway starts at the north end: 0.8 on the centre line is 200 m along it.
        val onWest = RoadAlertPlanner().drive(at(west, 0.0), listOf(north, south), divided).posts
        assertEquals(listOf(roadObjectKey(2) to 200), onWest.map { it.key to it.metersAway })
    }

    @Test
    fun wildlifeIsAlertedWhereTheStretchBegins() {
        val stretch = obj(3, RoadObjectKind.WILDLIFE, 0.3, to = 0.6)
        val planner = RoadAlertPlanner()
        assertTrue(planner.drive(at(a, 140.0), listOf(stretch)).posts.isEmpty())
        assertEquals(140, planner.drive(at(a, 160.0), listOf(stretch)).posts.single().metersAway)
        // Driving south it begins at 0.6.
        assertEquals(100, RoadAlertPlanner().drive(at(b, 200.0, forward = false), listOf(stretch)).posts.single().metersAway)
    }

    @Test
    fun twoCamerasAtOneSpotAreOneAlert() {
        val cameras = listOf(obj(1, RoadObjectKind.SPEED_CAMERA, 0.3), obj(2, RoadObjectKind.SPEED_CAMERA, 0.302))
        assertEquals(listOf(roadObjectKey(1)), RoadAlertPlanner().drive(at(a, 0.0), cameras).posts.map { it.key })
    }

    @Test
    fun cameraSoundsOnceMoreWhenOverTheLimit() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.3)
        val planner = RoadAlertPlanner()
        assertEquals(listOf(AlertType.SPEED_CAMERA), planner.drive(at(a, 0.0), listOf(camera)).posts.map { it.type })
        val over = planner.drive(at(a, 25.0), listOf(camera), over = true).posts
        assertEquals(listOf(AlertType.SPEED_CAMERA, AlertType.OVER_LIMIT), over.map { it.type })
        // So that turning Speed camera off in Settings silences it too.
        assertEquals(AlertType.SPEED_CAMERA, over[1].alsoFollows)
        assertEquals(listOf(AlertType.SPEED_CAMERA), planner.drive(at(a, 50.0), listOf(camera), over = true).posts.map { it.type })
    }

    @Test
    fun pedestrianCrossingChimesOnlyOnFastRoadsOrWhenTooFast() {
        val crossing = obj(4, RoadObjectKind.PEDESTRIAN_CROSSING, 0.1)
        fun wants(limit: Int?, speed: Int?, over: Boolean = false) = RoadAlertPlanner()
            .drive(at(a, 50.0, speed = 10f), listOf(crossing), limit = limit, speed = speed, over = over).posts.single().wants
        assertEquals(AlertLevel.ICON, wants(limit = 50, speed = 48))
        // A little over, but within the speed warning's margin: the sign does not say over, so no chime.
        assertEquals(AlertLevel.ICON, wants(limit = 50, speed = 53))
        assertEquals(AlertLevel.CHIME, wants(limit = 50, speed = 58, over = true))
        assertEquals(AlertLevel.CHIME, wants(limit = 60, speed = 55))
        assertEquals(AlertLevel.ICON, wants(limit = null, speed = 70))
    }

    @Test
    fun tunnelEstimateGoesOnAlerting() {
        val camera = obj(1, RoadObjectKind.SPEED_CAMERA, 0.3)
        val alert = RoadAlertPlanner().drive(at(a, 0.0, certainty = Certainty.ESTIMATED), listOf(camera), limit = null, speed = null).posts.single()
        assertEquals(300, alert.metersAway)
        assertEquals(null, alert.limitKmh)
    }

    @Test
    fun giveWayAndStopComeAHundredAndFiftyMetresBeforeWithoutSpeech() {
        val giveWay = obj(5, RoadObjectKind.GIVE_WAY, 0.5, travel = Travel.WITH)
        val stop = obj(6, RoadObjectKind.STOP, 0.5, travel = Travel.WITH)
        val planner = RoadAlertPlanner()
        assertTrue(planner.drive(at(a, 340.0, speed = 20f), listOf(giveWay)).posts.isEmpty())
        val alert = planner.drive(at(a, 360.0, speed = 20f), listOf(giveWay)).posts.single()
        assertEquals(AlertType.GIVE_WAY, alert.type)
        assertEquals(140, alert.metersAway)
        assertEquals(AlertLevel.ICON, alert.wants)
        assertEquals(AlertLevel.CHIME, RoadAlertPlanner().drive(at(a, 360.0, speed = 20f), listOf(stop)).posts.single().wants)
        // At 30 m/s, six seconds: 180 m.
        assertEquals(170, RoadAlertPlanner().drive(at(a, 330.0, speed = 30f), listOf(stop)).posts.single().metersAway)
    }

    @Test
    fun aPriorityRoadAndAPlateFacingOutAreNeverAlerted() {
        val priority = obj(7, RoadObjectKind.PRIORITY_ROAD, 0.0, to = 1.0)
        val out = obj(8, RoadObjectKind.GIVE_WAY, 0.45).copy(side = PlateSide.RIGHT)
        assertTrue(RoadAlertPlanner().drive(at(a, 400.0), listOf(priority, out)).posts.isEmpty())
    }

    @Test
    fun theEndOfAPriorityRoadComesAsItIsPassed() {
        val end = obj(9, RoadObjectKind.PRIORITY_END, 0.5, travel = Travel.WITH)
        val planner = RoadAlertPlanner()
        assertTrue(planner.drive(at(a, 440.0), listOf(end)).posts.isEmpty())
        assertEquals(AlertType.PRIORITY_END, planner.drive(at(a, 455.0), listOf(end)).posts.single().type)
    }
}
