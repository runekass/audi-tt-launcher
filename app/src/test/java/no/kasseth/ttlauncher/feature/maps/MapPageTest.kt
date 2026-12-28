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
        val g = mapPageGeometry(1024f, 518f)
        val p = g.padding
        // The same on both sides, so the car is in the middle of the screen, between the cards.
        assertEquals(p.start, p.end)
        assertTrue(p.start >= g.speed.right)
        assertTrue(g.width - p.end <= g.radio.left)
        // The camera's centre is at the cards' middle height.
        val centre = g.mapTop + (p.top + g.mapHeight - p.bottom) / 2
        assertEquals((g.speed.top + g.speed.bottom) / 2, centre, 0.01f)
        assertTrue(p.top >= 0f && p.bottom >= 0f && p.top + p.bottom < g.mapHeight)
    }

    @Test
    fun `alerts stand between the cards, never over the speed card`() {
        val g = mapPageGeometry(1024f, 518f)
        assertTrue(g.alerts.left >= g.arrival.right)
        assertTrue(g.alerts.left >= g.speed.right)
        assertTrue(g.alerts.right <= g.radio.left)
    }

    @Test
    fun `nothing moves on the 1024 x 600 screen at 160 dpi`() {
        val g = mapPageGeometry(1024f, 518f)
        val l = MapPageLayout
        assertEquals(1f, g.scale)
        assertEquals(l.Arrival, g.arrival)
        assertEquals(l.Speed, g.speed)
        assertEquals(l.Radio, g.radio)
        assertEquals(DpRect(300f, 66f, 724f, 353f), g.alerts)
        assertEquals(MapPadding(300f, 278f, 300f, 8f), g.padding)
        assertEquals(l.NotesAboveBottom, g.notesAboveBottom)
        assertEquals(Touch, g.touch())
    }

    /** Pages from the top of the screen to the dock, in dp: 1024 x 600 at 160, 200, 213 and 240 dpi, 1280 x 720, and with system bars. */
    private val pages = listOf(
        1024f to 518f, 819f to 398f, 769f to 368f, 683f to 318f, 1280f to 638f,
        // With the status bar (24 dp) and the navigation bar (48 dp) showing.
        1024f to 446f, 819f to 326f, 769f to 296f, 683f to 246f, 1280f to 566f,
    )

    @Test
    fun `on every screen nothing overlaps and nothing is cut off`() {
        for ((w, h) in pages) {
            val g = mapPageGeometry(w, h)
            val name = "$w x $h"
            val parts = listOf(g.arrival, g.speed, g.radio, g.alerts, g.buttons)
            for (r in parts) {
                assertTrue("$name: $r inside", r.left >= 0f && r.right <= w && r.top >= g.mapTop && r.bottom <= h)
            }
            for (i in parts.indices) for (j in i + 1 until parts.size) {
                assertFalse("$name: ${parts[i]} and ${parts[j]}", parts[i].overlaps(parts[j]))
            }
            assertTrue("$name: room under the arrival card", g.speed.top - g.arrival.bottom >= MapPageLayout.CardsApart * g.scale - 0.01f)
            assertTrue("$name: padding", g.padding.top + g.padding.bottom < g.mapHeight)
        }
    }

    @Test
    fun `the cards are anchored to the dock, and the radio card and the buttons to the right`() {
        for ((w, h) in pages) {
            val g = mapPageGeometry(w, h)
            val gap = (MapPageLayout.MapBottom - MapPageLayout.Speed.bottom) * g.scale
            assertEquals(h - gap, g.speed.bottom, 0.01f)
            assertEquals(h - gap, g.radio.bottom, 0.01f)
            assertEquals(w - (MapPageLayout.Width - MapPageLayout.Radio.right) * g.scale, g.radio.right, 0.01f)
            assertEquals(g.radio.right, g.buttons.right, 0.01f)
        }
    }

    @Test
    fun `the page is scaled only when it has less room, and the same way across and down`() {
        assertEquals(1f, mapPageGeometry(1280f, 638f).scale)
        val g = mapPageGeometry(683f, 318f)
        assertEquals(683f / 1024f, g.scale, 0.001f)
        assertEquals(MapPageLayout.Speed.width * g.scale, g.speed.width, 0.01f)
        assertEquals(MapPageLayout.Speed.height * g.scale, g.speed.height, 0.01f)
        assertEquals(MapPageLayout.NotesAboveBottom * g.scale, g.notesAboveBottom, 0.01f)
        assertEquals(MapPageLayout.PaddingBottom * g.scale, g.padding.bottom, 0.01f)
    }

    @Test
    fun `touch areas are 64 dp where there is room and never under 48 real dp`() {
        for ((w, h) in pages) {
            val g = mapPageGeometry(w, h)
            assertTrue(g.touch() * g.scale >= MinTouch - 0.01f)
            if (g.scale == 1f) assertEquals(Touch, g.touch())
            for (count in 1..3) {
                val b = mapButtonsPlacement(g.buttons, count)
                assertTrue("$w x $h, $count", b.size >= MinTouch)
                val length = count * b.size + (count - 1) * b.gap
                if (b.inRow) {
                    assertTrue("$w x $h, $count across", length <= g.buttons.width + 0.01f && b.size <= g.buttons.height + 0.01f)
                } else {
                    assertTrue("$w x $h, $count down", length <= g.buttons.height + 0.01f)
                }
            }
        }
    }

    @Test
    fun `the map's buttons stand one above the other where they fit, else in a row`() {
        assertEquals(MapButtonsPlacement(Touch, 12f, inRow = false), mapButtonsPlacement(DpRect(0f, 0f, 258f, 258f), 3))
        assertEquals(MapButtonsPlacement(Touch, 12f, inRow = true), mapButtonsPlacement(DpRect(0f, 0f, 258f, 100f), 3))
        assertEquals(MapButtonsPlacement(56f, 8f, inRow = true), mapButtonsPlacement(DpRect(0f, 0f, 258f, 56f), 3))
        assertEquals(MapButtonsPlacement(50f, 8f, inRow = true), mapButtonsPlacement(DpRect(0f, 0f, 172f, 50f), 3))
        // Never under 48, however little room.
        assertEquals(MapButtonsPlacement(MinTouch, 8f, inRow = true), mapButtonsPlacement(DpRect(0f, 0f, 120f, 40f), 3))
    }

    @Test
    fun `the next turn stands as in the picture on the 1024 screen`() {
        val t = topBarTurnPlaces(width = 1024f, tabRight = 206.5f, signsLeft = 800f, distanceWidth = 60f)
        assertEquals(729f, t.distanceRight)
        assertEquals(752f, t.arrowLeft)
        assertEquals(776f, t.arrowLeft + TurnArrow)
        // The name is centred at 512 and ends short of the distance.
        assertEquals(512f, (t.nameLeft + t.nameRight) / 2, 0.01f)
        assertTrue(t.nameRight <= 729f - 60f - 12f + 0.01f)
        assertTrue(t.nameLeft >= 206.5f)
        assertTrue(t.hasName)
    }

    @Test
    fun `a long road name is cut before the name tab and the distance`() {
        // A wide name tab: the name's box ends short of it and of the distance.
        val t = topBarTurnPlaces(width = 1024f, tabRight = 420f, signsLeft = 800f, distanceWidth = 90f)
        assertTrue(t.nameLeft >= 432f - 0.01f)
        assertTrue(t.nameRight <= 729f - 90f - 12f + 0.01f)
        assertEquals(512f, (t.nameLeft + t.nameRight) / 2, 0.01f)
        // So wide that the middle cannot be kept: the box takes the room there is.
        val off = topBarTurnPlaces(width = 1024f, tabRight = 500f, signsLeft = 800f, distanceWidth = 90f)
        assertEquals(512f, off.nameLeft, 0.01f)
        assertEquals(627f, off.nameRight, 0.01f)
        // No room at all: no name.
        assertFalse(topBarTurnPlaces(width = 1024f, tabRight = 600f, signsLeft = 800f, distanceWidth = 90f).hasName)
    }

    @Test
    fun `the distance and arrow move left of the signs when they are nearer, and scale with the width`() {
        val t = topBarTurnPlaces(width = 1024f, tabRight = 206.5f, signsLeft = 770f, distanceWidth = 60f)
        assertEquals(770f - 12f - TurnArrow, t.arrowLeft, 0.01f)
        assertEquals(t.arrowLeft - 23f, t.distanceRight, 0.01f)
        val small = topBarTurnPlaces(width = 683f, tabRight = 206.5f, signsLeft = 600f, distanceWidth = 60f)
        assertEquals(683f / 2 + 217f * 683f / 1024f, small.distanceRight, 0.01f)
        assertTrue(small.nameLeft >= 206.5f + 12f - 0.01f)
    }
}
