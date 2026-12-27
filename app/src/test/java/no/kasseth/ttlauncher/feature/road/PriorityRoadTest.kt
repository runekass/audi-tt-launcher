package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Priority road and give way on made-up roads, in metres east (x) and north (y) of a point in Indre Fosen.
 * Fv 1 runs north, sequence 100, in two links of 500 m meeting at n1; a municipal road, sequence 200, leaves
 * n1 to the east, 300 m in two links (0-30 m and 30-300 m).
 */
class PriorityRoadTest {
    private val lat0 = 63.6
    private val lon0 = 10.0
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
        category: RoadCategory = RoadCategory.F,
        road: String? = "FV1",
        kind: LinkKind = LinkKind.ROAD,
        parent: ParentPlacement? = null,
    ) = RoadLink(
        id = id, sequence = sequence, from = from, to = to, startNode = start, endNode = end,
        kind = kind, category = category, road = road, street = null,
        points = listOf(p(a.first, a.second), p(b.first, b.second)), parent = parent,
    )

    private val m1 = link("M1", 100, 0.0, 0.5, "n0", "n1", 0.0 to 0.0, 0.0 to 500.0)
    private val m2 = link("M2", 100, 0.5, 1.0, "n1", "n2", 0.0 to 500.0, 0.0 to 1000.0)
    private val s1 = link("S1", 200, 0.0, 0.1, "n1", "m", 0.0 to 500.0, 30.0 to 500.0, RoadCategory.K, "KV1")
    private val s2 = link("S2", 200, 0.1, 1.0, "m", "s1", 30.0 to 500.0, 300.0 to 500.0, RoadCategory.K, "KV1")
    private val roads = listOf(m1, m2, s1, s2)
    private val graph = RoadGraph(roads)

    private fun plate(
        kind: RoadObjectKind,
        position: Double,
        sequence: Long = 100,
        travel: Travel = Travel.WITH,
        side: PlateSide? = null,
        id: Long = 1,
    ) = RoadObject(id, kind, sequence, position, position, if (side != null) Travel.BOTH else travel, side = side)

    private fun priority(sequence: Long, from: Double = 0.0, to: Double = 1.0, id: Long = 9) =
        RoadObject(id, RoadObjectKind.PRIORITY_ROAD, sequence, from, to)

    private fun at(link: RoadLink, offset: Double, forward: Boolean = true, certainty: Certainty = Certainty.SURE) =
        RoadPosition(link, offset, forward, 20f, certainty, 5.0, 0L)

    private fun ahead(position: RoadPosition, objects: List<RoadObject>, roads: RoadGraph = graph) =
        objectsAhead(roadAhead(position, roads, 400.0), RoadObjectIndex(objects))

    @Test
    fun armsAreLinksLeavingTheNode() {
        assertEquals(3, armsAt(graph, "n1"))
        assertEquals(2, armsAt(graph, "m"))
        assertEquals(1, armsAt(graph, "n0"))
    }

    @Test
    fun theTwoCarriagewaysOfADividedRoadAreOneArm() {
        // Both carriageways of centre line 500 leave node d northwards, and a side road leaves it west.
        val east = link("E", 501, 0.0, 1.0, "d", "e1", 10.0 to 0.0, 10.0 to 500.0, parent = ParentPlacement(500, 0.0, 0.5, true))
        val west = link("W", 502, 0.0, 1.0, "w0", "d", -10.0 to 500.0, -10.0 to 0.0, parent = ParentPlacement(500, 0.0, 0.5, false))
        val side = link("X", 503, 0.0, 1.0, "d", "x1", 0.0 to 0.0, -300.0 to 0.0, RoadCategory.K, "KV2")
        assertEquals(2, armsAt(RoadGraph(listOf(east, west, side)), "d"))
    }

    @Test
    fun aPlateAlongTheRoadNeedsAJunctionWithinSixtyMetresPastIt() {
        val near = plate(RoadObjectKind.GIVE_WAY, 0.46, id = 1)
        val far = plate(RoadObjectKind.GIVE_WAY, 0.40, id = 2)
        val wrongWay = plate(RoadObjectKind.STOP, 0.46, travel = Travel.AGAINST, id = 3)
        val both = plate(RoadObjectKind.GIVE_WAY, 0.46, travel = Travel.BOTH, id = 4)
        assertEquals(listOf(1L), resolvePriorityObjects(listOf(near, far, wrongWay, both), graph).map { it.id })
    }

    @Test
    fun theWayToTheJunctionGoesOnOverNodesWhereTheRoadOnlyGoesOn() {
        // On the side road 50 m from n1, facing west towards it: past m (two arms) to n1 (three).
        val onSide = plate(RoadObjectKind.GIVE_WAY, 50.0 / 300, sequence = 200, travel = Travel.AGAINST, id = 1)
        // 70 m from n1: too far.
        val tooFar = plate(RoadObjectKind.GIVE_WAY, 70.0 / 300, sequence = 200, travel = Travel.AGAINST, id = 2)
        assertEquals(listOf(1L), resolvePriorityObjects(listOf(onSide, tooFar), graph).map { it.id })
    }

    @Test
    fun anEndOfPriorityPlateNeedsNoJunctionButAWay() {
        val along = plate(RoadObjectKind.PRIORITY_END, 0.2, id = 1)
        val out = plate(RoadObjectKind.PRIORITY_END, 0.49, side = PlateSide.RIGHT, id = 2)
        val both = plate(RoadObjectKind.PRIORITY_END, 0.2, travel = Travel.BOTH, id = 3)
        assertEquals(listOf(1L), resolvePriorityObjects(listOf(along, out, both), graph).map { it.id })
    }

    @Test
    fun otherObjectsAreKeptAsTheyAre() {
        val camera = RoadObject(5, RoadObjectKind.SPEED_CAMERA, 100, 0.3, 0.3, Travel.WITH)
        val stretch = priority(100)
        assertEquals(listOf(camera, stretch), resolvePriorityObjects(listOf(camera, stretch), graph))
    }

    @Test
    fun aPlateFacingOutGoesToTheOneSideRoadOnItsSideHoldingTowardsTheJunction() {
        // 10 m south of n1, on the east (right of the sequence's way north).
        val resolved = resolvePriorityObjects(listOf(plate(RoadObjectKind.GIVE_WAY, 0.49, side = PlateSide.RIGHT)), graph).single()
        assertEquals(200L, resolved.sequence)
        assertEquals(0.0, resolved.from, 0.0)
        assertEquals(0.0, resolved.to, 0.0)
        // S1 starts at n1: a car driving towards it drives against the sequence.
        assertEquals(Travel.AGAINST, resolved.travel)
        assertNull(resolved.side)
    }

    @Test
    fun aSideRoadPlateIsForACarDrivingTowardsTheJunctionOnThatRoadOnly() {
        val objects = resolvePriorityObjects(listOf(plate(RoadObjectKind.GIVE_WAY, 0.49, side = PlateSide.RIGHT)), graph)
        // On the side road, 100 m out, driving west towards n1: ahead, 100 m.
        val towards = ahead(at(s2, 70.0, forward = false), objects).single { it.obj.kind == RoadObjectKind.GIVE_WAY }
        assertEquals(100.0, towards.meters, 1.0)
        // Driving east away from it, or north on Fv 1 past the junction: not ahead.
        assertTrue(ahead(at(s1, 5.0), objects).none { it.obj.kind == RoadObjectKind.GIVE_WAY })
        assertTrue(ahead(at(m1, 300.0), objects).none { it.obj.kind == RoadObjectKind.GIVE_WAY })
    }

    @Test
    fun aPlateFacingOutWithNoRoadOnItsSideIsLeftOut() {
        assertTrue(resolvePriorityObjects(listOf(plate(RoadObjectKind.GIVE_WAY, 0.49, side = PlateSide.LEFT)), graph).isEmpty())
    }

    @Test
    fun twoRoadsOnTheSideIsLeftOutPrivateRoadsCounting() {
        // A driveway on the east, 15 m from the plate, not joined to the network here.
        val driveway = link("P", 300, 0.0, 1.0, "p0", "p1", 5.0 to 475.0, 60.0 to 475.0, RoadCategory.OTHER, null)
        val withDriveway = RoadGraph(roads + driveway)
        assertEquals(setOf(200L, 300L), sideRoadsNear(m1, 490.0, PlateSide.RIGHT, withDriveway))
        assertTrue(resolvePriorityObjects(listOf(plate(RoadObjectKind.STOP, 0.49, side = PlateSide.RIGHT)), withDriveway).isEmpty())
    }

    @Test
    fun theSameRoadGoingOnIsNotASideRoad() {
        // Fv 1 going on north-east of n1 as another sequence is the plate's own road, though on its side.
        val bending = link("M2b", 101, 0.0, 1.0, "n1", "n3", 0.0 to 500.0, 300.0 to 800.0)
        assertEquals(setOf(200L), sideRoadsNear(m1, 490.0, PlateSide.RIGHT, RoadGraph(listOf(m1, bending, s1, s2))))
        assertEquals(setOf(102L, 200L), sideRoadsNear(m1, 490.0, PlateSide.RIGHT, RoadGraph(listOf(m1, bending.copy(sequence = 102, road = "KV9"), s1, s2))))
    }

    @Test
    fun aSideRoadThatIsItselfAPriorityRoadThereIsLeftOut() {
        val plate = plate(RoadObjectKind.GIVE_WAY, 0.49, side = PlateSide.RIGHT)
        assertTrue(resolvePriorityObjects(listOf(plate, priority(200)), graph).none { it.kind == RoadObjectKind.GIVE_WAY })
        // A priority road further out on it is not there.
        assertEquals(1, resolvePriorityObjects(listOf(plate, priority(200, 0.5, 1.0)), graph).count { it.kind == RoadObjectKind.GIVE_WAY })
    }

    @Test
    fun aSideRoadMeetingTheRoadFarFromThePlateIsLeftOut() {
        // 25 m south of n1, the side road's own points are within 20 m, but a road east of the plate that
        // meets Fv 1 only 40 m away does not.
        val bend = link("B", 400, 0.0, 1.0, "n1", "b1", 0.0 to 500.0, 15.0 to 460.0, RoadCategory.K, "KV3")
        val far = RoadGraph(listOf(m1, m2, bend))
        assertTrue(resolvePriorityObjects(listOf(plate(RoadObjectKind.GIVE_WAY, 0.46, side = PlateSide.RIGHT)), far).isEmpty())
    }

    @Test
    fun onAPriorityRoadOnlySureAndNotInARoundabout() {
        val index = RoadObjectIndex(listOf(priority(100, 0.0, 0.6)))
        assertTrue(onPriorityRoad(at(m1, 100.0), index))
        assertTrue(onPriorityRoad(at(m2, 50.0), index))
        assertFalse(onPriorityRoad(at(m2, 200.0), index))
        assertFalse(onPriorityRoad(at(m1, 100.0, certainty = Certainty.UNSURE), index))
        assertFalse(onPriorityRoad(at(m1.copy(kind = LinkKind.ROUNDABOUT), 100.0), index))
        assertFalse(onPriorityRoad(null, index))
    }

    @Test
    fun onADividedRoadThePriorityRoadIsOnItsCentreLine() {
        val west = link("W", 502, 0.0, 1.0, "w0", "w1", -10.0 to 1000.0, -10.0 to 0.0, parent = ParentPlacement(500, 0.0, 1.0, false))
        val index = RoadObjectIndex(listOf(priority(500, 0.0, 0.5)))
        // 800 m along the west carriageway running south is 0.2 on the centre line.
        assertTrue(onPriorityRoad(at(west, 800.0), index))
        assertFalse(onPriorityRoad(at(west, 200.0), index))
    }

    @Test
    fun theDiamondHidesWhileAGiveWayOrStopIsShownOnTheRoad() {
        val index = RoadObjectIndex(listOf(priority(100)))
        val position = at(m1, 100.0)
        val giveWay = plate(RoadObjectKind.GIVE_WAY, 0.6)
        assertTrue(priorityDiamond(position, emptyList(), index))
        assertFalse(priorityDiamond(position, listOf(ObjectAhead(giveWay, 120.0)), index))
        assertFalse(priorityDiamond(position, listOf(ObjectAhead(giveWay.copy(kind = RoadObjectKind.STOP), 120.0)), index))
        // Further than it is shown from, the diamond stays.
        assertTrue(priorityDiamond(position, listOf(ObjectAhead(giveWay, 400.0)), index))
        assertFalse(priorityDiamond(position.copy(certainty = Certainty.ESTIMATED), emptyList(), index))
    }

    @Test
    fun theDiamondStaysThroughAShortUnsureSpellOnThePriorityRoadOnly() {
        val index = RoadObjectIndex(listOf(priority(100, 0.0, 0.6)))
        val diamond = PriorityDiamond()
        // Never on while unsure.
        assertFalse(diamond.update(at(m1, 100.0, certainty = Certainty.UNSURE), emptyList(), index, 0L))
        assertTrue(diamond.update(at(m1, 100.0), emptyList(), index, 1_000L))
        assertTrue(diamond.update(at(m1, 120.0, certainty = Certainty.UNSURE), emptyList(), index, 3_000L))
        assertTrue(diamond.update(at(m1, 140.0, certainty = Certainty.UNSURE), emptyList(), index, 6_000L))
        // Longer than 5 s since the last sure position: off, and it stays off until sure again.
        assertFalse(diamond.update(at(m1, 160.0, certainty = Certainty.UNSURE), emptyList(), index, 6_500L))
        assertFalse(diamond.update(at(m1, 170.0, certainty = Certainty.UNSURE), emptyList(), index, 7_000L))
        assertTrue(diamond.update(at(m1, 180.0), emptyList(), index, 8_000L))
        // Unsure off the priority road, estimated, or with a give way ahead: off at once.
        assertFalse(diamond.update(at(m2, 200.0, certainty = Certainty.UNSURE), emptyList(), index, 9_000L))
        assertTrue(diamond.update(at(m1, 200.0), emptyList(), index, 10_000L))
        assertFalse(diamond.update(at(m1, 210.0, certainty = Certainty.ESTIMATED), emptyList(), index, 11_000L))
        assertTrue(diamond.update(at(m1, 220.0), emptyList(), index, 12_000L))
        val giveWay = ObjectAhead(plate(RoadObjectKind.GIVE_WAY, 0.6), 100.0)
        assertFalse(diamond.update(at(m1, 230.0, certainty = Certainty.UNSURE), listOf(giveWay), index, 13_000L))
    }
}
