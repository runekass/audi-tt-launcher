package no.kasseth.ttlauncher.feature.traffic

import no.kasseth.ttlauncher.feature.traffic.RouteTestGeometry.line
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteChangeRuleTest {
    private val north = RouteLine(line(0.0 to 0.0, 0.0 to 20_000.0))
    private val viaEast = RouteLine(line(0.0 to 2_000.0, 3_000.0 to 8_000.0, 0.0 to 20_000.0))
    private val viaWest = RouteLine(line(0.0 to 2_000.0, -3_000.0 to 8_000.0, 0.0 to 20_000.0))

    @Test
    fun theFirstRouteIsNotTold() {
        val rule = RouteChangeRule()
        assertFalse(rule.tell(0, 1, north, old = null, oldAlong = 0.0))
        assertTrue("a new route in the same session is", rule.tell(120_000, 1, viaEast, north, 2_000.0))
        assertFalse("nor the first of the next session", rule.tell(240_000, 2, north, viaEast, 0.0))
    }

    @Test
    fun notAfterLeavingTheRoute() {
        val rule = RouteChangeRule()
        rule.tell(0, 1, north, null, 0.0)
        rule.offRoute(100_000)
        assertFalse(rule.tell(100_400, 1, viaEast, north, 2_000.0))
        assertTrue("later on, a change is told again", rule.tell(200_000, 1, viaWest, viaEast, 2_000.0))
    }

    @Test
    fun notAgainWithinAMinute() {
        val rule = RouteChangeRule()
        rule.tell(0, 1, north, null, 0.0)
        assertTrue(rule.tell(100_000, 1, viaEast, north, 2_000.0))
        assertFalse(rule.tell(130_000, 1, viaWest, viaEast, 2_000.0))
        assertTrue(rule.tell(161_000, 1, north, viaWest, 2_000.0))
    }

    @Test
    fun notWhenTheRoadIsTheSame() {
        val rule = RouteChangeRule()
        rule.tell(0, 1, north, null, 0.0)
        // New traffic on the same road: the route ahead from the car is the old one.
        val sameAhead = RouteLine(line(0.0 to 3_000.0, 0.0 to 20_000.0, step = 70.0))
        assertFalse(rule.tell(100_000, 1, sameAhead, north, 3_000.0))
    }

    @Test
    fun notWhenTheRouteIsCleared() {
        val rule = RouteChangeRule()
        rule.tell(0, 1, north, null, 0.0)
        assertFalse(rule.tell(100_000, 1, null, north, 2_000.0))
        assertFalse(rule.tell(100_000, 1, RouteLine(emptyList()), north, 2_000.0))
    }
}
