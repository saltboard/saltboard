// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalTextApi::class)

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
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
        tooltipText = tooltip ?: { i -> columnTooltip(labels.getOrNull(i), values[i], unit) },
        contentDescription = contentDescription,
        onSelect = onSelect,
    ) { plot, span, yToPx, selected ->
        drawBaselineBand(bandColor, band, plot, yToPx)
        val barWidth = plot.width * slot * 0.6f
        values.forEachIndexed { i, value ->
            if (value == null || value <= 0.0) return@forEachIndexed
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
private fun DrawScope.drawColumn(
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
private fun columnLabels(labels: List<String>, center: (Int) -> Float): List<Pair<Float, String>> =
    labels.mapIndexedNotNull { i, text -> text.takeIf { it.isNotEmpty() }?.let { center(i) to it } }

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

/**
 * Horizontal stacked proportion bar (design.md: sleep stages, stress proportions). Segments are
 * scaled to their total and separated by 2 dp gaps; the ends are fully rounded. Legend is the
 * caller's.
 */
@Composable
fun SaltboardStackedBar(
    segments: List<SaltboardStackSegment>,
    modifier: Modifier = Modifier,
    height: Dp = 12.dp,
    contentDescription: String? = null,
) {
    val parts = segments.filter { it.value > 0.0 }
    val total = parts.sumOf { it.value }
    val corners = SaltboardTheme.corners
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .then(
                if (contentDescription !=
                    null
                ) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            ),
    ) {
        if (total <= 0.0) return@Canvas
        val gap = 2.dp.toPx()
        val usable = size.width - gap * (parts.size - 1)
        val radius = size.height / 2
        val inner = 2.dp.toPx()
        // Segments follow the reading direction: the first one at the start edge (right in RTL).
        val rtl = layoutDirection == LayoutDirection.Rtl
        var offset = 0f
        parts.forEachIndexed { i, segment ->
            val w = (segment.value / total * usable).toFloat()
            val leftEnd = if (rtl) i == parts.lastIndex else i == 0
            val rightEnd = if (rtl) i == 0 else i == parts.lastIndex
            val left = if (rtl) size.width - offset - w else offset
            val path = corners.roundRectPath(
                Rect(left, 0f, left + w, size.height),
                RectRadii(
                    topLeft = if (leftEnd) radius else inner,
                    topRight = if (rightEnd) radius else inner,
                    bottomRight = if (rightEnd) radius else inner,
                    bottomLeft = if (leftEnd) radius else inner,
                ),
            )
            drawPath(path, segment.color)
            offset += w + gap
        }
    }
}
