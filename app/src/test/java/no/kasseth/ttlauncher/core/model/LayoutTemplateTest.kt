package no.kasseth.ttlauncher.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutTemplateTest {
    private var ids = 0
    private fun app(name: String) = AppShortcutConfig(name, "$name.Main", name)

    private fun LayoutTemplate.build(installed: Set<String> = emptySet(), chosen: List<AppShortcutConfig> = emptyList()) =
        widgets(newId = { "id${ids++}" }, installed = { name -> app(name).takeIf { name in installed } }, chosen = chosen)

    private fun List<WidgetInstance>.apps() =
        filter { it.type == WidgetType.APP_SHORTCUT }.map { (it.config as? AppShortcutConfig)?.packageName }

    private val maps = "com.google.android.apps.maps"
    private val waze = "com.waze"

    /** [PageLayout] throws if widgets overlap or are outside the grid. */
    @Test
    fun `every template is a valid page that fills the grid`() = LayoutTemplate.entries.forEach { template ->
        val layout = PageLayout(DefaultGrid, template.build())
        val cells = layout.widgets.sumOf { it.rect.colSpan * it.rect.rowSpan }
        assertEquals(template.name, if (template == LayoutTemplate.EMPTY) 0 else 16, cells)
        assertTrue(template.slots.all { it.suggestedApps.isEmpty() || it.type == WidgetType.APP_SHORTCUT })
    }

    @Test
    fun `installed suggestions are filled in without repeating an app`() {
        assertEquals(listOf(maps, waze), LayoutTemplate.NAVIGATION.build(setOf(maps, waze)).apps())
        assertEquals(listOf(waze, null), LayoutTemplate.NAVIGATION.build(setOf(waze)).apps())
        assertEquals(WidgetType.MAP, LayoutTemplate.NAVIGATION.build().first().type)
        assertEquals(listOf(null, null), LayoutTemplate.NAVIGATION.build().apps())
    }

    @Test
    fun `chosen apps fill the shortcuts left over, in order and once`() {
        assertEquals(listOf(maps, "a"), LayoutTemplate.NAVIGATION.build(setOf(maps), listOf(app(maps), app("a"), app("b"))).apps())
        assertEquals(listOf("a", "b", null, null), LayoutTemplate.CLASSIC.build(chosen = listOf(app("a"), app("b"))).apps())
    }
}
