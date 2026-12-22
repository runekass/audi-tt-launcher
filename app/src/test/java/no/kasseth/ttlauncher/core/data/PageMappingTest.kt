package no.kasseth.ttlauncher.core.data

import no.kasseth.ttlauncher.core.model.AppShortcutConfig
import no.kasseth.ttlauncher.core.model.DefaultGrid
import no.kasseth.ttlauncher.core.model.DefaultHomeLayout
import no.kasseth.ttlauncher.core.model.DestinationConfig
import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.core.model.WidgetType
import org.junit.Assert.assertEquals
import org.junit.Test

class PageMappingTest {
    private val page = PageEntity("p", "driver", "Home", position = 0, gridColumns = 4, gridRows = 4)

    private fun widget(id: String, col: Int, row: Int, span: Int = 1, type: String = "CLOCK") =
        WidgetEntity(id, "p", type, col, row, span, span)

    private fun loadedIds(vararg widgets: WidgetEntity) =
        PageWithWidgets(page, widgets.toList()).toPage().layout.widgets.map { it.id }

    @Test
    fun `default layout survives saving and loading`() {
        val stored = DefaultHomeLayout.widgets.map { it.toEntity("p") }
        val loaded = PageWithWidgets(page, stored).toPage()
        assertEquals("p", loaded.id)
        assertEquals("Home", loaded.name)
        assertEquals(DefaultHomeLayout.grid, loaded.layout.grid)
        assertEquals(DefaultHomeLayout.widgets.toSet(), loaded.layout.widgets.toSet())
    }

    @Test
    fun `unknown, out of bounds and overlapping widgets are left out`() {
        assertEquals(
            listOf("good", "alsoGood"),
            loadedIds(
                widget("good", 0, 0, span = 2),
                widget("overlapping", 1, 1),
                widget("unknown", 3, 0, type = "FROM_NEWER_VERSION"),
                widget("outside", 4, 0),
                widget("alsoGood", 3, 3),
            ),
        )
    }

    @Test
    fun `invalid grid falls back to the default`() {
        val loaded = PageWithWidgets(page.copy(gridColumns = 0), listOf(widget("w", 0, 0))).toPage()
        assertEquals(DefaultGrid, loaded.layout.grid)
        assertEquals(1, loaded.layout.widgets.size)
    }

    @Test
    fun `chosen app survives saving and loading`() {
        val widget = WidgetInstance(
            "w", WidgetType.APP_SHORTCUT, GridRect(0, 0, 1, 1), AppShortcutConfig("com.maps", "com.maps.Main", "Kart"),
        )
        assertEquals(widget, PageWithWidgets(page, listOf(widget.toEntity("p"))).toPage().layout.widgets.single())
    }

    @Test
    fun destinationSettingsSurviveSaving() {
        val widget = WidgetInstance("d", WidgetType.DESTINATION, GridRect(0, 0, 1, 1), DestinationConfig("Hjem", "Storgata 1, Oslo"))
        assertEquals(widget, PageWithWidgets(page, listOf(widget.toEntity("p"))).toPage().layout.widgets.single())
    }

    /** This exact text is in existing databases. If this fails, the change needs a migration. */
    @Test
    fun `stored settings keep their format`() {
        val json = """{"type":"app","packageName":"com.maps","activityName":"com.maps.Main","label":"Kart"}"""
        val entity = widget("w", 0, 0, type = "APP_SHORTCUT").copy(config = json)
        val loaded = PageWithWidgets(page, listOf(entity)).toPage().layout.widgets.single()
        assertEquals(AppShortcutConfig("com.maps", "com.maps.Main", "Kart"), loaded.config)
        assertEquals(json, loaded.toEntity("p").config)
    }

    @Test
    fun `unreadable settings keep the widget`() {
        listOf("not json", "{}", """{"type":"from_newer_version"}""").forEach { bad ->
            val entity = widget("w", 0, 0, type = "APP_SHORTCUT").copy(config = bad)
            val loaded = PageWithWidgets(page, listOf(entity)).toPage().layout.widgets.single()
            assertEquals("w", loaded.id)
            assertEquals(null, loaded.config)
        }
    }
}
