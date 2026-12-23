// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.tabularNumbers

/** A level at a time of the day, in hours since midnight (0 to 24). */
@Immutable
data class DayPoint(val hours: Double, val level: Double)

/** A point of a [DayCurve] with its value written over it. */
@Immutable
data class DayMark(val point: DayPoint, val text: String)

/** The colours of a [DayCurve]. */
@Immutable
data class DayCurveColors(val line: Color, val fill: Color, val ink: Color)

/**
 * The course of a level over one day as the crest of a filled shape: midnight to midnight across the
 * whole width, a dot at the last point and a dotted line for the rest of the day. No axis and no
 * gestures: the number stands over it, and the metric's detail has the full chart. Drawn from paths
 * that are built once per size. Give it a height; the card says in words what it shows.
 *
 * @param points ascending in time, at least two.
 * @param marks values written over their points (the highest, the lowest); one that would run into
 *   an earlier one or into the last dot is left out.
 */
@Composable
fun DayCurve(
    points: List<DayPoint>,
    marks: List<DayMark>,
    colors: DayCurveColors,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelMedium.tabularNumbers().copy(color = colors.ink)
    Spacer(
        modifier.fillMaxWidth().drawWithCache {
            // One point is no curve, and an area narrower than the dot has no room for one.
            if (points.size < 2 || size.minDimension < 4 * DOT_RADIUS.toPx()) {
                return@drawWithCache onDrawBehind {}
            }
            val texts = marks.map { it.point to measurer.measure(it.text, style) }
            val top = (texts.maxOfOrNull { it.second.size.height } ?: 0) + 4.dp.toPx()
            val plot = DayPlot(this, points, top)
            val line = plot.line()
            val area = plot.area()
            val rest = plot.restOfDay()
            val placed = plot.place(texts)
            val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            val dots = Stroke(
                2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 6.dp.toPx())),
            )
            onDrawBehind {
                drawPath(area, colors.fill)
                drawPath(line, colors.line, style = stroke)
                rest?.let { drawPath(it, colors.line, style = dots) }
                placed.forEach { (at, text) -> drawText(text, topLeft = at) }
                drawCircle(colors.ink, DOT_RADIUS.toPx(), plot.last)
            }
        },
    )
}

/** Where the points of a [DayCurve] lie in the area of [scope], under [top] px for the marks. */
private class DayPlot(scope: CacheDrawScope, points: List<DayPoint>, private val top: Float) {
    private val size: Size = scope.size
    private val rtl = scope.layoutDirection == LayoutDirection.Rtl
    private val span = PlotSpan(0f, size.width, rtl)
    private val dot = with(scope) { DOT_RADIUS.toPx() }
    private val edge = with(scope) { 4.dp.toPx() }
    private val low = points.minOf { it.level }

    /** A day without ups and downs is a flat line, not a mountain of one point. */
    private val range = maxOf(points.maxOf { it.level } - low, MIN_RANGE)
    private val offsets = points.map(::at)
    val last: Offset = offsets.last()

    private fun at(point: DayPoint): Offset {
        val bottom = size.height - dot - edge
        val share = ((point.level - low) / range).toFloat()
        // The dot stays whole at both ends of the day.
        val x = span.xAt((point.hours / HOURS).toFloat())
        return Offset(x.coerceIn(dot, size.width - dot), bottom - share * (bottom - top))
    }

    /**
     * Level at every point and level between two equal ones, so the curve never shows a value above
     * or below the ones it is drawn from, however far apart they are.
     */
    fun line(): Path = Path().apply {
        moveTo(offsets.first().x, offsets.first().y)
        offsets.zipWithNext { a, b ->
            val middle = (a.x + b.x) / 2
            cubicTo(middle, a.y, middle, b.y, b.x, b.y)
        }
    }

    fun area(): Path = line().apply {
        lineTo(last.x, size.height)
        lineTo(offsets.first().x, size.height)
        close()
    }

    /** The hours still to come, along the bottom; null when the day is over. */
    fun restOfDay(): Path? {
        val y = size.height - edge / 2
        val from = if (rtl) last.x - 2 * edge else last.x + 2 * edge
        val to = if (rtl) edge else size.width - edge
        if (if (rtl) from <= to else from >= to) return null
        return Path().apply {
            moveTo(from, y)
            lineTo(to, y)
        }
    }

    fun place(texts: List<Pair<DayPoint, TextLayoutResult>>): List<Pair<Offset, TextLayoutResult>> {
        val taken = mutableListOf(Rect(last, 2 * dot))
        return texts.mapNotNull { (point, text) ->
            val (width, height) = text.size.width.toFloat() to text.size.height.toFloat()
            val anchor = at(point)
            val x = (anchor.x - width / 2).coerceIn(edge, maxOf(edge, size.width - edge - width))
            val y = (anchor.y - height - edge / 2).coerceAtLeast(0f)
            val box = Rect(Offset(x, y), Size(width, height))
            if (taken.any { it.overlaps(box) }) return@mapNotNull null
            taken += box
            Offset(x, y) to text
        }
    }
}

private val DOT_RADIUS = 4.5.dp

/** Hours in a day. */
private const val HOURS = 24.0

/** The smallest span of levels that fills the height of a [DayCurve]. */
private const val MIN_RANGE = 10.0
