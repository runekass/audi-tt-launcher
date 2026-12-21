package no.kasseth.ttlauncher.feature.editor

import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.PageLayout
import no.kasseth.ttlauncher.core.model.WidgetConfig
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.core.model.WidgetType

/** Unsaved changes to one page. Changes that would break the layout rules leave it as it was. */
data class LayoutEditor(
    val page: Page,
    /** Every layout since editing began, oldest first. */
    val history: List<PageLayout> = listOf(page.layout),
    val selectedId: String? = null,
) {
    val layout: PageLayout get() = history.last()
    val canUndo: Boolean get() = history.size > 1
    val hasChanges: Boolean get() = layout.widgets.toSet() != page.layout.widgets.toSet()

    fun select(id: String?): LayoutEditor = copy(selectedId = id)

    fun undo(): LayoutEditor {
        if (!canUndo) return this
        val previous = history.dropLast(1)
        return copy(
            history = previous,
            selectedId = selectedId.takeIf { id -> previous.last().widgets.any { it.id == id } },
        )
    }

    /** Moves or resizes a widget. */
    fun place(id: String, rect: GridRect): LayoutEditor {
        val widget = layout.widgets.find { it.id == id } ?: return this
        if (widget.rect == rect || !layout.canPlace(rect, ignoringId = id)) return this
        return push(layout.widgets.map { if (it.id == id) it.copy(rect = rect) else it })
    }

    fun configure(id: String, config: WidgetConfig): LayoutEditor {
        val widget = layout.widgets.find { it.id == id } ?: return this
        if (widget.config == config) return this
        return push(layout.widgets.map { if (it.id == id) it.copy(config = config) else it })
    }

    fun remove(id: String): LayoutEditor {
        if (layout.widgets.none { it.id == id }) return this
        return push(layout.widgets.filterNot { it.id == id }).copy(selectedId = selectedId.takeIf { it != id })
    }

    /** Replaces every widget on the page. */
    fun replaceAll(widgets: List<WidgetInstance>): LayoutEditor {
        if (widgets.any { !it.rect.fitsIn(layout.grid) }) return this
        return push(widgets).copy(selectedId = null)
    }

    /** Adds a widget in the first free spot and selects it. */
    fun add(id: String, type: WidgetType, config: WidgetConfig? = null): LayoutEditor {
        val rect = spotFor(type) ?: return this
        return push(layout.widgets + WidgetInstance(id, type, rect, config)).copy(selectedId = id)
    }

    /** Largest free spot up to the type's default size, nearest the top left. Null if the page is full. */
    fun spotFor(type: WidgetType): GridRect? {
        val spans = (1..type.defaultColSpan).flatMap { cols -> (1..type.defaultRowSpan).map { rows -> cols to rows } }
        return spans
            .sortedByDescending { (cols, rows) -> cols * rows }
            .firstNotNullOfOrNull { (cols, rows) ->
                (0 until layout.grid.rows).firstNotNullOfOrNull { row ->
                    (0 until layout.grid.columns)
                        .map { col -> GridRect(col, row, cols, rows) }
                        .firstOrNull { layout.canPlace(it) }
                }
            }
    }

    private fun push(widgets: List<WidgetInstance>) = copy(history = history + layout.copy(widgets = widgets))
}
