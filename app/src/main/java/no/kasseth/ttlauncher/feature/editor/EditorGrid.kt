package no.kasseth.ttlauncher.feature.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import java.time.ZonedDateTime
import kotlin.math.roundToInt
import no.kasseth.ttlauncher.R
import no.kasseth.ttlauncher.core.model.GridRect
import no.kasseth.ttlauncher.core.model.GridSize
import no.kasseth.ttlauncher.core.model.PageLayout
import no.kasseth.ttlauncher.core.model.WidgetInstance
import no.kasseth.ttlauncher.feature.apps.InstalledApp
import no.kasseth.ttlauncher.feature.home.GridMetrics
import no.kasseth.ttlauncher.feature.widgets.LauncherWidget
import no.kasseth.ttlauncher.feature.widgets.widgetName
import no.kasseth.ttlauncher.ui.theme.LocalSkin


/** Moves by whole cells, staying inside [grid]. */
fun GridRect.movedBy(cols: Int, rows: Int, grid: GridSize) = copy(
    col = (col + cols).coerceIn(0, grid.columns - colSpan),
    row = (row + rows).coerceIn(0, grid.rows - rowSpan),
)

/** Grows or shrinks from the bottom right corner, staying inside [grid]. */
fun GridRect.resizedBy(cols: Int, rows: Int, grid: GridSize) = copy(
    colSpan = (colSpan + cols).coerceIn(1, grid.columns - col),
    rowSpan = (rowSpan + rows).coerceIn(1, grid.rows - row),
)

/** The page with visible cells. Widgets can be selected, dragged, and resized by the corner. */
@Composable
fun EditorGrid(
    layout: PageLayout,
    selectedId: String?,
    apps: List<InstalledApp>?,
    now: ZonedDateTime,
    onSelect: (String) -> Unit,
    onPlace: (String, GridRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val metrics = GridMetrics.of(layout.grid, maxWidth, maxHeight)
        repeat(layout.grid.rows) { row ->
            repeat(layout.grid.columns) { col ->
                Box(
                    Modifier
                        .place(GridRect(col, row, 1, 1), metrics)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), LocalSkin.current.shape),
                )
            }
        }
        layout.widgets.forEach { widget ->
            key(widget.id) {
                EditableWidget(widget, layout, metrics, widget.id == selectedId, apps, now, onSelect, onPlace)
            }
        }
    }
}

private fun Modifier.place(rect: GridRect, metrics: GridMetrics) = this
    .offset(x = metrics.columnStep * rect.col, y = metrics.rowStep * rect.row)
    .size(metrics.width(rect.colSpan), metrics.height(rect.rowSpan))

@Composable
private fun EditableWidget(
    widget: WidgetInstance,
    layout: PageLayout,
    metrics: GridMetrics,
    selected: Boolean,
    apps: List<InstalledApp>?,
    now: ZonedDateTime,
    onSelect: (String) -> Unit,
    onPlace: (String, GridRect) -> Unit,
) {
    val rect = widget.rect
    val density = LocalDensity.current
    var move by remember { mutableStateOf<Offset?>(null) }
    var resize by remember { mutableStateOf<Offset?>(null) }

    fun Offset.columns() = with(density) { (x / metrics.columnStep.toPx()).roundToInt() }
    fun Offset.rows() = with(density) { (y / metrics.rowStep.toPx()).roundToInt() }
    fun currentTarget() = move?.let { rect.movedBy(it.columns(), it.rows(), layout.grid) }
        ?: resize?.let { rect.resizedBy(it.columns(), it.rows(), layout.grid) }
    val target = currentTarget()
    // Recalculated on release: the finger may have moved since the last frame was drawn.
    val drop by rememberUpdatedState { currentTarget()?.let { onPlace(widget.id, it) } }
    val select by rememberUpdatedState { onSelect(widget.id) }

    fun Float.asDp(): Dp = with(density) { toDp() }
    val moved = move ?: Offset.Zero
    val resized = resize ?: Offset.Zero
    val name = widgetName(widget.type)
    val description = stringResource(
        R.string.editor_widget_description, name, rect.col + 1, rect.row + 1, rect.colSpan, rect.rowSpan,
    )

    Box(
        Modifier
            .zIndex(if (target != null) 1f else 0f)
            .offset(
                x = metrics.columnStep * rect.col + moved.x.asDp(),
                y = metrics.rowStep * rect.row + moved.y.asDp(),
            )
            .size(
                width = (metrics.width(rect.colSpan) + resized.x.asDp()).coerceAtLeast(metrics.cellWidth / 2),
                height = (metrics.height(rect.rowSpan) + resized.y.asDp()).coerceAtLeast(metrics.cellHeight / 2),
            )
            .semantics {
                contentDescription = description
                this.selected = selected
            }
            .clickable { select() }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        select()
                        move = Offset.Zero
                    },
                    onDragEnd = {
                        drop()
                        move = null
                    },
                    onDragCancel = { move = null },
                    onDrag = { change, amount ->
                        change.consume()
                        move = (move ?: Offset.Zero) + amount
                    },
                )
            },
    ) {
        LauncherWidget(widget, now, apps, Modifier.fillMaxSize().alpha(if (target != null) 0.6f else 1f))
        if (selected) {
            Box(Modifier.fillMaxSize().border(3.dp, MaterialTheme.colorScheme.tertiary, LocalSkin.current.shape))
            ResizeHandle(
                description = stringResource(R.string.editor_resize, name),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragStart = { resize = Offset.Zero },
                            onDragEnd = {
                                drop()
                                resize = null
                            },
                            onDragCancel = { resize = null },
                            onDrag = { change, amount ->
                                change.consume()
                                resize = (resize ?: Offset.Zero) + amount
                            },
                        )
                    },
            )
        }
    }

    if (target != null) {
        val fits = layout.canPlace(target, ignoringId = widget.id)
        val color = if (fits) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
        Box(
            Modifier
                .zIndex(2f)
                .place(target, metrics)
                .background(color.copy(alpha = if (fits) 0.15f else 0.4f), LocalSkin.current.shape)
                .border(4.dp, color, LocalSkin.current.shape),
        )
    }
}

@Composable
private fun ResizeHandle(description: String, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.onTertiary
    Canvas(
        modifier
            .size(56.dp)
            // Its own node; otherwise it would be merged into the widget around it.
            .semantics(mergeDescendants = true) { contentDescription = description }
            .background(MaterialTheme.colorScheme.tertiary, LocalSkin.current.shape),
    ) {
        val near = size.width * 0.32f
        val far = size.width * 0.68f
        val head = size.width * 0.18f
        fun line(from: Offset, to: Offset) = drawLine(color, from, to, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        line(Offset(near, near), Offset(far, far))
        line(Offset(near, near), Offset(near + head, near))
        line(Offset(near, near), Offset(near, near + head))
        line(Offset(far, far), Offset(far - head, far))
        line(Offset(far, far), Offset(far, far - head))
    }
}
