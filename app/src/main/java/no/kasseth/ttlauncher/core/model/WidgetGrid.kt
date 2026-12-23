package no.kasseth.ttlauncher.core.model

/** Size of a page's logical grid. */
data class GridSize(val columns: Int, val rows: Int) {
    init {
        require(columns > 0 && rows > 0) { "Grid must have at least one cell" }
    }
}

/** Cells a widget occupies. [col] and [row] are zero-based, from the top left. */
data class GridRect(val col: Int, val row: Int, val colSpan: Int, val rowSpan: Int) {

    fun fitsIn(grid: GridSize): Boolean =
        col >= 0 && row >= 0 && colSpan > 0 && rowSpan > 0 &&
            // Subtracting rather than adding keeps huge values from overflowing.
            colSpan <= grid.columns - col && rowSpan <= grid.rows - row

    /** Both rectangles are expected to fit in the same grid. */
    fun overlaps(other: GridRect): Boolean =
        col < other.col + other.colSpan && other.col < col + colSpan &&
            row < other.row + other.rowSpan && other.row < row + rowSpan
}

/** Names are stored in the database: renaming one needs a migration. */
enum class WidgetType(val defaultColSpan: Int, val defaultRowSpan: Int) {
    CLOCK(2, 2),
    RADIO(2, 2),
    APP_SHORTCUT(1, 1),
    MAP(2, 2),
    DESTINATION(1, 1),
    SPEED_LIMIT(1, 2),
}

data class WidgetInstance(
    val id: String,
    val type: WidgetType,
    val rect: GridRect,
    /** Null until the widget has been set up, or if it has nothing to set up. */
    val config: WidgetConfig? = null,
)

/** A page that cannot exist with overlapping, out-of-bounds or duplicate widgets. */
data class PageLayout(val grid: GridSize, val widgets: List<WidgetInstance>) {
    init {
        require(widgets.distinctBy { it.id }.size == widgets.size) { "Widget ids must be unique" }
        widgets.forEachIndexed { index, widget ->
            require(widget.rect.fitsIn(grid)) { "Widget ${widget.id} is outside the grid" }
            widgets.drop(index + 1).forEach { other ->
                require(!widget.rect.overlaps(other.rect)) { "Widgets ${widget.id} and ${other.id} overlap" }
            }
        }
    }

    /** True if [rect] is free. Pass [ignoringId] when moving or resizing an existing widget. */
    fun canPlace(rect: GridRect, ignoringId: String? = null): Boolean =
        rect.fitsIn(grid) && widgets.none { it.id != ignoringId && it.rect.overlaps(rect) }
}

data class Page(val id: String, val name: String, val layout: PageLayout)

val DefaultGrid = GridSize(columns = 4, rows = 4)

val DefaultHomeLayout = PageLayout(
    grid = DefaultGrid,
    widgets = listOf(
        WidgetInstance("default-clock", WidgetType.CLOCK, GridRect(col = 0, row = 0, colSpan = 2, rowSpan = 4)),
        WidgetInstance("default-radio", WidgetType.RADIO, GridRect(col = 2, row = 0, colSpan = 2, rowSpan = 2)),
        WidgetInstance("default-shortcut", WidgetType.APP_SHORTCUT, GridRect(col = 2, row = 2, colSpan = 2, rowSpan = 2)),
    ),
)
