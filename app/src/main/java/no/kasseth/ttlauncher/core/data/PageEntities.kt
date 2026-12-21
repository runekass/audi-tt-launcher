package no.kasseth.ttlauncher.core.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.serialization.json.Json
import no.kasseth.ttlauncher.core.model.DefaultGrid
import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.GridSize
import no.kasseth.ttlauncher.core.model.Page
import no.kasseth.ttlauncher.core.model.PageLayout
import no.kasseth.ttlauncher.core.model.WidgetConfig
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.core.model.WidgetType

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("profileId")],
)
data class PageEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val name: String,
    val position: Int,
    val gridColumns: Int,
    val gridRows: Int,
)

@Entity(
    tableName = "widgets",
    foreignKeys = [
        ForeignKey(
            entity = PageEntity::class,
            parentColumns = ["id"],
            childColumns = ["pageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("pageId")],
)
data class WidgetEntity(
    @PrimaryKey val id: String,
    val pageId: String,
    val type: String,
    val col: Int,
    val row: Int,
    val colSpan: Int,
    val rowSpan: Int,
    val config: String? = null,
)

data class PageWithWidgets(
    @Embedded val page: PageEntity,
    @Relation(parentColumn = "id", entityColumn = "pageId") val widgets: List<WidgetEntity>,
)

/**
 * Never throws: a home screen that crashes on bad saved data would crash again on every start.
 * Widgets that are unknown or do not fit are left out, but stay in the database until the page is next edited.
 */
fun PageWithWidgets.toPage(): Page {
    val grid = if (page.gridColumns > 0 && page.gridRows > 0) {
        GridSize(page.gridColumns, page.gridRows)
    } else {
        DefaultGrid
    }
    val layout = widgets
        .sortedWith(compareBy({ it.row }, { it.col }, { it.id }))
        .fold(PageLayout(grid, emptyList())) { layout, entity ->
            val type = WidgetType.entries.find { it.name == entity.type }
            val rect = GridRect(entity.col, entity.row, entity.colSpan, entity.rowSpan)
            if (type != null && layout.canPlace(rect)) {
                layout.copy(widgets = layout.widgets + WidgetInstance(entity.id, type, rect, decodeConfig(entity.config)))
            } else {
                layout
            }
        }
    return Page(page.id, page.name, layout)
}

fun WidgetInstance.toEntity(pageId: String) =
    WidgetEntity(
        id, pageId, type.name, rect.col, rect.row, rect.colSpan, rect.rowSpan,
        config = config?.let { ConfigJson.encodeToString(it) },
    )

private val ConfigJson = Json { ignoreUnknownKeys = true }

/** Unreadable settings leave the widget in place, ready to be set up again. */
private fun decodeConfig(json: String?): WidgetConfig? = try {
    json?.let { ConfigJson.decodeFromString<WidgetConfig>(it) }
} catch (_: IllegalArgumentException) {
    null
}
