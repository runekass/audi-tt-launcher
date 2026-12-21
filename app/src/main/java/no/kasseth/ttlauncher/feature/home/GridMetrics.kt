package no.kasseth.ttlauncher.feature.home

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import no.kasseth.ttlauncher.core.model.GridSize

private val CellGap = 12.dp

/** Converts grid cells to screen distances for the space available. */
data class GridMetrics(val cellWidth: Dp, val cellHeight: Dp) {
    /** Distance from one column or row to the next. */
    val columnStep: Dp get() = cellWidth + CellGap
    val rowStep: Dp get() = cellHeight + CellGap

    fun width(colSpan: Int): Dp = columnStep * colSpan - CellGap
    fun height(rowSpan: Int): Dp = rowStep * rowSpan - CellGap

    companion object {
        fun of(grid: GridSize, width: Dp, height: Dp) = GridMetrics(
            cellWidth = (width - CellGap * (grid.columns - 1)) / grid.columns,
            cellHeight = (height - CellGap * (grid.rows - 1)) / grid.rows,
        )
    }
}
