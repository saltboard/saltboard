// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp

/**
 * Short items (a legend) in as many columns as fit without breaking a line of any item: all in one
 * row, spread from edge to edge, else in halves, else one per row. Measured, so it holds for any
 * language, font size and system font.
 *
 * @param gap the smallest space between two columns.
 * @param rowGap between two rows.
 */
@Composable
fun EvenColumns(
    gap: Dp,
    rowGap: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Layout(content, modifier.fillMaxWidth(), EvenColumnsPolicy(gap, rowGap))

private data class EvenColumnsPolicy(private val gap: Dp, private val rowGap: Dp) : MeasurePolicy {
    /** One row of whole lines: what a parent has to offer for it. */
    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ): Int = measurables.sumOf { it.maxIntrinsicWidth(height) } +
        gap.roundToPx() * (measurables.size - 1)

    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val gapPx = gap.roundToPx()
        val widths = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        // A parent that asks for the height without a width gets the height of one row.
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            widths.sum() + gapPx * (measurables.size - 1)
        }
        val spare = width - widths.sum()
        val half = (width - gapPx) / 2
        val columns = when {
            spare >= gapPx * (measurables.size - 1) -> measurables.size
            widths.all { it <= half } -> 2
            else -> 1
        }
        val oneRow = columns == measurables.size
        val items = measurables.mapIndexed { i, item ->
            val itemWidth = when {
                oneRow -> widths[i]
                columns == 2 -> half
                else -> width
            }
            item.measure(Constraints.fixedWidth(itemWidth))
        }
        val between = if (oneRow && items.size > 1) spare / (items.size - 1) else gapPx
        val rows = items.chunked(columns)
        val height = rows.sumOf { row -> row.maxOf { it.height } } +
            rowGap.roundToPx() * (rows.size - 1)
        return layout(width, height) {
            var y = 0
            rows.forEach { row ->
                var x = 0
                row.forEach {
                    it.placeRelative(x, y)
                    x += it.width + between
                }
                y += row.maxOf { it.height } + rowGap.roundToPx()
            }
        }
    }
}
