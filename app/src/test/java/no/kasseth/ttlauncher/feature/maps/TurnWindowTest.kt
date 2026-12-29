package no.kasseth.ttlauncher.feature.maps

import com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TurnWindowTest {
    private val now = 100_000L

    private fun turn(meters: Int?, maneuver: Int? = Maneuver.TURN_RIGHT, enRoute: Boolean = true, at: Long? = now - 500, exit: Int? = null, lanes: List<TurnLane> = emptyList()) =
        NextTurn("Turn right", meters, null, 600, 12_000, road = " Vanvikbakkan ", enRoute = enRoute, maneuver = maneuver, roundaboutExit = exit, lanes = lanes, at = at)

    /** Every value of Google's Maneuver, by its name. */
    private val maneuvers: Map<String, Int> = Maneuver::class.java.fields.associate { it.name to it.getInt(null) }

    @Test
    fun `the window opens 150 m before a turn and not before`() {
        assertNull(turnWindow(true, turn(151), now))
        val open = turnWindow(true, turn(150), now)
        assertNotNull(open)
        assertEquals(0f, open!!.progress, 0.001f)
        assertEquals("Vanvikbakkan", open.road)
        assertEquals(1f, turnWindow(true, turn(0), now)!!.progress, 0.001f)
        assertEquals(0.5f, turnWindow(true, turn(75), now)!!.progress, 0.001f)
    }

    @Test
    fun `it stays when the next turn is near too, and closes when that one is far`() {
        // After the first turn Google gives the next one: 90 m away, so the window stays, with that turn.
        val next = turnWindow(true, turn(90, Maneuver.TURN_LEFT), now)
        assertEquals(TurnShape.Road(-90f, TurnKind.TURN), next!!.shape)
        // After a turn with the next one 800 m on, it closes.
        assertNull(turnWindow(true, turn(800, Maneuver.TURN_LEFT), now))
    }

    @Test
    fun `it closes when guidance stops, while rerouting and when the update is old`() {
        assertNull(turnWindow(false, turn(100), now))
        assertNull(turnWindow(true, null, now))
        assertNull(turnWindow(true, turn(100, enRoute = false), now))
        assertNull(turnWindow(true, turn(null), now))
        assertNull(turnWindow(true, turn(100, at = null), now))
        assertNotNull(turnWindow(true, turn(100, at = now - TurnDataOldMillis), now))
        assertNull(turnWindow(true, turn(100, at = now - TurnDataOldMillis - 1), now))
    }

    @Test
    fun `the bar never runs ahead of the distance`() {
        var last = -1f
        for (m in TurnWindowMeters downTo 0) {
            val p = turnProgress(m)
            assertTrue(p >= last)
            // The part of the bar filled is never more than the part of the 150 m driven.
            assertTrue(p <= (TurnWindowMeters - m).toFloat() / TurnWindowMeters + 0.0001f)
            last = p
        }
        assertEquals(0f, turnProgress(400), 0f)
    }

    @Test
    fun `Google has 66 Maneuver values and every one but UNKNOWN has its own drawing`() {
        assertEquals(66, maneuvers.size)
        for ((name, value) in maneuvers) {
            val shape = turnShape(value)
            if (name == "UNKNOWN") {
                assertEquals(TurnShape.Google, shape)
                continue
            }
            assertTrue(name, shape != TurnShape.Google)
        }
        assertEquals(TurnShape.Google, turnShape(null))
        assertEquals(TurnShape.Google, turnShape(999))
    }

    @Test
    fun `each drawing follows its value's name`() {
        for ((name, value) in maneuvers) {
            val shape = turnShape(value)
            val angle = when (shape) {
                is TurnShape.Road -> shape.angle
                is TurnShape.Roundabout -> shape.exit
                else -> null
            }
            when {
                name.startsWith("FERRY") || name.startsWith("DESTINATION") -> assertTrue(name, shape is TurnShape.Large)
                name.startsWith("ROUNDABOUT") -> {
                    assertTrue(name, shape is TurnShape.Roundabout)
                    assertEquals(name, !name.endsWith("COUNTERCLOCKWISE"), (shape as TurnShape.Roundabout).clockwise)
                }
                name.contains("RAMP") && !name.contains("U_TURN") -> {
                    val kind = (shape as TurnShape.Road).kind
                    assertEquals(name, if (name.startsWith("ON")) TurnKind.ON_RAMP else TurnKind.OFF_RAMP, kind)
                }
                name.startsWith("MERGE") -> assertEquals(name, TurnKind.MERGE, (shape as TurnShape.Road).kind)
                name.startsWith("FORK") -> assertEquals(name, TurnKind.FORK, (shape as TurnShape.Road).kind)
                name.contains("KEEP") -> assertEquals(name, TurnKind.KEEP, (shape as TurnShape.Road).kind)
            }
            if (angle == null) continue
            when {
                name.contains("U_TURN") -> {
                    assertEquals(name, 180f, abs(angle), 0f)
                    // Clockwise is round to the right.
                    assertEquals(name, !name.endsWith("COUNTERCLOCKWISE"), angle > 0)
                }
                name.contains("LEFT") -> assertTrue(name, angle < 0)
                name.contains("RIGHT") -> assertTrue(name, angle > 0)
                name.contains("STRAIGHT") -> assertEquals(name, 0f, angle, 0f)
            }
            if (name.contains("SLIGHT")) assertEquals(name, 45f, abs(angle), 0f)
            if (name.contains("SHARP")) assertEquals(name, 135f, abs(angle), 0f)
        }
        assertEquals(TurnShape.Road(90f, TurnKind.TURN), turnShape(Maneuver.TURN_RIGHT))
        assertEquals(TurnShape.Road(0f, TurnKind.STRAIGHT), turnShape(Maneuver.NAME_CHANGE))
        assertEquals(TurnShape.Large(TurnIcon.FERRY), turnShape(Maneuver.FERRY_BOAT))
        assertEquals(TurnShape.Roundabout(null, clockwise = false), turnShape(Maneuver.ROUNDABOUT_COUNTERCLOCKWISE))
    }

    @Test
    fun `a roundabout is driven forward to its exit`() {
        // Right-hand traffic, counterclockwise: right is a quarter, straight on a half, left three quarters.
        assertEquals(90f, roundaboutSweep(90f, clockwise = false), 0f)
        assertEquals(180f, roundaboutSweep(0f, clockwise = false), 0f)
        assertEquals(270f, roundaboutSweep(-90f, clockwise = false), 0f)
        assertEquals(360f, roundaboutSweep(-180f, clockwise = false), 0f)
        assertEquals(90f, roundaboutSweep(-90f, clockwise = true), 0f)
        assertEquals(360f, roundaboutSweep(180f, clockwise = true), 0f)
        for ((_, value) in maneuvers) {
            val shape = turnShape(value) as? TurnShape.Roundabout ?: continue
            val exit = shape.exit ?: continue
            val sweep = roundaboutSweep(exit, shape.clockwise)
            assertTrue(sweep > 0f && sweep <= 360f)
        }
    }

    @Test
    fun `the exit number is shown only in a roundabout`() {
        assertEquals(2, turnWindow(true, turn(100, Maneuver.ROUNDABOUT_LEFT_COUNTERCLOCKWISE, exit = 2), now)!!.exitNumber)
        assertNull(turnWindow(true, turn(100, Maneuver.TURN_LEFT, exit = 2), now)!!.exitNumber)
        assertNull(turnWindow(true, turn(100, Maneuver.ROUNDABOUT_LEFT_COUNTERCLOCKWISE, exit = 0), now)!!.exitNumber)
    }

    @Test
    fun `lanes are shown only when they tell which to take`() {
        val left = TurnLane(listOf(-90f), recommended = true)
        val straight = TurnLane(listOf(0f), recommended = false)
        assertEquals(listOf(left, straight), lanesShown(listOf(left, straight)))
        assertTrue(lanesShown(listOf(left)).isEmpty())
        assertTrue(lanesShown(listOf(left, left.copy())).isEmpty())
        assertTrue(lanesShown(listOf(straight, straight)).isEmpty())
        assertTrue(lanesShown(listOf(left, TurnLane(emptyList(), false))).isEmpty())
        assertEquals(0f, laneAngle(1)!!, 0f)
        assertNull(laneAngle(0))
    }

    @Test
    fun `with the window open nothing on the page overlaps and the alerts end before the buttons`() {
        for ((w, h) in listOf(1024f to 518f, 1024f to 480f, 1280f to 672f, 960f to 518f)) {
            val page = mapPageGeometry(w, h).withTurnWindow()
            val window = page.turnWindow!!
            assertEquals(page.radio.left, window.left, 0.01f)
            assertEquals(page.radio.right, window.right, 0.01f)
            assertEquals(page.arrival.top, window.top, 0.01f)
            assertEquals(page.radio.bottom, window.bottom, 0.01f)
            val parts = listOf(page.arrival, page.speed, window, page.buttons, page.alerts)
            for (i in parts.indices) for (j in i + 1 until parts.size) assertFalse("$w x $h: $i and $j", parts[i].overlaps(parts[j]))
            assertTrue(page.buttons.width >= Touch)
            assertTrue(page.alerts.right < page.buttons.left)
            assertEquals(w - page.alerts.right, page.padding.end, 0.01f)
            assertTrue("$w x $h alerts ${page.alerts.width}", page.alerts.width >= 300f * page.scale)
        }
        assertNull(mapPageGeometry(1024f, 518f).turnWindow)
    }

    @Test
    fun `standing still before a turn the window stays open, as Google goes on sending`() {
        // Measured on the emulator: the SDK's simulator paused 109 m before a turn for 35 s. Google went on
        // sending, about every 1.3 s instead of every second, all at the same distance (81 m).
        val start = now
        for (t in 0L..35_000L step 1_000L) {
            val lastUpdate = start + (t / 1_300L) * 1_300L
            val open = turnWindow(true, turn(81, at = lastUpdate), start + t)
            assertNotNull("after ${t / 1000} s", open)
            assertEquals(81, open!!.meters)
        }
    }
}
