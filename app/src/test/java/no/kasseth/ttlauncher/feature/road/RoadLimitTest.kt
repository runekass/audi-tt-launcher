package no.kasseth.ttlauncher.feature.road

import kotlin.math.PI
import kotlin.math.cos
import no.kasseth.ttlauncher.feature.speed.GeoPoint
import no.kasseth.ttlauncher.feature.speed.LimitStretch
import no.kasseth.ttlauncher.feature.speed.Travel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoadLimitTest {
    private val lat0 = 62.49
    private val lon0 = 6.14
    private val metersPerLat = 6_371_000.0 * PI / 180
    private val metersPerLon = metersPerLat * cos(lat0 * PI / 180)
    private fun p(x: Double, y: Double) = GeoPoint(lat0 + y / metersPerLat, lon0 + x / metersPerLon)

    /** A road 1 km north, as a tunnel's; the limits lie on NVDB's same line. */
    private val tunnel = RoadLink(
        id = "T", sequence = 249612, from = 0.0, to = 1.0, startNode = "a", endNode = "b",
        kind = LinkKind.ROAD, category = RoadCategory.R, road = "Rv 658", street = null,
        points = listOf(p(0.0, 0.0), p(0.0, 500.0), p(0.0, 1000.0)),
    )
    private val line = tunnel.points
    private val northbound = LimitStretch(1, 80, listOf(line), Travel.WITH)
    private val southbound = LimitStretch(2, 60, listOf(line), Travel.AGAINST)
    private val far = LimitStretch(3, 50, listOf(listOf(p(5_000.0, 0.0), p(5_000.0, 1000.0))))

    private fun at(offset: Double, forward: Boolean?, certainty: Certainty = Certainty.ESTIMATED) =
        RoadPosition(tunnel, offset, forward, 22f, certainty, 50.0, 0L)

    @Test
    fun anEstimatedPositionFindsTheLimitOfItsRoadAndDirection() {
        val limits = listOf(northbound, southbound, far)
        assertEquals(80, limitOnRoad(at(600.0, forward = true), limits))
        assertEquals(60, limitOnRoad(at(600.0, forward = false), limits))
        assertEquals(80, limitOnRoad(at(600.0, forward = true, Certainty.SURE), limits))
    }

    @Test
    fun withoutItsDirectionOrRoadOrWhenUnsureNoLimit() {
        val limits = listOf(northbound, southbound)
        assertNull(limitOnRoad(at(600.0, forward = null), limits))
        assertNull(limitOnRoad(at(600.0, forward = true, Certainty.UNSURE), limits))
        assertNull(limitOnRoad(at(600.0, forward = true), listOf(far)))
        assertNull(limitOnRoad(at(600.0, forward = true), emptyList()))
    }
}
