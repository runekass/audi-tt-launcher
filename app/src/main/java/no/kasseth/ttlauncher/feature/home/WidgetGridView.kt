package no.kasseth.ttlauncher.feature.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.core.model.PageLayout
import no.kasseth.ttlauncher.core.model.WidgetInstance

private val CellGap = 12.dp

/** Places each widget on the page's logical grid, scaled to whatever space is available. */
@Composable
fun WidgetGridView(
    layout: PageLayout,
    modifier: Modifier = Modifier,
    widget: @Composable (WidgetInstance, Modifier) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val cellWidth = (maxWidth - CellGap * (layout.grid.columns - 1)) / layout.grid.columns
        val cellHeight = (maxHeight - CellGap * (layout.grid.rows - 1)) / layout.grid.rows
        layout.widgets.forEach { instance ->
            key(instance.id) {
                val rect = instance.rect
                widget(
                    instance,
                    Modifier
                        .offset(x = (cellWidth + CellGap) * rect.col, y = (cellHeight + CellGap) * rect.row)
                        .size(
                            width = cellWidth * rect.colSpan + CellGap * (rect.colSpan - 1),
                            height = cellHeight * rect.rowSpan + CellGap * (rect.rowSpan - 1),
                        ),
                )
            }
        }
    }
}
