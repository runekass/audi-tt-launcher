package no.kasseth.ttlauncher.feature.maps

import androidx.compose.ui.geometry.Offset
import com.google.android.libraries.mapsplatform.turnbyturn.model.Maneuver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

class TurnDrawingTest {
    /** Every shape Google's manoeuvres give, and every roundabout exit both ways round. */
    private val shapes: List<TurnShape> = (
        Maneuver::class.java.fields.map { turnShape(it.getInt(null)) } +
            listOf(null, -180f, -135f, -90f, -45f, 0f, 45f, 90f, 135f, 180f).flatMap { e ->
                listOf(TurnShape.Roundabout(e, false), TurnShape.Roundabout(e, true))
            }
        ).distinct().filter { it is TurnShape.Road || it is TurnShape.Roundabout }

    /**
     * The picture's size in the window (258 x 408 dp): 208 wide, about 269 high without the lanes row and 229
     * with it; also smaller and larger, and at the head unit's and a denser screen's pixels.
     */
    private val pictures = listOf(
        208f to 269f, 208f to 229f, 180f to 200f, 240f to 320f, 150f to 150f, 208f to 160f,
        208f * 1.5f to 269f * 1.5f, 208f * 1.5f to 229f * 1.5f,
    )

    private fun assertInside(what: String, d: TurnDrawing, w: Float, h: Float) {
        val b = d.arrowBounds()
        assertTrue("$what in $w x $h: $b", b.left >= 0f && b.top >= 0f && b.right <= w && b.bottom <= h)
    }

    @Test
    fun `the whole arrow, head and glow, is inside the picture, with and without the lanes row`() {
        assertTrue(shapes.size > 20)
        for ((w, h) in pictures) for (shape in shapes) {
            assertInside("$shape", turnDrawing(shape, w, h, TurnStyle.PICTURE)!!, w, h)
        }
    }

    @Test
    fun `the small sign at the top right is inside its box`() {
        for (side in listOf(48f, 72f, 96f)) for (shape in shapes) {
            assertInside("$shape", turnDrawing(shape, side, side, TurnStyle.SIGN)!!, side, side)
        }
    }

    @Test
    fun `every lane arrow is inside its box`() {
        val angles = (0..20).mapNotNull { laneAngle(it) }.distinct()
        assertEquals(9, angles.size)
        for (side in listOf(32f, 48f, 64f)) for (angle in angles) {
            val kind = if (abs(angle) == 180f) TurnKind.U_TURN else TurnKind.TURN
            assertInside("lane $angle", turnDrawing(TurnShape.Road(angle, kind), side, side, TurnStyle.LANE)!!, side, side)
        }
    }

    /** The way out, by the review's rule: the exit's angle, straight up for a merge, straight down for a U-turn. */
    private fun expectedWay(shape: TurnShape): Offset? = when (shape) {
        is TurnShape.Roundabout -> shape.exit?.let { e -> Math.toRadians(e.toDouble()).let { Offset(sin(it).toFloat(), -cos(it).toFloat()) } }
        is TurnShape.Road -> when (shape.kind) {
            TurnKind.STRAIGHT, TurnKind.MERGE -> Offset(0f, -1f)
            TurnKind.U_TURN -> Offset(0f, 1f)
            else -> Math.toRadians(shape.angle.toDouble()).let { Offset(sin(it).toFloat(), -cos(it).toFloat()) }
        }
        else -> null
    }

    private fun degreesBetween(a: Offset, b: Offset): Double {
        val c = (a.x * b.x + a.y * b.y) / (a.getDistance() * b.getDistance())
        return Math.toDegrees(acos(c.coerceIn(-1f, 1f).toDouble()))
    }

    /**
     * The head points within 5 degrees of the way out, and sits on a straight last part, along the way out and
     * at least as long as the arrow is wide, so it never takes its direction from the ring's arc.
     */
    private fun assertPointsOut(what: String, shape: TurnShape, d: TurnDrawing) {
        val way = expectedWay(shape) ?: return
        val (tip, left, right) = d.head
        val pointing = tip - (left + right) / 2f
        assertTrue("$what: head ${degreesBetween(pointing, way)} degrees off", degreesBetween(pointing, way) <= 5.0)
        val last = d.arrow.segments.last()
        assertTrue("$what: last part $last", last is TurnSegment.Line)
        // The last part starts where the one before it ends.
        val from = TurnLine(d.arrow.start, d.arrow.segments.dropLast(1)).points().last()
        val straight = (last as TurnSegment.Line).to - from
        assertTrue("$what: straight part ${straight.getDistance()} < ${d.arrowWidth}", straight.getDistance() >= d.arrowWidth)
        assertTrue("$what: straight part ${degreesBetween(straight, way)} degrees off", degreesBetween(straight, way) <= 5.0)
    }

    @Test
    fun `the head points the way out, as picture, sign and lane`() {
        val known = shapes.filter { expectedWay(it) != null }
        assertTrue(known.size > 20)
        for ((w, h) in pictures) for (shape in known) {
            assertPointsOut("picture $shape in $w x $h", shape, turnDrawing(shape, w, h, TurnStyle.PICTURE)!!)
        }
        for (side in listOf(48f, 72f, 96f)) for (shape in known) {
            assertPointsOut("sign $shape at $side", shape, turnDrawing(shape, side, side, TurnStyle.SIGN)!!)
        }
        val lanes = (0..20).mapNotNull { laneAngle(it) }.distinct().map { angle ->
            TurnShape.Road(angle, if (abs(angle) == 180f) TurnKind.U_TURN else TurnKind.TURN)
        }
        for (side in listOf(32f, 48f, 64f)) for (shape in known + lanes) {
            assertPointsOut("lane $shape at $side", shape, turnDrawing(shape, side, side, TurnStyle.LANE)!!)
        }
    }

    @Test
    fun `a turn or an on-ramp shows only the car's road and the road to take`() {
        for (shape in listOf(TurnShape.Road(90f, TurnKind.TURN), TurnShape.Road(-90f, TurnKind.TURN), TurnShape.Road(45f, TurnKind.TURN), TurnShape.Road(90f, TurnKind.ON_RAMP))) {
            val roads = turnDrawing(shape, 208f, 269f, TurnStyle.PICTURE)!!.roads
            assertEquals("$shape", 2, roads.size)
            // The car's road from the bottom up to the junction, then the road to take, towards the turn's side.
            val junction = roads[0].points().last()
            assertEquals(269f, roads[0].start.y, 0.01f)
            assertEquals(269f * 0.5f, junction.y, 0.01f)
            val taken = roads[1].points().last() - junction
            assertTrue("$shape", taken.x * shape.angle > 0f)
            // Nothing straight on, above the junction in the middle.
            assertTrue("$shape", roads.none { r -> r.points().any { abs(it.x - 104f) < 1f && it.y < junction.y - 10f } })
        }
    }

    @Test
    fun `a roundabout shows the ring, the way in and the exit to take only`() {
        for (exit in listOf(-90f, 0f, 45f, 90f)) {
            val d = turnDrawing(TurnShape.Roundabout(exit, false), 208f, 269f, TurnStyle.PICTURE)!!
            assertEquals(roundaboutRing(208f, 269f), d.ring)
            assertEquals("exit $exit", 2, d.roads.size)
            val out = d.roads[1]
            val away = out.points().last() - d.ring!!.centre
            val want = direction(exit)
            assertEquals("exit $exit", 1f, (away.x * want.x + away.y * want.y) / away.getDistance(), 0.001f)
        }
        // Without an exit from Google: the ring and the way in.
        assertEquals(1, turnDrawing(TurnShape.Roundabout(null, false), 208f, 269f, TurnStyle.PICTURE)!!.roads.size)
    }

    @Test
    fun `keep, fork, off-ramp and merge show the other road too`() {
        assertEquals(3, turnDrawing(TurnShape.Road(25f, TurnKind.KEEP), 208f, 269f, TurnStyle.PICTURE)!!.roads.size)
        assertEquals(3, turnDrawing(TurnShape.Road(-30f, TurnKind.FORK), 208f, 269f, TurnStyle.PICTURE)!!.roads.size)
        assertEquals(2, turnDrawing(TurnShape.Road(25f, TurnKind.OFF_RAMP), 208f, 269f, TurnStyle.PICTURE)!!.roads.size)
        assertEquals(3, turnDrawing(TurnShape.Road(25f, TurnKind.MERGE), 208f, 269f, TurnStyle.PICTURE)!!.roads.size)
    }

    @Test
    fun `the sign and the lanes have no roads, and icons no drawing`() {
        assertTrue(turnDrawing(TurnShape.Road(90f, TurnKind.TURN), 48f, 48f, TurnStyle.SIGN)!!.roads.isEmpty())
        assertNull(turnDrawing(TurnShape.Large(TurnIcon.FERRY), 208f, 269f, TurnStyle.PICTURE))
        assertNull(turnDrawing(TurnShape.Google, 208f, 269f, TurnStyle.PICTURE))
    }
}
