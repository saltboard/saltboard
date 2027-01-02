// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.theme.RectRadii
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardTheme

// ---------------------------------------------------------------- columns

/**
 * Column chart, one bar per value (e.g. steps per day). A null value draws no bar (missing is not
 * zero).
 *
 * @param labels one X label per bar ("" to skip a label, e.g. Month shows 1/8/15/22/29).
 * @param highlightIndex today's or the selected bar: full series color with a 4 dp dot under its
 *   label; the other bars use it at 40%. When null, every bar is full color.
 * @param goal dashed goal line labeled [goalLabel].
 * @param barColors per-bar color override (e.g. sleep colored by score); highlight alpha still
 *   applies.
 * @param tooltip text of the marker for bar i; defaults to the label + value + [unit].
 * @param band the person's usual range (sleep), the baseline band ([baselineBandColors]) behind
 *   the bars; the bars keep their colours and highlight, which already mark the selected bar.
 * @param parts draws every bar in two parts, the first in [color]. Such bars do not fade beside the
 *   highlighted one: at 40% the parts look alike, and the dot marks the bar.
 * @param spoken what TalkBack reads for bar i; defaults to [tooltip].
 */
@Composable
fun SaltboardColumnChart(
    values: List<Double?>,
    modifier: Modifier = Modifier,
    height: Dp = SaltboardSizes.chartInCard,
    labels: List<String> = emptyList(),
    highlightIndex: Int? = null,
    goal: Double? = null,
    goalLabel: String? = stringResource(R.string.chart_goal),
    color: Color = Color.Unspecified,
    barColors: List<Color>? = null,
    yFormatter: (Double) -> String = ::chartAxisNumber,
    unit: String = "",
    tooltip: ((Int) -> String)? = null,
    contentDescription: String? = null,
    referenceLines: List<ChartReferenceLine> = emptyList(),
    onSelect: ((Int) -> Unit)? = null,
    band: ClosedFloatingPointRange<Double>? = null,
    parts: ColumnParts? = null,
    spoken: (@Composable (Int) -> String)? = null,
) {
    val count = values.size
    val baseColor = if (color == Color.Unspecified) SaltboardTheme.colors.seriesSteps else color
    val bandColor = baselineBandColors().band
    val refStyle = rememberRefLineStyle()
    val corners = SaltboardTheme.corners
    val dataMax = (
        values.filterNotNull() + listOfNotNull(goal, band?.endInclusive) +
            referenceLines.map { it.value }
        ).maxOrNull() ?: 1.0
    val yTicks = remember(dataMax) { niceTicks(0.0, dataMax, includeZero = true) }
    val slot = 1f / count.coerceAtLeast(1)
    fun center(i: Int): Float = (i + 0.5f) * slot
    val marker = columnMarker(tooltip, labels, values, unit)

    ChartCanvas(
        modifier = modifier,
        height = height,
        yTicks = yTicks,
        yFormatter = yFormatter,
        xLabels = columnLabels(labels.take(count), ::center),
        dotUnderLabelAt = highlightIndex?.takeIf {
            it in 0 until count && labels.isNotEmpty()
        }?.let { center(it) },
        itemCount = count,
        indexAtFraction = { f ->
            if (count ==
                0
            ) {
                null
            } else {
                (f / slot).toInt().coerceIn(0, count - 1)
            }
        },
        fractionOfIndex = { center(it) },
        tooltipText = marker,
        spokenText = spoken ?: { marker(it) },
        contentDescription = contentDescription,
        onSelect = onSelect,
    ) { plot, span, yToPx, selected ->
        drawBaselineBand(bandColor, band, plot, yToPx)
        val barWidth = plot.width * slot * 0.6f
        values.forEachIndexed { i, value ->
            if (value == null || value <= 0.0) return@forEachIndexed
            if (parts != null) {
                drawColumnInParts(
                    parts = parts,
                    firstColor = baseColor,
                    share = parts.share(i, value),
                    bar = Rect(
                        offset = Offset(span.xAt(center(i)) - barWidth / 2, yToPx(value)),
                        size = Size(barWidth, plot.bottom - yToPx(value)),
                    ),
                    corners = corners,
                )
                return@forEachIndexed
            }
            val c = barColors?.getOrNull(i) ?: baseColor
            drawColumn(
                color = if (isEmphasized(i, highlightIndex, selected)) c else c.copy(alpha = 0.4f),
                topLeft = Offset(span.xAt(center(i)) - barWidth / 2, yToPx(value)),
                width = barWidth,
                bottom = plot.bottom,
                corners = corners,
            )
        }
        drawReferenceLines(
            listOfNotNull(
                goal?.let {
                    ChartReferenceLine(it, goalLabel)
                },
            ) + referenceLines,
            plot,
            yToPx,
            refStyle,
        )
    }
}

/** A bar is full colour when nothing is highlighted, or when it is highlighted or selected. */
private fun isEmphasized(i: Int, highlightIndex: Int?, selected: Int?): Boolean =
    highlightIndex == null || i == highlightIndex || i == selected

/**
 * One column from [topLeft] down to [bottom], [width] wide, 4 dp top corners (design.md §5) in
 * the app's [corners].
 */
internal fun DrawScope.drawColumn(
    color: Color,
    topLeft: Offset,
    width: Float,
    bottom: Float,
    corners: SaltboardCorners,
) {
    val radius = 4.dp.toPx()
    val path = corners.roundRectPath(
        Rect(topLeft.x, topLeft.y, topLeft.x + width, bottom),
        RectRadii(topLeft = radius, topRight = radius, bottomRight = 0f, bottomLeft = 0f),
    )
    drawPath(path, color)
}

/** X labels of a bar chart: one per bar at [center], skipping empty ones. */
private fun columnLabels(labels: List<String>, center: (Int) -> Float): List<AxisLabel> =
    labels.mapIndexedNotNull { i, text ->
        text.takeIf { it.isNotEmpty() }?.let { AxisLabel(center(i), it) }
    }

/** The marker texts of a column chart: the caller's [tooltip] or the default one. */
private fun columnMarker(
    tooltip: ((Int) -> String)?,
    labels: List<String>,
    values: List<Double?>,
    unit: String,
): (Int) -> String = tooltip ?: { i -> columnTooltip(labels.getOrNull(i), values[i], unit) }

/** Default marker text of a column: "‹label› · ‹value unit›", "–" for a missing value. */
private fun columnTooltip(label: String?, value: Double?, unit: String): String = listOfNotNull(
    label?.takeIf { it.isNotEmpty() },
    value?.let { withUnit(chartValueNumber(it), unit) } ?: "–",
).joinToString(" · ")

/**
 * Range bars (design.md: Body Battery high/low per day). Each bar spans [lows] to [highs];
 * a missing pair draws nothing. [yRange] fixes the scale (e.g. 0..100).
 */
@Composable
fun SaltboardRangeBarChart(
    lows: List<Double?>,
    highs: List<Double?>,
    modifier: Modifier = Modifier,
    height: Dp = SaltboardSizes.chartInCard,
    labels: List<String> = emptyList(),
    highlightIndex: Int? = null,
    yRange: ClosedFloatingPointRange<Double>? = null,
    color: Color = Color.Unspecified,
    yFormatter: (Double) -> String = ::chartAxisNumber,
    unit: String = "",
    tooltip: ((Int) -> String)? = null,
    contentDescription: String? = null,
    onSelect: ((Int) -> Unit)? = null,
) {
    val count = minOf(lows.size, highs.size)
    val baseColor = if (color == Color.Unspecified) SaltboardTheme.colors.seriesSteps else color
    val all = (lows.take(count) + highs.take(count)).filterNotNull()
    val minV = yRange?.start ?: all.minOrNull() ?: 0.0
    val maxV = yRange?.endInclusive ?: all.maxOrNull() ?: 1.0
    val yTicks = remember(minV, maxV) { niceTicks(minV, maxV, includeZero = yRange == null) }
    val corners = SaltboardTheme.corners
    val slot = if (count == 0) 1f else 1f / count
    fun center(i: Int): Float = (i + 0.5f) * slot

    ChartCanvas(
        modifier = modifier,
        height = height,
        yTicks = yTicks,
        yFormatter = yFormatter,
        xLabels = columnLabels(labels.take(count), ::center),
        dotUnderLabelAt = highlightIndex?.takeIf {
            it in 0 until count && labels.isNotEmpty()
        }?.let { center(it) },
        itemCount = count,
        indexAtFraction = { f ->
            if (count ==
                0
            ) {
                null
            } else {
                (f / slot).toInt().coerceIn(0, count - 1)
            }
        },
        fractionOfIndex = { center(it) },
        tooltipText = tooltip ?: { i ->
            val lo = lows[i]
            val hi = highs[i]
            val value = if (lo != null &&
                hi != null
            ) {
                withUnit("${chartValueNumber(lo)}–${chartValueNumber(hi)}", unit)
            } else {
                "–"
            }
            listOfNotNull(
                labels.getOrNull(i)?.takeIf {
                    it.isNotEmpty()
                },
                value,
            ).joinToString(" · ")
        },
        contentDescription = contentDescription,
        onSelect = onSelect,
    ) { plot, span, yToPx, selected ->
        val barWidth = (plot.width * slot * 0.4f).coerceAtMost(12.dp.toPx())
        for (i in 0 until count) {
            val lo = lows[i] ?: continue
            val hi = highs[i] ?: continue
            val emphasized = highlightIndex == null || i == highlightIndex || i == selected
            val top = yToPx(maxOf(lo, hi))
            val bottom = yToPx(minOf(lo, hi))
            corners.fillRoundRect(
                this,
                color = if (emphasized) baseColor else baseColor.copy(alpha = 0.4f),
                topLeft = Offset(span.xAt(center(i)) - barWidth / 2, top),
                size = Size(barWidth, (bottom - top).coerceAtLeast(barWidth)),
                radius = barWidth / 2,
            )
        }
    }
}
