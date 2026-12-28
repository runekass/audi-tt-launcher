package no.kasseth.ttlauncher.feature.maps

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MapPageTest {
    private fun turn(
        meters: Int? = 150,
        road: String? = "Vanvikbakkan",
        enRoute: Boolean = true,
        secondsLeft: Int? = 660,
        metersLeft: Int? = 12_000,
    ) = NextTurn(instruction = null, metersToTurn = meters, arrow = null, secondsLeft = secondsLeft, metersLeft = metersLeft, road = road, enRoute = enRoute)

    @Test
    fun `the camera follows the heading while the car moves`() {
        assertEquals(90f, cameraHeading(previous = 10f, bearing = 90f, speedMps = 10f, bearingAccuracy = 5f))
        assertEquals(90f, cameraHeading(previous = null, bearing = 90f, speedMps = HeadingFromSpeedMps, bearingAccuracy = null))
        assertEquals(10f, cameraHeading(previous = null, bearing = 370f, speedMps = 10f, bearingAccuracy = null))
    }

    @Test
    fun `the camera keeps the last heading when slow or standing still`() {
        assertEquals(45f, cameraHeading(previous = 45f, bearing = 200f, speedMps = HeadingFromSpeedMps - 0.1f, bearingAccuracy = 5f))
        assertEquals(45f, cameraHeading(previous = 45f, bearing = 200f, speedMps = 0f, bearingAccuracy = null))
        assertEquals(45f, cameraHeading(previous = 45f, bearing = 200f, speedMps = null, bearingAccuracy = null))
        assertEquals(45f, cameraHeading(previous = 45f, bearing = null, speedMps = 20f, bearingAccuracy = null))
        assertNull(cameraHeading(previous = null, bearing = null, speedMps = 0f, bearingAccuracy = null))
    }

    @Test
    fun `an unsure heading is not used`() {
        assertEquals(45f, cameraHeading(previous = 45f, bearing = 200f, speedMps = 20f, bearingAccuracy = HeadingAccuracyDegrees + 1))
        assertEquals(200f, cameraHeading(previous = 45f, bearing = 200f, speedMps = 20f, bearingAccuracy = HeadingAccuracyDegrees))
    }

    @Test
    fun `the top bar shows the next road, the distance and only while guiding on the route`() {
        assertEquals(TopBarTurn("Vanvikbakkan", 150), topBarTurn(guiding = true, turn()))
        assertNull(topBarTurn(guiding = false, turn()))
        assertNull(topBarTurn(guiding = true, null))
        assertNull(topBarTurn(guiding = true, turn(enRoute = false)))
        assertNull(topBarTurn(guiding = true, turn(meters = null)))
    }

    @Test
    fun `the road name is left out when Google gives none`() {
        assertEquals(TopBarTurn(null, 150), topBarTurn(guiding = true, turn(road = null)))
        assertEquals(TopBarTurn(null, 150), topBarTurn(guiding = true, turn(road = "  ")))
    }

    @Test
    fun `the arrival card shows only while guiding, with live traffic only while online and shown`() {
        assertEquals(ArrivalCard(660, 12_000, liveTraffic = true), arrivalCard(true, turn(), online = true, trafficShown = true))
        assertFalse(arrivalCard(true, turn(), online = false, trafficShown = true)!!.liveTraffic)
        assertFalse(arrivalCard(true, turn(), online = true, trafficShown = false)!!.liveTraffic)
        assertNull(arrivalCard(false, turn(), online = true, trafficShown = true))
        assertNull(arrivalCard(true, null, online = true, trafficShown = true))
        assertNull(arrivalCard(true, turn(secondsLeft = null), online = true, trafficShown = true))
        assertNull(arrivalCard(true, turn(metersLeft = null), online = true, trafficShown = true)!!.metersLeft)
    }

    @Test
    fun `the map's padding centres the car between the cards and keeps Google's logo clear of them`() {
        val p = StartPagePadding
        // The same on both sides, so the car is in the middle of the screen, between the cards.
        assertEquals(p.start, p.end)
        assertTrue(p.start >= MapPageLayout.Speed.right)
        assertTrue(MapPageLayout.Width - p.end <= MapPageLayout.Radio.left)
        // The camera's centre is at the cards' middle height.
        val mapHeight = MapPageLayout.MapBottom - MapPageLayout.MapTop
        val centre = MapPageLayout.MapTop + (p.top + mapHeight - p.bottom) / 2
        assertEquals((MapPageLayout.Speed.top + MapPageLayout.Speed.bottom) / 2, centre, 0.01f)
        assertTrue(p.top >= 0f && p.bottom >= 0f && p.top + p.bottom < mapHeight)
    }

    @Test
    fun `alerts stand between the cards, never over the speed card`() {
        assertTrue(MapPageLayout.AlertLeft >= MapPageLayout.Arrival.right)
        assertTrue(MapPageLayout.AlertLeft >= MapPageLayout.Speed.right)
        assertTrue(MapPageLayout.AlertRight <= MapPageLayout.Radio.left)
    }
}
