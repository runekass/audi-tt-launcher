package no.kasseth.ttlauncher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGridTest {
    private val grid = GridSize(columns = 4, rows = 4)

    private fun widget(id: String, rect: GridRect) = WidgetInstance(id, WidgetType.CLOCK, rect)

    @Test
    fun `rect filling the whole grid fits`() {
        assertTrue(GridRect(0, 0, 4, 4).fitsIn(grid))
    }

    @Test
    fun `rects crossing any edge do not fit`() {
        assertFalse(GridRect(-1, 0, 1, 1).fitsIn(grid))
        assertFalse(GridRect(0, -1, 1, 1).fitsIn(grid))
        assertFalse(GridRect(3, 0, 2, 1).fitsIn(grid))
        assertFalse(GridRect(0, 3, 1, 2).fitsIn(grid))
        assertFalse(GridRect(4, 0, 1, 1).fitsIn(grid))
    }

    @Test
    fun `empty and overflowing spans do not fit`() {
        assertFalse(GridRect(0, 0, 0, 1).fitsIn(grid))
        assertFalse(GridRect(0, 0, 1, 0).fitsIn(grid))
        assertFalse(GridRect(1, 0, Int.MAX_VALUE, 1).fitsIn(grid))
    }

    @Test
    fun `neighbours sharing an edge or corner do not overlap`() {
        val rect = GridRect(0, 0, 2, 2)
        assertFalse(rect.overlaps(GridRect(2, 0, 2, 2)))
        assertFalse(rect.overlaps(GridRect(0, 2, 2, 2)))
        assertFalse(rect.overlaps(GridRect(2, 2, 2, 2)))
    }

    @Test
    fun `overlap is detected in both directions`() {
        val large = GridRect(0, 0, 3, 3)
        listOf(GridRect(1, 1, 1, 1), GridRect(2, 2, 2, 2), large).forEach {
            assertTrue(large.overlaps(it))
            assertTrue(it.overlaps(large))
        }
    }

    @Test
    fun `layout rejects overlap, out of bounds and duplicate ids`() {
        val a = widget("a", GridRect(0, 0, 2, 2))
        listOf(
            widget("b", GridRect(1, 1, 2, 2)),
            widget("b", GridRect(3, 3, 2, 1)),
            widget("a", GridRect(2, 2, 1, 1)),
        ).forEach { bad ->
            assertThrows(IllegalArgumentException::class.java) { PageLayout(grid, listOf(a, bad)) }
        }
    }

    @Test
    fun `canPlace ignores the widget being moved but not others`() {
        val layout = PageLayout(
            grid,
            listOf(widget("a", GridRect(0, 0, 2, 2)), widget("b", GridRect(3, 0, 1, 1))),
        )
        assertFalse(layout.canPlace(GridRect(1, 0, 2, 2)))
        assertTrue(layout.canPlace(GridRect(1, 0, 2, 2), ignoringId = "a"))
        assertFalse(layout.canPlace(GridRect(2, 0, 2, 2), ignoringId = "a"))
        assertFalse(layout.canPlace(GridRect(3, 3, 2, 2), ignoringId = "a"))
    }

    @Test
    fun `default layout is a valid 4 by 4 page`() {
        assertEquals(grid, DefaultHomeLayout.grid)
        assertTrue(DefaultHomeLayout.widgets.isNotEmpty())
    }
}
