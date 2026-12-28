package no.kasseth.ttlauncher.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CornerGeometryTest {
    @Test
    fun homeIsCentredWhereRunesTargetHasIt() {
        assertEquals(CornerPoint(38f, 28.5f), CornerGeometry.onScreen(CornerGeometry.IconCentre, CornerSide.START, 1024f))
    }

    @Test
    fun messagesIsTheSameShapeMirroredAtTheRight() {
        assertEquals(CornerPoint(986f, 28.5f), CornerGeometry.onScreen(CornerGeometry.IconCentre, CornerSide.END, 1024f))
        // The outline starts at the top edge 105 dp from the right and ends at the screen's side.
        assertEquals(CornerPoint(919f, 0f), CornerGeometry.onScreen(CornerGeometry.Top, CornerSide.END, 1024f))
        assertEquals(CornerPoint(1024f, 56.5f), CornerGeometry.onScreen(CornerGeometry.Side, CornerSide.END, 1024f))
    }

    @Test
    fun theTouchAreaCoversTheShapeAndIsLargeEnoughWhileDriving() {
        val g = CornerGeometry
        assertTrue(g.TouchHeight >= 64f && g.TouchHeight >= g.Height)
        listOf(g.Top, g.SlantEnd, g.Control, g.CurveEnd, g.Side).forEach {
            assertTrue(it.x in 0f..g.Width && it.y in 0f..g.Height)
        }
    }
}
