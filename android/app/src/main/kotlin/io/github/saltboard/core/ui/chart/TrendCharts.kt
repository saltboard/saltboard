// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers

/*
 * Period charts for Week and Month (design.md section 5), drawn with Compose Canvas:
 * bars with a goal line and a highlighted bar, lines with an optional band (HRV baseline), range bars
 * (Body Battery high/low), a horizontal share bar (activities by type) and the Month calendar heat-grid.
 *
 * Style: at most 3 faint gridlines, Y labels on the right, no borders, 2 dp lines with round joins,
 * bars 60 % of the slot with 4 dp corners. Tapping a chart shows a tooltip with the value.
 * Every chart takes a TalkBack [description] (design.md section 8).
 */

/** The plot of the last draw; the tap handler uses it to map x to a day (mirrored in RTL). */
private class PlotBounds {
    var span: PlotSpan? = null
}

/** Common container: tap to select an index, haptic tick, merged TalkBack description. */
@Composable
private fun ChartCanvas(
    count: Int,
    description: String,
    height: Dp,
    modifier: Modifier,
    isSelectable: (Int) -> Boolean,
    onDraw: DrawScope.(selected: Int?, plot: PlotBounds) -> Unit,
) {
    var selected by remember(count) { mutableStateOf<Int?>(null) }
    val bounds = remember { PlotBounds() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    // Before the first draw: the whole width, mirrored like the plot will be.
    fun slotAt(x: Float, width: Int): Int =
        (bounds.span ?: PlotSpan(0f, width.toFloat(), rtl)).slotAt(x, count)
    val selectable by rememberUpdatedState(isSelectable)
    val haptics = LocalHapticFeedback.current
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description }
            .pointerInput(count, rtl) {
                detectTapGestures { offset ->
                    if (count == 0) return@detectTapGestures
                    val i = slotAt(offset.x, size.width)
                    selected = if (selected == i || !selectable(i)) null else i
                    if (selected !=
                        null
                    ) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
            }
            .pointerInput(count, rtl) {
                // Scrubbing: the chart consumes its own horizontal drag, so the period pager does not swipe.
                fun indexAt(x: Float): Int? {
                    if (count == 0) return null
                    val i = slotAt(x, size.width)
                    return if (selectable(i)) i else null
                }
                detectHorizontalDragGestures(
                    onDragStart = { offset -> indexAt(offset.x)?.let { selected = it } },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val i = indexAt(change.position.x)
                        if (i != null && i != selected) {
                            selected = i
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    },
                )
            },
    ) {
        onDraw(selected, bounds)
    }
}

/**
 * Vertical bars, one per day. Null = no data (no bar). [highlightIndex] (today) is drawn in full color,
 * the others at 40 %. [barColors] overrides the color per bar (e.g. sleep colored by score).
 * [goal] draws a dashed goal line labeled [goalLabel]. [zeroTicks] marks days with a known 0
 * (a 2 dp tick on the baseline, selectable); [futureFrom] is the index of the first day after
 * today, whose labels fade (docs/ux-empty-states.md section 5).
 */
@Composable
fun TrendBarChart(
    values: List<Double?>,
    xLabels: List<String?>,
    description: String,
    tooltip: (Int) -> String?,
    formatTick: (Double) -> String,
    modifier: Modifier = Modifier,
    color: Color = SaltboardTheme.colors.seriesSteps,
    barColors: List<Color?>? = null,
    highlightIndex: Int? = null,
    goal: Double? = null,
    goalLabel: String? = null,
    height: Dp = SaltboardSizes.chartInCard,
    zeroTicks: List<Boolean>? = null,
    futureFrom: Int? = null,
) {
    val measurer = rememberTextMeasurer(cacheSize = LABEL_CACHE_SIZE)
    val style = chartTextStyle()
    val tooltipStyle = MaterialTheme.typography.labelMedium.tabularNumbers().copy(
        color = MaterialTheme.colorScheme.inverseOnSurface,
    )
    val tooltipBg = MaterialTheme.colorScheme.inverseSurface
    val corners = SaltboardTheme.corners
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val goalColor = MaterialTheme.colorScheme.onSurfaceVariant
    val tooltipLook = TooltipLook(tooltipStyle, tooltipBg, goalColor, corners)
    val maxValue = maxOf(values.filterNotNull().maxOrNull() ?: 0.0, goal ?: 0.0)
    val ticks = niceTicks(0.0, maxValue, fromZero = true)
    val isZero = { i: Int -> values.getOrNull(i) == null && zeroTicks?.getOrNull(i) == true }

    val selectable = { i: Int -> values.getOrNull(i) != null || isZero(i) }
    ChartCanvas(values.size, description, height, modifier, isSelectable = selectable) {
            selected,
            plot,
        ->
        val frame = measuredFrame(measurer, style, tooltipStyle, ticks, formatTick, values.size)
        plot.span = frame.span
        drawGridAndAxes(frame, ticks, formatTick, xLabels, highlightIndex, measurer, style, grid, color, futureFrom)
        val barWidth = frame.slot * 0.6f
        val radius = minOf(4.dp.toPx(), barWidth / 2f)
        values.forEachIndexed { i, v ->
            val zero = isZero(i) || v == 0.0
            if (!zero && (v == null || v <= 0.0)) return@forEachIndexed
            val base = barColors?.getOrNull(i) ?: color
            val alpha = when {
                selected == i -> 1f
                highlightIndex == null -> 0.85f
                i == highlightIndex -> 1f
                else -> 0.4f
            }
            // A known 0: a 2 dp tick on the baseline, so it reads as "counted, none" and not as a gap.
            val top = if (zero) frame.bottom - ZERO_TICK_HEIGHT.toPx() else frame.y(v!!)
            corners.fillRoundRect(
                this,
                color = base.copy(alpha = base.alpha * alpha),
                topLeft = Offset(frame.x(i) - barWidth / 2f, top),
                size = Size(barWidth, frame.bottom - top),
                radius = radius,
            )
        }
        if (goal != null && goal > 0.0) {
            val y = frame.y(goal)
            drawLine(
                goalColor,
                Offset(frame.left, y),
                Offset(frame.right, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f),
            )
            if (goalLabel != null) {
                val layout = measurer.measure(goalLabel, style)
                val labelX = frame.span.startLabelX(layout.size.width.toFloat())
                drawText(layout, topLeft = Offset(labelX, y - layout.size.height - 1.dp.toPx()))
            }
        }
        selected?.let { i ->
            tooltip(i)?.let {
                drawTooltip(frame, i, it, measurer, tooltipLook)
            }
        }
    }
}

/**
 * Line through the non-null values (gaps where data is missing). With a band ([bandLow]..[bandHigh]
 * per day: Garmin's HRV balanced range, or the usual resting HR) the chart takes the baseline band
 * style ([baselineBandColors]): the band behind an `onSurfaceVariant` line, which replaces [color],
 * and the `primary` dot on the latest value. Labels from [futureFrom] (the first day after today)
 * on fade, as in [TrendBarChart].
 */
@Composable
fun TrendLineChart(
    values: List<Double?>,
    xLabels: List<String?>,
    description: String,
    tooltip: (Int) -> String?,
    formatTick: (Double) -> String,
    modifier: Modifier = Modifier,
    color: Color = SaltboardTheme.colors.seriesSteps,
    bandLow: List<Double?>? = null,
    bandHigh: List<Double?>? = null,
    highlightIndex: Int? = null,
    height: Dp = SaltboardSizes.chartInCard,
    futureFrom: Int? = null,
) {
    val measurer = rememberTextMeasurer(cacheSize = LABEL_CACHE_SIZE)
    val style = chartTextStyle()
    val tooltipStyle = MaterialTheme.typography.labelMedium.tabularNumbers().copy(
        color = MaterialTheme.colorScheme.inverseOnSurface,
    )
    val tooltipBg = MaterialTheme.colorScheme.inverseSurface
    val corners = SaltboardTheme.corners
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val guide = MaterialTheme.colorScheme.onSurfaceVariant
    val tooltipLook = TooltipLook(tooltipStyle, tooltipBg, guide, corners)
    val bandColors = baselineBandColors()
    val banded = bandLow != null && bandHigh != null
    val lineColor = if (banded) bandColors.line else color
    val all =
        values.filterNotNull() + bandLow.orEmpty().filterNotNull() +
            bandHigh.orEmpty().filterNotNull()
    val lo = all.minOrNull() ?: 0.0
    val hi = all.maxOrNull() ?: 1.0
    val pad = maxOf((hi - lo) * 0.1, 1.0)
    val ticks = niceTicks(lo - pad, hi + pad, fromZero = false)
    // Banded: the primary dot marks the latest value; otherwise today's point is drawn larger.
    val dotIndex = if (banded) values.indexOfLast { it != null } else highlightIndex

    ChartCanvas(values.size, description, height, modifier, isSelectable = {
        values.getOrNull(it) !=
            null
    }) { selected, plot ->
        val frame = measuredFrame(measurer, style, tooltipStyle, ticks, formatTick, values.size)
        plot.span = frame.span
        drawGridAndAxes(
            frame,
            ticks,
            formatTick,
            xLabels,
            highlightIndex,
            measurer,
            style,
            grid,
            lineColor,
            futureFrom,
        )
        if (bandLow != null && bandHigh != null) {
            drawBandRuns(frame, bandLow, bandHigh, bandColors.band)
        }
        drawValueRuns(frame, values, lineColor)
        dotIndex?.let { i ->
            values.getOrNull(i)?.let {
                val center = Offset(frame.x(i), frame.y(it))
                if (banded) {
                    drawLatestDot(bandColors.dot, center)
                } else {
                    drawCircle(lineColor, 4.dp.toPx(), center)
                }
            }
        }
        selected?.let { i ->
            values.getOrNull(i)?.let {
                drawCircle(lineColor, 4.dp.toPx(), Offset(frame.x(i), frame.y(it)))
            }
            tooltip(i)?.let { drawTooltip(frame, i, it, measurer, tooltipLook) }
        }
    }
}

/** Indices of the runs of consecutive days that have both band bounds. */
internal fun bandRuns(
    bandLow: List<Double?>,
    bandHigh: List<Double?>,
    count: Int,
): List<List<Int>> {
    val runs = mutableListOf<MutableList<Int>>()
    for (i in 0 until count) {
        if (bandLow.getOrNull(i) == null || bandHigh.getOrNull(i) == null) continue
        if (runs.lastOrNull()?.last() == i - 1) runs.last().add(i) else runs.add(mutableListOf(i))
    }
    return runs
}

/**
 * The band of [TrendLineChart]: one polygon per run of days with both bounds; a single day is a
 * slot-wide block.
 */
private fun DrawScope.drawBandRuns(
    frame: Frame,
    bandLow: List<Double?>,
    bandHigh: List<Double?>,
    color: Color,
) {
    val half = frame.slot / 2f
    bandRuns(bandLow, bandHigh, frame.count).forEach { run ->
        val path = Path()
        if (run.size == 1) {
            val i = run.single()
            val top = frame.y(bandHigh[i]!!)
            val bottom = frame.y(bandLow[i]!!)
            path.moveTo(frame.x(i) - half, top)
            path.lineTo(frame.x(i) + half, top)
            path.lineTo(frame.x(i) + half, bottom)
            path.lineTo(frame.x(i) - half, bottom)
        } else {
            run.forEachIndexed { k, i ->
                val y = frame.y(bandHigh[i]!!)
                if (k == 0) path.moveTo(frame.x(i), y) else path.lineTo(frame.x(i), y)
            }
            run.asReversed().forEach { i -> path.lineTo(frame.x(i), frame.y(bandLow[i]!!)) }
        }
        path.close()
        drawPath(path, color)
    }
}

/** Line segments between consecutive days with data; a day alone between gaps is a 3 dp dot. */
private fun DrawScope.drawValueRuns(frame: Frame, values: List<Double?>, color: Color) {
    val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    var run = mutableListOf<Offset>()
    fun flush() {
        when (run.size) {
            0 -> Unit

            1 -> drawCircle(color, radius = 3.dp.toPx(), center = run.single())

            else -> drawPath(
                Path().apply {
                    moveTo(run.first().x, run.first().y)
                    run.drop(1).forEach { lineTo(it.x, it.y) }
                },
                color,
                style = stroke,
            )
        }
        run = mutableListOf()
    }
    values.forEachIndexed { i, v ->
        if (v == null) flush() else run.add(Offset(frame.x(i), frame.y(v)))
    }
    flush()
}

/**
 * Floating bars from [low] to [high] per day (Body Battery range, design.md section 5). Labels from
 * [futureFrom] (the first day after today) on fade, as in [TrendBarChart].
 */
@Composable
fun TrendRangeBarChart(
    low: List<Double?>,
    high: List<Double?>,
    xLabels: List<String?>,
    description: String,
    tooltip: (Int) -> String?,
    formatTick: (Double) -> String,
    modifier: Modifier = Modifier,
    color: Color = SaltboardTheme.colors.seriesSteps,
    highlightIndex: Int? = null,
    maxValue: Double = 100.0,
    height: Dp = SaltboardSizes.chartInCard,
    futureFrom: Int? = null,
) {
    val measurer = rememberTextMeasurer(cacheSize = LABEL_CACHE_SIZE)
    val style = chartTextStyle()
    val tooltipStyle = MaterialTheme.typography.labelMedium.tabularNumbers().copy(
        color = MaterialTheme.colorScheme.inverseOnSurface,
    )
    val tooltipBg = MaterialTheme.colorScheme.inverseSurface
    val corners = SaltboardTheme.corners
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val guide = MaterialTheme.colorScheme.onSurfaceVariant
    val tooltipLook = TooltipLook(tooltipStyle, tooltipBg, guide, corners)
    val ticks = niceTicks(0.0, maxValue, fromZero = true)
    val count = maxOf(low.size, high.size)

    ChartCanvas(count, description, height, modifier, isSelectable = {
        high.getOrNull(it) != null
    }) { selected, plot ->
        val frame = measuredFrame(measurer, style, tooltipStyle, ticks, formatTick, count)
        plot.span = frame.span
        drawGridAndAxes(frame, ticks, formatTick, xLabels, highlightIndex, measurer, style, grid, color, futureFrom)
        val barWidth = frame.slot * 0.6f
        val radius = minOf(4.dp.toPx(), barWidth / 2f)
        for (i in 0 until count) {
            val h = high.getOrNull(i) ?: continue
            val l = low.getOrNull(i) ?: h
            val alpha = when {
                selected == i -> 1f
                highlightIndex == null -> 0.85f
                i == highlightIndex -> 1f
                else -> 0.4f
            }
            val top = frame.y(maxOf(h, l))
            val bottom = maxOf(frame.y(minOf(h, l)), top + 2.dp.toPx())
            corners.fillRoundRect(
                this,
                color = color.copy(alpha = alpha),
                topLeft = Offset(frame.x(i) - barWidth / 2f, top),
                size = Size(barWidth, bottom - top),
                radius = radius,
            )
        }
        selected?.let { i ->
            tooltip(i)?.let { drawTooltip(frame, i, it, measurer, tooltipLook) }
        }
    }
}

/** Horizontal bar showing [fraction] (0..1) of the track, in an activity color (activities by type). */
@Composable
fun ShareBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val corners = SaltboardTheme.corners
    Canvas(modifier.fillMaxWidth().height(8.dp)) {
        val r = size.height / 2f
        corners.fillRoundRect(this, track, radius = r)
        if (fraction <= 0f) return@Canvas
        val w = maxOf(size.width * fraction.coerceAtMost(1f), size.height)
        // Fills from the start edge: the right in RTL.
        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - w else 0f
        corners.fillRoundRect(
            this,
            color,
            topLeft = Offset(left, 0f),
            size = Size(w, size.height),
            radius = r,
        )
    }
}
