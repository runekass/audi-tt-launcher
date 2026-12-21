package no.kasseth.ttlauncher.feature.editor

import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.DefaultGrid
import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.PageLayout
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.core.model.WidgetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutEditorTest {
    private fun editor(vararg rects: Pair<String, GridRect>) = LayoutEditor(
        Page("p", "Home", PageLayout(DefaultGrid, rects.map { WidgetInstance(it.first, WidgetType.CLOCK, it.second) })),
    )

    private val two = editor("a" to GridRect(0, 0, 2, 2), "b" to GridRect(2, 0, 2, 2))

    private fun LayoutEditor.rect(id: String) = layout.widgets.single { it.id == id }.rect

    @Test
    fun `move to a free spot, then undo`() {
        val moved = two.place("a", GridRect(0, 2, 2, 2))
        assertEquals(GridRect(0, 2, 2, 2), moved.rect("a"))
        assertTrue(moved.hasChanges)
        assertEquals(two, moved.undo())
        assertFalse(moved.undo().hasChanges)
    }

    @Test
    fun `invalid or unchanged placements add nothing to undo`() {
        assertSame(two, two.place("a", GridRect(1, 0, 2, 2)))
        assertSame(two, two.place("a", GridRect(0, 3, 2, 2)))
        assertSame(two, two.place("a", two.rect("a")))
        assertSame(two, two.place("missing", GridRect(0, 2, 1, 1)))
        assertSame(two, two.remove("missing"))
    }

    @Test
    fun `moving back by hand counts as no changes`() {
        val back = two.place("a", GridRect(0, 2, 2, 2)).place("a", GridRect(0, 0, 2, 2))
        assertFalse(back.hasChanges)
        assertTrue(back.canUndo)
    }

    @Test
    fun `removing clears the selection and undo restores the widget`() {
        val removed = two.select("a").remove("a")
        assertNull(removed.selectedId)
        assertEquals(two.layout, removed.undo().layout)
    }

    @Test
    fun `undoing an add clears its selection`() {
        val added = two.add("c", WidgetType.CLOCK)
        assertEquals("c", added.selectedId)
        assertEquals(GridRect(0, 2, 2, 2), added.rect("c"))
        assertNull(added.undo().selectedId)
    }

    @Test
    fun `added widget shrinks to fit the space left`() {
        val tight = editor("a" to GridRect(0, 0, 4, 3), "b" to GridRect(0, 3, 2, 1))
        assertEquals(GridRect(2, 3, 2, 1), tight.spotFor(WidgetType.CLOCK))
    }

    @Test
    fun `nothing can be added to a full page`() {
        val full = editor("a" to GridRect(0, 0, 4, 4))
        assertNull(full.spotFor(WidgetType.CLOCK))
        assertSame(full, full.add("b", WidgetType.CLOCK))
    }

    @Test
    fun `dragging stays inside the grid`() {
        val rect = GridRect(1, 1, 2, 2)
        assertEquals(GridRect(2, 0, 2, 2), rect.movedBy(9, -9, DefaultGrid))
        assertEquals(GridRect(1, 1, 3, 1), rect.resizedBy(9, -9, DefaultGrid))
    }

    @Test
    fun `choosing an app can be undone, and choosing the same one again changes nothing`() {
        val config = AppShortcutConfig("com.maps", "com.maps.Main", "Maps")
        val chosen = two.configure("a", config)
        assertEquals(config, chosen.layout.widgets.first { it.id == "a" }.config)
        assertTrue(chosen.hasChanges)
        assertSame(chosen, chosen.configure("a", config))
        assertEquals(two.layout, chosen.undo().layout)
    }
}
