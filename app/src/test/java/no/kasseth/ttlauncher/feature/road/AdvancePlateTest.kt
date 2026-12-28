package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Advance give-way signs: a give-way plate with a distance plate (802) on its post, on made-up roads in
 * metres east (x) and north (y). Fv 1 (sequence 100) runs north through n1 at y = 500. Fv 9 leaves n1 to the
 * east: sequence 300 from n1 to j (0-50 m) and on to k (50-200 m), then sequence 301 from k to s (200-400 m),
 * k being a node where the road only goes on. A private driveway (400) leaves j to the south. A car on Fv 9
 * driving west towards Fv 1 drives against both sequences.
 */
class AdvancePlateTest {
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
        road: String? = "FV9",
    ) = RoadLink(
        id = id, sequence = sequence, from = from, to = to, startNode = start, endNode = end,
        kind = LinkKind.ROAD, category = category, road = road, street = null,
        points = listOf(p(a.first, a.second), p(b.first, b.second)), parent = null,
    )

    private val m1 = link("M1", 100, 0.0, 0.5, "n0", "n1", 0.0 to 0.0, 0.0 to 500.0, road = "FV1")
    private val m2 = link("M2", 100, 0.5, 1.0, "n1", "n2", 0.0 to 500.0, 0.0 to 1000.0, road = "FV1")
    private val a1 = link("A1", 300, 0.0, 0.25, "n1", "j", 0.0 to 500.0, 50.0 to 500.0)
    private val a2 = link("A2", 300, 0.25, 1.0, "j", "k", 50.0 to 500.0, 200.0 to 500.0)
    private val a3 = link("A3", 301, 0.0, 1.0, "k", "s", 200.0 to 500.0, 400.0 to 500.0)
    private val driveway = link("P", 400, 0.0, 1.0, "j", "p", 50.0 to 500.0, 50.0 to 400.0, RoadCategory.OTHER, null)
    private val graph = RoadGraph(listOf(m1, m2, a1, a2, a3, driveway))

    /** A give-way plate on Fv 9 [meters] east of n1, facing a car driving west. */
    private fun giveWay(meters: Double, id: Long, advance: Boolean = false): RoadObject {
        val (sequence, position) = if (meters <= 200.0) 300L to meters / 200.0 else 301L to (meters - 200.0) / 200.0
        return RoadObject(id, RoadObjectKind.GIVE_WAY, sequence, position, position, Travel.AGAINST, advance = advance)
    }

    /** Fv 1's own give-way plate for Fv 9, 10 m before n1. */
    private val atTheEnd = giveWay(10.0, id = 1)

    @Test
    fun theRoadsEndHasItsOwnPlateSoTheAdvanceOneIsLeftOut() {
        val advance = giveWay(150.0, id = 2, advance = true)
        assertEquals(listOf(atTheEnd), resolvePriorityObjects(listOf(atTheEnd, advance), graph))
    }

    @Test
    fun theRoadsEndHasNoPlateSoTheAdvanceOneIsShownThere() {
        val advance = giveWay(150.0, id = 2, advance = true)
        val shown = resolvePriorityObjects(listOf(advance), graph).single()
        assertEquals(2L, shown.id)
        // At n1, on A1's start, for a car driving west.
        assertEquals(300L, shown.sequence)
        assertEquals(0.0, shown.from, 1e-9)
        assertEquals(Travel.AGAINST, shown.travel)
        // A car on Fv 9 100 m east of n1, driving west, has it 100 m ahead.
        val car = RoadPosition(a2, 50.0, false, 15f, Certainty.SURE, 5.0, 0L)
        val ahead = objectsAhead(roadAhead(car, graph, 400.0), RoadObjectIndex(listOf(shown)))
        assertEquals(100.0, ahead.single { it.obj.id == 2L }.meters, 1.0)
    }

    @Test
    fun theEndIsFollowedOverAnotherSequenceOfTheSameRoad() {
        // From 250 m, on sequence 301: over k onto 300, past the driveway at j, to n1.
        val advance = giveWay(250.0, id = 2, advance = true)
        assertEquals(listOf(300L to 0.0), resolvePriorityObjects(listOf(advance), graph).map { it.sequence to it.from })
    }

    @Test
    fun anEndFartherThanThreeHundredMetresShowsNothing() {
        val advance = giveWay(350.0, id = 2, advance = true)
        assertTrue(resolvePriorityObjects(listOf(advance), graph).isEmpty())
    }

    @Test
    fun aRoadThatSplitsShowsNothing() {
        // The driveway is Fv 9 too: at j the road goes on two ways.
        val split = RoadGraph(listOf(m1, m2, a1, a2, a3, driveway.copy(category = RoadCategory.F, road = "FV9")))
        val advance = giveWay(150.0, id = 2, advance = true)
        assertTrue(resolvePriorityObjects(listOf(advance), split).isEmpty())
    }

    @Test
    fun aRoadEndingWhereOnlyRoadsWithoutANumberMeetShowsNothing() {
        // Fv 1 a road without a number: the end is not clear.
        val unnamed = RoadGraph(listOf(m1.copy(category = RoadCategory.OTHER, road = null), m2.copy(category = RoadCategory.OTHER, road = null), a1, a2, a3, driveway))
        assertTrue(resolvePriorityObjects(listOf(giveWay(150.0, id = 2, advance = true)), unnamed).isEmpty())
        // Nor on a road without a number of its own.
        val privateRoad = RoadGraph(listOf(m1, m2, a1.copy(category = RoadCategory.OTHER, road = null), a2.copy(category = RoadCategory.OTHER, road = null), a3, driveway))
        assertTrue(resolvePriorityObjects(listOf(giveWay(150.0, id = 2, advance = true)), privateRoad).isEmpty())
    }

    /**
     * The three plates kept before at a minor junction 23-51 m past them, while their road's end 108-243 m
     * on has its own plate (85585765, 87145930 and 942573126 in Indre Fosen): here 20 m before the driveway.
     */
    @Test
    fun anAdvancePlateBeforeAMinorJunctionIsNoLongerShownEarly() {
        val early = giveWay(70.0, id = 2)
        // Without its distance plate it holds for the driveway's junction, 20 m on, as before.
        assertEquals(listOf(1L, 2L), resolvePriorityObjects(listOf(atTheEnd, early), graph).map { it.id })
        // With it, only the end's own plate is shown.
        assertEquals(listOf(atTheEnd), resolvePriorityObjects(listOf(atTheEnd, early.copy(advance = true)), graph))
    }

    @Test
    fun twoAdvancePlatesForTheSameEndShowItOnce() {
        val first = giveWay(150.0, id = 2, advance = true)
        val second = giveWay(250.0, id = 3, advance = true)
        assertEquals(1, resolvePriorityObjects(listOf(first, second), graph).size)
    }
}
