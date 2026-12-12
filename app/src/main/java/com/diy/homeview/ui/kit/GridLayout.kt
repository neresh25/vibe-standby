package com.diy.homeview.ui.kit

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.diy.homeview.ui.canvas.LocalCanvas
import com.diy.homeview.ui.theme.HvDimens

/**
 * An exact grid across the canvas: 32 dp margin, 16 dp gaps (see the plan). [width] is the real canvas width.
 * On the 1280 tablet canvas, Home Modular is 4 x 3 (cells about 292 x 234.7) and the Home app is 5 x 3
 * (about 230.4 x 234.7). [sideMargin] is the left/right margin (wider than [margin] next to a camera hole).
 */
class GridSpec(
    val columns: Int,
    val rows: Int,
    val width: Dp = HvDimens.baseWidth,
    val margin: Dp = HvDimens.gridMargin,
    val gap: Dp = HvDimens.gap,
    val sideMargin: Dp = margin,
    val height: Dp = HvDimens.designHeight,
    val topMargin: Dp = margin,
) {
    val cellWidth: Dp = (width - sideMargin * 2 - gap * (columns - 1)) / columns
    val cellHeight: Dp = (height - topMargin - margin - gap * (rows - 1)) / rows

    fun x(column: Int): Dp = sideMargin + (cellWidth + gap) * column
    fun y(row: Int): Dp = topMargin + (cellHeight + gap) * row
}


/** A grid across the real canvas, kept clear of the camera hole at the sides. */
@Composable
fun rememberGridSpec(columns: Int, rows: Int): GridSpec {
    val canvas = LocalCanvas.current
    return remember(columns, rows, canvas) {
        GridSpec(
            columns, rows, width = canvas.width, sideMargin = canvas.side(HvDimens.gridMargin),
            height = canvas.height, topMargin = canvas.top(HvDimens.gridMargin),
        )
    }
}

/** Places a tile in the grid. Use inside a Box that fills the canvas. */
fun Modifier.gridCell(spec: GridSpec, column: Int, row: Int, columnSpan: Int = 1, rowSpan: Int = 1): Modifier =
    this
        .offset(spec.x(column), spec.y(row))
        .size(
            spec.cellWidth * columnSpan + spec.gap * (columnSpan - 1),
            spec.cellHeight * rowSpan + spec.gap * (rowSpan - 1),
        )
