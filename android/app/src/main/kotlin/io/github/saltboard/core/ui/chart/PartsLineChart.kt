// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.PartLines
import io.github.saltboard.core.ui.theme.SaltboardSizes
import kotlin.math.abs

/**
 * One of several recordings on one time axis: the part at [index] (from 0), which gives its line
 * style ([PartLines]), over [range], with [y] against [x] (axis units, ascending).
 */
@Immutable
data class ChartPart(
    val index: Int,
    val range: ClosedFloatingPointRange<Double>,
    val x: List<Double>,
    val y: List<Double>,
)

/** The time between two parts: where it is drawn, and how long it really was ([seconds]). */
@Immutable
data class ChartPause(val range: ClosedFloatingPointRange<Double>, val seconds: Double)

/**
 * Line chart of a heart rate in [parts] recorded one after the other: a line per part in its own
 * [color] and line style, never across a [pauses], which has a dotted base line with its
 * [pauseLabel] where that fits. The frame, the scrub marker and the TalkBack steps are those of
 * [SaltboardLineChart].
 *
 * @param length of the axis, which starts at 0.
 * @param gap points of a part further apart than this break its line (the watch was paused).
 * @param tooltip text of the marker for the point at an index of a part.
 */
@Composable
fun PartsLineChart(
    parts: List<ChartPart>,
    pauses: List<ChartPause>,
    length: Double,
    color: (Int) -> Color,
    xLabels: List<ChartLabel>,
    pauseLabel: (ChartPause) -> String,
    tooltip: (part: ChartPart, point: Int) -> String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    height: Dp = SaltboardSizes.chartOnDetail,
    gap: Double = 1.0,
) {
    val points = remember(parts) { parts.flatMap { part -> part.x.indices.map { part to it } } }
    val ticks = remember(parts) {
        val values = parts.flatMap { it.y }
        curveTicks(values.minOrNull() ?: 0.0, values.maxOrNull() ?: 1.0, CurveSpan.HeartRate)
    }
    val style = rememberRefLineStyle()
    val labels = remember(pauses, style) {
        pauses.map { style.measurer.measure(pauseLabel(it), style.textStyle) }
    }
    fun fraction(x: Double): Float = (x / length.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)

    ChartCanvas(
        modifier = modifier,
        height = height,
        yTicks = ticks,
        yFormatter = ::chartAxisNumber,
        xLabels = xLabels.map { AxisLabel(fraction(it.x), it.text) },
        dotUnderLabelAt = null,
        itemCount = points.size,
        indexAtFraction = { at ->
            points.indices.minByOrNull { i ->
                val (part, point) = points[i]
                abs(fraction(part.x[point]) - at)
            }
        },
        fractionOfIndex = { i -> points[i].let { (part, point) -> fraction(part.x[point]) } },
        tooltipText = { i -> points[i].let { (part, point) -> tooltip(part, point) } },
        contentDescription = contentDescription,
    ) { plot, span, yToPx, selected ->
        pauses.forEachIndexed { i, pause ->
            val (left, right) =
                span.between(fraction(pause.range.start), fraction(pause.range.endInclusive))
            drawPause(left, right, plot.bottom, style.color, labels[i])
        }
        parts.forEach { part ->
            val segments = lineSegments(
                points = part.x.indices.map {
                    Offset(span.xAt(fraction(part.x[it])), yToPx(part.y[it]))
                },
                breaks = part.x.indices.map { it == 0 || part.x[it] - part.x[it - 1] > gap },
                stepped = false,
            )
            val dashes = PartLines.intervals(part.index, LINE_WIDTH.toPx())
            drawLineSegments(segments, color(part.index), areaFill = true, plot, dashes)
        }
        selected?.let { points.getOrNull(it) }?.let { (part, point) ->
            val center = Offset(span.xAt(fraction(part.x[point])), yToPx(part.y[point]))
            drawCircle(color(part.index), radius = 3.5.dp.toPx(), center = center)
        }
    }
}

/** Width of a part's line, as in [SaltboardLineChart]. */
private val LINE_WIDTH = 2.dp

/** A dotted base line from [left] to [right] at [y], with [label] above it when it fits. */
private fun DrawScope.drawPause(
    left: Float,
    right: Float,
    y: Float,
    color: Color,
    label: TextLayoutResult,
) {
    val margin = 4.dp.toPx()
    if (right - left <= 2 * margin) return
    drawLine(
        color,
        Offset(left + margin, y),
        Offset(right - margin, y),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 5.dp.toPx())),
    )
    if (label.size.width > right - left) return
    val at = Offset(
        (left + right - label.size.width) / 2,
        y - label.size.height - margin,
    )
    drawText(label, topLeft = at)
}
