// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlin.math.abs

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

/**
 * A label on the X axis at data coordinate [x]. With [room] (X units), the stretch it names, it is
 * left out when its text is wider than that.
 */
@Immutable
data class ChartLabel(val x: Double, val text: String, val room: Double? = null)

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

/**
 * A value that holds over [xRange] (X units), such as the median of a year; [label] is written at
 * its line where the stretch is wide enough for it.
 */
@Immutable
data class ChartLevel(
    val xRange: ClosedFloatingPointRange<Double>,
    val value: Double,
    val label: String? = null,
)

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
 * @param levels values that each hold over a part of the X range (yearly medians), as solid 2.5 dp
 *   lines in [ChartInk.level] with an edge in [ChartInk.card] over the points, so they stand out
 *   from hundreds of them, with a small gap between neighbours.
 * @param lastDot marks the latest point with a dot in this colour (a day that still runs).
 * @param onSelect called with the point index when the user selects a point (tap, drag or TalkBack
 *   action).
 * @param yTicks fixed Y gridline values (ascending, e.g. clean pace steps); the values must lie
 *   inside them. Defaults to 3 clean values covering the data.
 * @param invertY draw the smallest value at the top (pace: faster is higher).
 * @param ink the colours of axis and levels, for a chart on a coloured card.
 * @param scrub false on a card that opens the metric: the chart takes no gestures.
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
    levels: List<ChartLevel> = emptyList(),
    lastDot: Color = Color.Unspecified,
    ink: ChartInk = chartInk(),
    scrub: Boolean = true,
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
    val measurer = rememberTextMeasurer()
    val levelStyle = MaterialTheme.typography.labelMedium.tabularNumbers()
        .copy(color = ink.level, fontWeight = FontWeight.Bold)
    val levelLabels = remember(levels, measurer, levelStyle) {
        levels.map { level -> level.label?.let { measurer.measure(it, levelStyle) } }
    }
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
            secondaryY.take(secondaryCount) + levels.map { it.value }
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
        xLabels = labels.filter { it.x in xMin..xMax }.map { label ->
            val room = label.room?.let { (it / (xMax - xMin)).toFloat() }
            AxisLabel(fraction(label.x), label.text, room)
        },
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
        ink = ink,
        scrub = scrub,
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
        // Hundreds of dots under the lines of their levels: smaller and lighter, so both read.
        val crowded = levels.isNotEmpty() && count * 4.dp.toPx() > plot.width
        if (showPoints) {
            for (i in 0 until count) {
                drawCircle(
                    if (crowded) lineColor.copy(alpha = CROWDED_DOT_ALPHA) else lineColor,
                    radius = if (crowded) 1.5.dp.toPx() else 2.dp.toPx(),
                    center = Offset(span.xAt(fraction(x[i])), yToPx(y[i])),
                )
            }
        }
        if (count >= 2) {
            // With [showPoints] a lone point already has its dot.
            val segments = lineSegments(
                points = (0 until count).map { Offset(span.xAt(fraction(x[it])), yToPx(y[it])) },
                breaks = (0 until count).map { i ->
                    i == 0 || (gapThreshold != null && x[i] - x[i - 1] > gapThreshold)
                },
                stepped = stepped,
            ).filter { it.size >= 2 || !showPoints }
            drawLineSegments(segments, lineColor, areaFill, plot)
        }
        levels.forEach { level ->
            val (left, right) = span.between(
                fraction(level.xRange.start),
                fraction(level.xRange.endInclusive),
            )
            drawLevel(left, right, yToPx(level.value), ink.level, edge = ink.card)
        }
        // After every line, so no neighbour's line crosses a label.
        levels.forEachIndexed { i, level ->
            val label = levelLabels[i] ?: return@forEachIndexed
            val (left, right) = span.between(
                fraction(level.xRange.start),
                fraction(level.xRange.endInclusive),
            )
            val line = Triple(left, right, yToPx(level.value))
            drawLevelLabel(label, line, floor = plot.bottom, edge = ink.card)
        }
        if ((band != null || lastDot.isSpecified) && count > 0) {
            drawLatestDot(
                lastDot.takeOrElse { bandColors.dot },
                Offset(span.xAt(fraction(x[count - 1])), yToPx(y[count - 1])),
            )
        }
        if (selected != null && selected < count) {
            val center = Offset(span.xAt(fraction(x[selected])), yToPx(y[selected]))
            drawCircle(ink.card, radius = 5.dp.toPx(), center = center)
            drawCircle(lineColor, radius = 3.5.dp.toPx(), center = center)
        }
    }
}

/** Opacity of the dots of [SaltboardLineChart] when they are many: still 3:1 on a card. */
private const val CROWDED_DOT_ALPHA = 0.8f

/**
 * The [label] of a level that is drawn along [line] (its left end, its right end and its height),
 * in the middle under it, or over it where the bottom of the plot ([floor]) is too near, with an
 * [edge] in the card's colour over the points behind it; left out where it is wider than the line.
 */
private fun DrawScope.drawLevelLabel(
    label: TextLayoutResult,
    line: Triple<Float, Float, Float>,
    floor: Float,
    edge: Color,
) {
    val (left, right, y) = line
    if (label.size.width > right - left) return
    val gap = 4.dp.toPx()
    val below = y + gap
    val top = if (below + label.size.height <= floor) below else y - gap - label.size.height
    val at = Offset((left + right - label.size.width) / 2, top)
    drawText(label, edge, at, drawStyle = Stroke(4.dp.toPx(), join = StrokeJoin.Round))
    // Named, as the paint of a measured text keeps the last style: the digits would be outlined, too.
    drawText(label, topLeft = at, drawStyle = Fill)
}

/** One [ChartLevel] from [left] to [right] at [y]: a line in [color] with an [edge] around it. */
private fun DrawScope.drawLevel(left: Float, right: Float, y: Float, color: Color, edge: Color) {
    // 1 dp off each end, so the lines of two neighbours stay apart at the same height.
    val start = Offset(left + 1.dp.toPx(), y)
    val end = Offset(maxOf(start.x, right - 1.dp.toPx()), y)
    drawLine(edge, start, end, strokeWidth = 5.dp.toPx())
    drawLine(color, start, end, strokeWidth = 2.5.dp.toPx())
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
 * [drawAreaFill] under the line; [dashes] (px) make it a dashed one.
 */
internal fun DrawScope.drawLineSegments(
    segments: List<List<Offset>>,
    color: Color,
    areaFill: Boolean,
    plot: Rect,
    dashes: FloatArray? = null,
) {
    if (areaFill) drawAreaFill(segments, color, plot)
    val stroke = Stroke(
        width = 2.dp.toPx(),
        cap = StrokeCap.Round,
        join = StrokeJoin.Round,
        pathEffect = dashes?.let { PathEffect.dashPathEffect(it) },
    )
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
