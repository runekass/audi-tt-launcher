package no.kasseth.ttlauncher.feature.home

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import no.kasseth.ttlauncher.core.model.PageLayout
import no.kasseth.ttlauncher.core.model.WidgetInstance

/** Places each widget on the page's logical grid, scaled to whatever space is available. */
@Composable
fun WidgetGridView(
    layout: PageLayout,
    modifier: Modifier = Modifier,
    widget: @Composable (WidgetInstance, Modifier) -> Unit,
) {
    BoxWithConstraints(modifier) {
        val metrics = GridMetrics.of(layout.grid, maxWidth, maxHeight)
        layout.widgets.forEach { instance ->
            key(instance.id) {
                val rect = instance.rect
                widget(
                    instance,
                    Modifier
                        .offset(x = metrics.columnStep * rect.col, y = metrics.rowStep * rect.row)
                        .size(metrics.width(rect.colSpan), metrics.height(rect.rowSpan)),
                )
            }
        }
    }
}
