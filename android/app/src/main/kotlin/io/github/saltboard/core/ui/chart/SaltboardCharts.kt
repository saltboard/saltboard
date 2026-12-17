// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

@file:OptIn(ExperimentalTextApi::class)

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.text.NumberFormat
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Saltboard charts (design.md section 5). Every chart in Saltboard goes through this file.
 *
 * They are drawn with a plain Compose Canvas rather than Vico: the design needs only lines, bars,
 * range bars and a stacked bar, and drawing them directly gives exact control over gridlines,
 * highlight, goal line and the scrub marker with no third-party API surface.
 *
 * Common look: at most 3 horizontal gridlines (1 dp, outlineVariant 50%), Y labels on the right
 * (3 clean values), labelSmall + tabular figures, no border, no vertical gridlines.
 * Interaction: tap or horizontal drag shows a 1 dp guide and an inverseSurface tooltip; a haptic
 * tick fires per step; the tooltip hides 2 s after release. No zoom.
 */

/** A label on the X axis at data coordinate [x]. */
@Immutable
data class ChartLabel(val x: Double, val text: String)

/**
 * A horizontal reference line (goal, average). Dashed 4/4 dp, 1 dp, onSurfaceVariant; [dotted]
 * draws 2/4 dp dots instead, so two lines in one chart (fitness age: actual vs achievable) differ
 * by more than their label.
 */
@Immutable
data class ChartReferenceLine(
    val value: Double,
    val label: String? = null,
    val dashed: Boolean = true,
    val dotted: Boolean = false,
)

/** One segment of [SaltboardStackedBar]. */
@Immutable
data class SaltboardStackSegment(val value: Double, val color: Color)

// ---------------------------------------------------------------- line

/**
 * Line chart of [y] against [x] (e.g. HR over elapsed minutes). [x] must be ascending.
 *
 * @param color line color; defaults to `SaltboardTheme.colors.seriesSteps` (pass the activity color on
 *   activity charts).
 * @param areaFill gradient fill 20% -> 0% under the line (design.md: HR charts only).
 * @param xRange fixed X range (e.g. 0..24 h); defaults to the data range.
 * @param xLabels X axis labels; when null, 3-4 clean values of the X range are shown.
 * @param gapThreshold when two consecutive points are further apart than this (in X units), the
 *   line breaks.
 * @param band the person's usual range (resting HR, HRV, VO2max), in the baseline band style
 *   ([baselineBandColors]): the band behind an `onSurfaceVariant` line, which replaces [color],
 *   and the `primary` dot on the latest point.
 * @param tooltip text of the marker for point i; defaults to the Y value + [unit].
 * @param xBands shaded X ranges drawn behind the data (e.g. wakesurf runs on an activity chart), in
 *   X units.
 * @param xBandColor color of [xBands]; defaults to `secondaryContainer` at 60%.
 * @param stepped draw the line as steps (hold each value until the next point), e.g. Body Battery.
 * @param showPoints draw a 4 dp dot on every point (sparse series).
 * @param secondaryX / [secondaryY] a second series on the same scale (e.g. HRV 7-day average,
 *   lowest SpO2), dashed in the line's colour at 70 %.
 * @param secondarySolid draw the second series as a solid 2 dp line in `onSurfaceVariant`
 *   instead: a moving average through dense points (weigh-ins), where short dashes would break
 *   into scattered strokes (#136).
 * @param secondaryGapThreshold [gapThreshold] of the secondary series (e.g. weigh-in dots with a
 *   joined trend line); defaults to [gapThreshold].
 * @param onSelect called with the point index when the user selects a point (tap, drag or TalkBack
 *   action).
 * @param yTicks fixed Y gridline values (ascending, e.g. clean pace steps); the values must lie
 *   inside them. Defaults to 3 clean values covering the data.
 * @param invertY draw the smallest value at the top (pace: faster is higher).
 */
@Composable
fun SaltboardLineChart(
    x: List<Double>,
    y: List<Double>,
    modifier: Modifier = Modifier,
    height: Dp = SaltboardSizes.chartInCard,
    color: Color = Color.Unspecified,
    areaFill: Boolean = false,
    xRange: ClosedFloatingPointRange<Double>? = null,
    xLabels: List<ChartLabel>? = null,
    yFormatter: (Double) -> String = ::chartAxisNumber,
    unit: String = "",
    gapThreshold: Double? = null,
    band: ClosedFloatingPointRange<Double>? = null,
    referenceLines: List<ChartReferenceLine> = emptyList(),
    tooltip: ((Int) -> String)? = null,
    contentDescription: String? = null,
    xBands: List<ClosedFloatingPointRange<Double>> = emptyList(),
    xBandColor: Color = Color.Unspecified,
    stepped: Boolean = false,
    showPoints: Boolean = false,
    secondaryX: List<Double> = emptyList(),
    secondaryY: List<Double> = emptyList(),
    onSelect: ((Int) -> Unit)? = null,
    yTicks: List<Double>? = null,
    invertY: Boolean = false,
    secondaryGapThreshold: Double? = gapThreshold,
    secondarySolid: Boolean = false,
) {
    val count = minOf(x.size, y.size)
    val secondaryCount = minOf(secondaryX.size, secondaryY.size)
    val xBandFill = if (xBandColor ==
        Color.Unspecified
    ) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
    } else {
        xBandColor
    }
    val bandColors = baselineBandColors()
    val lineColor = when {
        band != null -> bandColors.line
        color == Color.Unspecified -> SaltboardTheme.colors.seriesSteps
        else -> color
    }
    val surface = MaterialTheme.colorScheme.surface
    val secondaryColor = if (secondarySolid) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        lineColor.copy(alpha = 0.7f)
    }
    val refStyle = rememberRefLineStyle()

    val xMin = xRange?.start ?: x.take(count).minOrNull() ?: 0.0
    val xMaxRaw = xRange?.endInclusive ?: x.take(count).maxOrNull() ?: 1.0
    val xMax = if (xMaxRaw > xMin) xMaxRaw else xMin + 1.0

    val extraY =
        referenceLines.map { it.value } + listOfNotNull(band?.start, band?.endInclusive) +
            secondaryY.take(secondaryCount)
    val dataMin = (y.take(count) + extraY).minOrNull() ?: 0.0
    val dataMax = (y.take(count) + extraY).maxOrNull() ?: 1.0
    val autoTicks = remember(dataMin, dataMax) { niceTicks(dataMin, dataMax, includeZero = false) }
    val ticks = yTicks?.takeIf { it.size >= 2 } ?: autoTicks

    val labels = xLabels ?: remember(xMin, xMax) {
        niceTicks(xMin, xMax, count = 4, includeZero = false)
            .filter { it in xMin..xMax }
            .map { ChartLabel(it, chartAxisNumber(it)) }
    }
    fun fraction(v: Double): Float = ((v - xMin) / (xMax - xMin)).toFloat().coerceIn(0f, 1f)

    ChartCanvas(
        modifier = modifier,
        height = height,
        yTicks = ticks,
        yFormatter = yFormatter,
        invertY = invertY,
        xLabels = labels.filter { it.x in xMin..xMax }.map { fraction(it.x) to it.text },
        dotUnderLabelAt = null,
        itemCount = count,
        indexAtFraction = { f ->
            if (count == 0) {
                null
            } else {
                val target = xMin + f * (xMax - xMin)
                (0 until count).minByOrNull { abs(x[it] - target) }
            }
        },
        fractionOfIndex = { fraction(x[it]) },
        tooltipText = tooltip ?: { i -> withUnit(chartValueNumber(y[i]), unit) },
        contentDescription = contentDescription,
        onSelect = onSelect,
    ) { plot, span, yToPx, selected ->
        xBands.forEach { range ->
            val (l, r) = span.between(fraction(range.start), fraction(range.endInclusive))
            if (r >
                l
            ) {
                drawRect(
                    xBandFill,
                    topLeft = Offset(l, plot.top),
                    size = Size(r - l, plot.height),
                )
            }
        }
        drawBaselineBand(bandColors.band, band, plot, yToPx)
        drawReferenceLines(referenceLines, plot, yToPx, refStyle)
        if (secondaryCount >= 2) {
            val stroke = if (secondarySolid) {
                Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            } else {
                Stroke(
                    width = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
                )
            }
            val path = Path()
            for (i in 0 until secondaryCount) {
                val px = span.xAt(fraction(secondaryX[i]))
                val py = yToPx(secondaryY[i])
                val gap = secondaryGapThreshold
                val breakHere = i == 0 || (gap != null && secondaryX[i] - secondaryX[i - 1] > gap)
                if (breakHere) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, secondaryColor, style = stroke)
        }
        if (showPoints) {
            for (i in 0 until count) {
                drawCircle(
                    lineColor,
                    radius = 2.dp.toPx(),
                    center = Offset(span.xAt(fraction(x[i])), yToPx(y[i])),
                )
            }
        }
        if (count >= 2) {
            val segments = lineSegments(
                points = (0 until count).map { Offset(span.xAt(fraction(x[it])), yToPx(y[it])) },
                breaks = (0 until count).map { i ->
                    i == 0 || (gapThreshold != null && x[i] - x[i - 1] > gapThreshold)
                },
                stepped = stepped,
            )
            drawLineSegments(segments, lineColor, areaFill, plot)
        }
        if (band != null && count > 0) {
            drawLatestDot(
                bandColors.dot,
                Offset(span.xAt(fraction(x[count - 1])), yToPx(y[count - 1])),
            )
        }
        if (selected != null && selected < count) {
            val center = Offset(span.xAt(fraction(x[selected])), yToPx(y[selected]))
            drawCircle(surface, radius = 5.dp.toPx(), center = center)
            drawCircle(lineColor, radius = 3.5.dp.toPx(), center = center)
        }
    }
}

/**
 * Segments of [SaltboardLineChart]'s line through [points] (canvas offsets, ascending x): a new
 * segment starts where [breaks] is true (a gap); [stepped] holds each value until the next point.
 */
internal fun lineSegments(
    points: List<Offset>,
    breaks: List<Boolean>,
    stepped: Boolean,
): List<List<Offset>> {
    val segments = mutableListOf<MutableList<Offset>>()
    points.forEachIndexed { i, point ->
        val segment = segments.lastOrNull()
        when {
            breaks[i] || segment == null -> segments += mutableListOf(point)
            // Stepped: hold the previous value until this point's X, then jump.
            stepped -> segment += listOf(Offset(point.x, segment.last().y), point)
            else -> segment += point
        }
    }
    return segments
}

/**
 * Draws [segments] in [color]: a segment of one point is a 1.5 dp dot. [areaFill] adds
 * [drawAreaFill] under the line.
 */
private fun DrawScope.drawLineSegments(
    segments: List<List<Offset>>,
    color: Color,
    areaFill: Boolean,
    plot: Rect,
) {
    if (areaFill) drawAreaFill(segments, color, plot)
    val stroke = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    segments.forEach { segment ->
        if (segment.size == 1) {
            drawCircle(color, radius = 1.5.dp.toPx(), center = segment.first())
        } else {
            val path = Path()
            path.moveTo(segment.first().x, segment.first().y)
            segment.drop(1).forEach { path.lineTo(it.x, it.y) }
            drawPath(path, color, style = stroke)
        }
    }
}

/** The 20% → 0% gradient of [color] under each segment of two or more points, down to [plot]. */
private fun DrawScope.drawAreaFill(segments: List<List<Offset>>, color: Color, plot: Rect) {
    val brush = Brush.verticalGradient(
        listOf(color.copy(alpha = 0.2f), color.copy(alpha = 0f)),
        startY = plot.top,
        endY = plot.bottom,
    )
    segments.filter { it.size >= 2 }.forEach { segment ->
        val area = Path()
        area.moveTo(segment.first().x, plot.bottom)
        segment.forEach { area.lineTo(it.x, it.y) }
        area.lineTo(segment.last().x, plot.bottom)
        area.close()
        drawPath(area, brush)
    }
}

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

/** One column from [topLeft] down to [bottom], [width] wide, 4 dp top corners (design.md §5). */
private fun DrawScope.drawColumn(color: Color, topLeft: Offset, width: Float, bottom: Float) {
    val radius = CornerRadius(4.dp.toPx())
    val path = Path().apply {
        addRoundRect(
            RoundRect(
                left = topLeft.x,
                top = topLeft.y,
                right = topLeft.x + width,
                bottom = bottom,
                topLeftCornerRadius = radius,
                topRightCornerRadius = radius,
                bottomRightCornerRadius = CornerRadius.Zero,
                bottomLeftCornerRadius = CornerRadius.Zero,
            ),
        )
    }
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
            drawRoundRect(
                color = if (emphasized) baseColor else baseColor.copy(alpha = 0.4f),
                topLeft = Offset(span.xAt(center(i)) - barWidth / 2, top),
                size = Size(barWidth, (bottom - top).coerceAtLeast(barWidth)),
                cornerRadius = CornerRadius(barWidth / 2),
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
        val radius = CornerRadius(size.height / 2)
        val inner = CornerRadius(2.dp.toPx())
        // Segments follow the reading direction: the first one at the start edge (right in RTL).
        val rtl = layoutDirection == LayoutDirection.Rtl
        var offset = 0f
        parts.forEachIndexed { i, segment ->
            val w = (segment.value / total * usable).toFloat()
            val leftEnd = if (rtl) i == parts.lastIndex else i == 0
            val rightEnd = if (rtl) i == 0 else i == parts.lastIndex
            val left = if (rtl) size.width - offset - w else offset
            val path = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = left,
                        top = 0f,
                        right = left + w,
                        bottom = size.height,
                        topLeftCornerRadius = if (leftEnd) radius else inner,
                        bottomLeftCornerRadius = if (leftEnd) radius else inner,
                        topRightCornerRadius = if (rightEnd) radius else inner,
                        bottomRightCornerRadius = if (rightEnd) radius else inner,
                    ),
                )
            }
            drawPath(path, segment.color)
            offset += w + gap
        }
    }
}

// ---------------------------------------------------------------- shared frame

/**
 * Shared chart frame: Y gridlines + axis labels at the end edge, X labels, the scrub gesture and
 * the marker. X positions are fractions (0..1) of the time axis, mapped through a [PlotSpan] so
 * that RTL layouts mirror them; [drawData] draws the series into the plot rect with `span.xAt`.
 */
@Composable
private fun ChartCanvas(
    modifier: Modifier,
    height: Dp,
    yTicks: List<Double>,
    yFormatter: (Double) -> String,
    xLabels: List<Pair<Float, String>>,
    dotUnderLabelAt: Float?,
    invertY: Boolean = false,
    itemCount: Int,
    indexAtFraction: (Float) -> Int?,
    fractionOfIndex: (Int) -> Float,
    tooltipText: (Int) -> String,
    contentDescription: String?,
    onSelect: ((Int) -> Unit)? = null,
    drawData: DrawScope.(
        plot: Rect,
        span: PlotSpan,
        yToPx: (Double) -> Float,
        selected: Int?,
    ) -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = MaterialTheme.colorScheme
    val gridColor = colors.outlineVariant.copy(alpha = 0.5f)
    val labelColor = colors.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall.tabularNumbers().copy(color = labelColor)
    val tooltipStyle = MaterialTheme.typography.labelMedium.tabularNumbers().copy(
        color = colors.inverseOnSurface,
    )
    val tooltipColor = colors.inverseSurface
    val guideColor = colors.onSurfaceVariant
    val dotColor = SaltboardTheme.colors.seriesSteps

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val yLabelLayouts: List<TextLayoutResult> = remember(yTicks, labelStyle) {
        yTicks.map { measurer.measure(yFormatter(it), labelStyle) }
    }
    val xLabelLayouts: List<Pair<Float, TextLayoutResult>> = remember(xLabels, labelStyle) {
        xLabels.map { (f, text) -> f to measurer.measure(text, labelStyle) }
    }
    val labelHeight =
        remember(labelStyle) { measurer.measure("0", labelStyle).size.height.toFloat() }
    val gapPx = with(density) { 4.dp.toPx() }
    val dotSpacePx = with(density) { if (dotUnderLabelAt != null) 8.dp.toPx() else 0f }
    val axisWidth = (yLabelLayouts.maxOfOrNull { it.size.width } ?: 0) + gapPx
    val bottomArea = if (xLabelLayouts.isNotEmpty()) {
        labelHeight + gapPx + dotSpacePx
    } else {
        labelHeight /
            2
    }

    var selected by remember { mutableStateOf<Int?>(null) }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var hideJob by remember { mutableStateOf<Job?>(null) }
    val currentIndexAt by rememberUpdatedState(indexAtFraction)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val previousLabel = stringResource(R.string.chart_previous_point)
    val nextLabel = stringResource(R.string.chart_next_point)
    val current = selected?.takeIf { it < itemCount }
    val tooltipLayout = current?.let { measurer.measure(tooltipText(it), tooltipStyle) }

    fun select(xPx: Float, width: Int) {
        val fraction = PlotSpan.of(width.toFloat(), axisWidth, rtl).fractionAt(xPx)
        val index = currentIndexAt(fraction) ?: return
        hideJob?.cancel()
        if (index != selected) {
            selected = index
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            currentOnSelect?.invoke(index)
        }
    }

    /** TalkBack "Previous point" / "Next point": moves the marker and announces its tooltip. */
    fun step(delta: Int): Boolean {
        if (itemCount == 0) return false
        val index = (
            (
                selected ?: if (delta >
                    0
                ) {
                    -1
                } else {
                    itemCount
                }
                ) + delta
            ).coerceIn(0, itemCount - 1)
        hideJob?.cancel()
        selected = index
        currentOnSelect?.invoke(index)
        return true
    }

    fun scheduleHide() {
        hideJob?.cancel()
        hideJob = scope.launch {
            delay(2_000)
            selected = null
        }
    }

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
            )
            .then(
                if (itemCount > 0) {
                    Modifier.semantics {
                        current?.let { stateDescription = tooltipText(it) }
                        customActions = listOf(
                            CustomAccessibilityAction(previousLabel) { step(-1) },
                            CustomAccessibilityAction(nextLabel) { step(1) },
                        )
                    }
                } else {
                    Modifier
                },
            )
            .pointerInput(itemCount, axisWidth, rtl) {
                detectTapGestures(onTap = { offset ->
                    select(offset.x, size.width)
                    scheduleHide()
                })
            }
            .pointerInput(itemCount, axisWidth, rtl) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> select(offset.x, size.width) },
                    onDragEnd = { scheduleHide() },
                    onDragCancel = { scheduleHide() },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        select(change.position.x, size.width)
                    },
                )
            },
    ) {
        // The value axis sits at the end edge; time runs from the start edge (PlotSpan).
        val span = PlotSpan.of(size.width, axisWidth, rtl)
        val plot = Rect(
            left = span.left,
            top = labelHeight / 2,
            right = span.right,
            bottom = (size.height - bottomArea).coerceAtLeast(labelHeight),
        )
        val yMin = yTicks.firstOrNull() ?: 0.0
        val yMax = yTicks.lastOrNull()?.takeIf { it > yMin } ?: (yMin + 1.0)
        val yToPx: (Double) -> Float = if (invertY) {
            { v -> (plot.top + (v - yMin) / (yMax - yMin) * plot.height).toFloat() }
        } else {
            { v -> (plot.bottom - (v - yMin) / (yMax - yMin) * plot.height).toFloat() }
        }

        // Gridlines and Y labels at the end edge.
        val gridStroke = 1.dp.toPx()
        yTicks.forEachIndexed { i, tick ->
            val py = yToPx(tick)
            drawLine(
                gridColor,
                Offset(plot.left, py),
                Offset(plot.right, py),
                strokeWidth = gridStroke,
            )
            val layout = yLabelLayouts[i]
            val top = (py - layout.size.height / 2f).coerceIn(
                0f,
                (size.height - layout.size.height).coerceAtLeast(0f),
            )
            drawText(
                layout,
                topLeft = Offset(span.axisLabelX(layout.size.width.toFloat(), gapPx), top),
            )
        }

        // X labels (clamped inside the plot) and the highlight dot.
        xLabelLayouts.forEach { (f, layout) ->
            val cx = span.xAt(f)
            val maxLeft = (plot.right - layout.size.width).coerceAtLeast(plot.left)
            val left = (cx - layout.size.width / 2f).coerceIn(plot.left, maxLeft)
            drawText(layout, topLeft = Offset(left, plot.bottom + gapPx))
        }
        if (dotUnderLabelAt != null) {
            val cx = span.xAt(dotUnderLabelAt)
            drawCircle(
                dotColor,
                radius = 2.dp.toPx(),
                center = Offset(
                    cx,
                    plot.bottom + gapPx + labelHeight + 4.dp.toPx(),
                ),
            )
        }

        drawData(plot, span, yToPx, current)

        // Marker: 1 dp guide + tooltip at the top of the plot.
        if (current != null && tooltipLayout != null) {
            val cx = span.xAt(fractionOfIndex(current))
            drawLine(
                guideColor,
                Offset(cx, plot.top),
                Offset(cx, plot.bottom),
                strokeWidth = 1.dp.toPx(),
            )
            val padH = 8.dp.toPx()
            val padV = 4.dp.toPx()
            val w = tooltipLayout.size.width + padH * 2
            val h = tooltipLayout.size.height + padV * 2
            val left = (cx - w / 2).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
            drawRoundRect(
                tooltipColor,
                topLeft = Offset(left, 0f),
                size = Size(w, h),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            drawText(tooltipLayout, topLeft = Offset(left + padH, padV))
        }
    }
}

/**
 * Resolved styling of reference lines (goal/average): onSurfaceVariant, labelSmall. [chip] is the
 * card colour behind every label, so a label stays readable where it crosses a dark (selected) bar
 * or a line.
 */
private class RefLineStyle(
    val color: Color,
    val measurer: TextMeasurer,
    val textStyle: TextStyle,
    val chip: Color,
)

@Composable
private fun rememberRefLineStyle(): RefLineStyle {
    val measurer = rememberTextMeasurer()
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val textStyle = MaterialTheme.typography.labelSmall.copy(color = color)
    // SaltboardCard's container, slightly see-through so the bar under the label still reads as a bar.
    val chip = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = REF_LABEL_CHIP_ALPHA)
    return remember(measurer, color, textStyle, chip) {
        RefLineStyle(color, measurer, textStyle, chip)
    }
}

/** Opacity of the chip behind reference-line labels: high enough for 4.5:1 over any bar. */
private const val REF_LABEL_CHIP_ALPHA = 0.9f

/** Padding of the label chip (horizontal, vertical). */
private val REF_LABEL_PAD_H = 4.dp
private val REF_LABEL_PAD_V = 1.dp

/** Draws [lines], then their labels placed by [placeReferenceLabels] so that close lines' labels never overlap. */
private fun DrawScope.drawReferenceLines(
    lines: List<ChartReferenceLine>,
    plot: Rect,
    yToPx: (Double) -> Float,
    style: RefLineStyle,
) {
    if (lines.isEmpty()) return
    val ys = lines.map { yToPx(it.value) }
    lines.forEachIndexed { i, line ->
        drawLine(
            color = style.color,
            start = Offset(plot.left, ys[i]),
            end = Offset(plot.right, ys[i]),
            strokeWidth = 1.dp.toPx(),
            pathEffect = when {
                line.dotted -> PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))
                line.dashed -> PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                else -> null
            },
        )
    }
    val labeled = lines.indices.filter { lines[it].label != null }
    val layouts = labeled.map { style.measurer.measure(lines[it].label!!, style.textStyle) }
    val padH = REF_LABEL_PAD_H.toPx()
    val padV = REF_LABEL_PAD_V.toPx()
    // Labels sit on chips (the card colour), placed as a whole so chips never overlap either.
    val chips = layouts.map {
        Size(it.size.width + 2 * padH, it.size.height + 2 * padV)
    }
    val corners = placeReferenceLabels(
        lineYs = labeled.map { ys[it] },
        sizes = chips,
        bounds = Rect(plot.left, 0f, plot.right, plot.bottom),
        gap = 1.dp.toPx(),
        startAtRight = layoutDirection == LayoutDirection.Rtl,
    )
    layouts.forEachIndexed { i, layout ->
        drawRoundRect(
            color = style.chip,
            topLeft = corners[i],
            size = chips[i],
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        drawText(layout, topLeft = corners[i] + Offset(padH, padV))
    }
}

// ---------------------------------------------------------------- pure helpers (unit-tested)

/**
 * Top-left corners for reference-line labels of [sizes] on lines at [lineYs] (px, drawing order)
 * inside [bounds], so that no two labels overlap: each goes above its line at the start edge, else
 * below it at the start, else above or below at the end; the first free spot wins (all taken: above
 * at the start). The start is the left edge, or the right edge with [startAtRight] (RTL layouts).
 */
fun placeReferenceLabels(
    lineYs: List<Float>,
    sizes: List<Size>,
    bounds: Rect,
    gap: Float,
    startAtRight: Boolean = false,
): List<Offset> {
    val placed = mutableListOf<Rect>()
    return lineYs.mapIndexed { i, y ->
        val size = sizes[i]
        val above = (y - size.height - gap).coerceAtLeast(bounds.top)
        val below = y + gap
        val right = bounds.right - size.width
        val start = if (startAtRight) right else bounds.left
        val end = if (startAtRight) bounds.left else right
        val candidates = listOf(
            Offset(start, above),
            Offset(start, below),
            Offset(end, above),
            Offset(end, below),
        )
        val choice = candidates.firstOrNull { c ->
            val r = Rect(c, size)
            r.top >= bounds.top && r.bottom <= bounds.bottom && placed.none { it.overlaps(r) }
        } ?: candidates.first()
        placed += Rect(choice, size)
        choice
    }
}

/**
 * [count] evenly spaced "clean" axis values covering [dataMin]..[dataMax]. The step is a clean
 * multiple of a power of ten and the first value a multiple of that power (e.g. HR 44..139 ->
 * 40, 90, 140). With [includeZero] the first value is 0 (bars). Always returns [count] (>= 2)
 * values.
 */
fun niceTicks(
    dataMin: Double,
    dataMax: Double,
    count: Int = 3,
    includeZero: Boolean = false,
): List<Double> {
    val intervals = (count - 1).coerceAtLeast(1)
    var lo = if (includeZero) minOf(0.0, dataMin) else dataMin
    var hi = if (includeZero) maxOf(0.0, dataMax) else dataMax
    if (!lo.isFinite() || !hi.isFinite()) return (0..intervals).map { it.toDouble() }
    if (hi <= lo) {
        if (lo == 0.0) {
            hi = 1.0
        } else {
            val pad = maxOf(abs(lo) * 0.1, 1.0)
            lo = if (includeZero && dataMin >= 0) 0.0 else lo - pad
            hi += pad
        }
    }
    val rawStep = (hi - lo) / intervals
    val magnitude = 10.0.pow(floor(log10(rawStep)))
    val start = if (includeZero && lo >= 0) 0.0 else floor(lo / magnitude + 1e-9) * magnitude
    for (m in NICE_MULTIPLIERS) {
        val step = m * magnitude
        if (start + intervals * step >= hi - 1e-9 * step) {
            return (0..intervals).map { cleanDouble(start + it * step) }
        }
    }
    return (0..intervals).map { lo + it * rawStep }
}

private val NICE_MULTIPLIERS =
    listOf(1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0, 15.0, 20.0, 25.0, 30.0, 40.0, 50.0, 60.0, 80.0, 100.0)

/** Axis label: `8`, `2.5`, `6k`, `12.5k`. */
fun chartAxisNumber(value: Double): String =
    if (abs(value) >= 1_000) Format.thousands(trimNumber(value / 1000)) else trimNumber(value)

/** Tooltip value: integer with grouping, or 1 decimal for small fractional values. */
fun chartValueNumber(value: Double): String {
    val nf = NumberFormat.getNumberInstance(Format.locale())
    val isWhole = abs(value - value.roundToLong()) < 1e-6
    nf.maximumFractionDigits = if (isWhole || abs(value) >= 100) 0 else 1
    return nf.format(value)
}

/** [value] with at most one decimal and no grouping, in the locale's digits and separator. */
private fun trimNumber(value: Double): String {
    val rounded = (value * 10).roundToInt() / 10.0
    return NumberFormat.getNumberInstance(Format.locale()).apply {
        isGroupingUsed = false
        maximumFractionDigits = 1
    }.format(rounded)
}

private fun cleanDouble(v: Double): Double = (v * 1e6).roundToLong() / 1e6

private fun withUnit(value: String, unit: String): String =
    if (unit.isEmpty()) value else Bidi.isolate("$value $unit")
