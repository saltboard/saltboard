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
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlin.math.abs
import kotlin.math.sqrt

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
 * The course of a level over one day as the crest of a filled shape: midnight to midnight across
 * the whole width, a dot at the last point and a dotted line for the rest of the day. No axis and
 * no gestures: the number stands over it, and the metric's detail has the full chart. Drawn from
 * paths that are built once per size. Give it a height; the card says in words what it shows.
 *
 * It lies along the bottom of a card with the theme's `large` corners. A day that runs up to the
 * end is drawn as much narrower as its line and dot need to stay clear of the round corner; the
 * fill still goes on to the card's edge.
 *
 * @param points ascending in time, at least two.
 * @param marks values written over their points (the highest, the lowest), clear of the line and
 *   within the text margin of the card; one that would run into an earlier one or into the last dot
 *   is left out.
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
    val corner = MaterialTheme.shapes.large.bottomEnd
    Spacer(
        modifier.fillMaxWidth().drawWithCache {
            // One point is no curve, and an area narrower than the dot has no room for one.
            if (points.size < 2 || size.minDimension < 4 * DOT_RADIUS.toPx()) {
                return@drawWithCache onDrawBehind {}
            }
            val texts = marks.map { it.point to measurer.measure(it.text, style) }
            val top = (texts.maxOfOrNull { it.second.size.height } ?: 0) + 4.dp.toPx()
            val plot = DayPlot(this, points, top, corner.toPx(size, this))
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

/**
 * Where the points of a [DayCurve] lie in the area of [scope], under [top] px for the marks, in a
 * card whose corners have a radius of [corner] px.
 */
private class DayPlot(
    scope: CacheDrawScope,
    points: List<DayPoint>,
    private val top: Float,
    private val corner: Float,
) {
    private val size: Size = scope.size
    private val rtl = scope.layoutDirection == LayoutDirection.Rtl
    private val dot = with(scope) { DOT_RADIUS.toPx() }
    private val edge = with(scope) { 4.dp.toPx() }
    private val gap = with(scope) { CORNER_GAP.toPx() }
    private val margin = with(scope) { SaltboardSpacing.s.toPx() }
    private val low = points.minOf { it.level }

    /** A day without ups and downs is a flat line, not a mountain of one point. */
    private val range = maxOf(points.maxOf { it.level } - low, MIN_RANGE)

    /** The width of 24 hours: all of it, or less for a point that would lie in the end corner. */
    private val dayWidth = points
        .minOf { (size.width - sideRoom(heightOf(it))).coerceAtLeast(dot) / shareOfDay(it) }
        .coerceAtMost(size.width)
    private val span = (if (rtl) size.width - dayWidth else 0f)
        .let { left -> PlotSpan(left, left + dayWidth, rtl) }
    private val offsets = points.map(::at)
    val last: Offset = offsets.last()

    private fun shareOfDay(point: DayPoint): Float = (point.hours / HOURS).toFloat()

    private fun heightOf(point: DayPoint): Float {
        val bottom = size.height - dot - edge
        return bottom - ((point.level - low) / range).toFloat() * (bottom - top)
    }

    private fun at(point: DayPoint): Offset {
        // The dot stays whole at both ends of the day.
        val x = span.xAt(shareOfDay(point)).coerceIn(dot, size.width - dot)
        return Offset(x, heightOf(point))
    }

    /**
     * How far from the card's side the middle of a dot at the height [y] is clear of its corner.
     */
    private fun sideRoom(y: Float): Float {
        val below = y - (size.height - corner)
        val reach = corner - dot - gap
        if (below <= 0f || reach <= 0f) return dot + gap
        return corner - sqrt((reach * reach - below * below).coerceAtLeast(0f))
    }

    /**
     * Level at every point and level between two equal ones, so the curve never shows a value above
     * or below the ones it is drawn from, however far apart they are.
     */
    fun line(): Path = Path().apply {
        moveTo(offsets.first().x, offsets.first().y)
        offsets.zipWithNext().forEach { (a, b) ->
            val middle = (a.x + b.x) / 2
            cubicTo(middle, a.y, middle, b.y, b.x, b.y)
        }
    }

    fun area(): Path = line().apply {
        val end = when {
            dayWidth == size.width -> last.x
            rtl -> 0f
            else -> size.width
        }
        lineTo(end, last.y)
        lineTo(end, size.height)
        lineTo(offsets.first().x, size.height)
        close()
    }

    /** The hours still to come, along the bottom; null when the day is over or nearly so. */
    fun restOfDay(): Path? {
        if (dayWidth < size.width) return null
        val y = size.height - edge / 2
        val from = if (rtl) last.x - 2 * edge else last.x + 2 * edge
        val to = if (rtl) edge else size.width - edge
        if (if (rtl) from <= to else from >= to) return null
        return Path().apply {
            moveTo(from, y)
            lineTo(to, y)
        }
    }

    /** The highest place (smallest y) of the line between [left] and [right]. */
    private fun crest(left: Float, right: Float): Float {
        // Between two points the line only rises or only falls: its top is at an end or a point.
        val from = offsets.minOf { it.x }
        val to = offsets.maxOf { it.x }
        val ends = listOf(left, right).map { it.coerceIn(from, to) }
        return minOf(
            ends.minOf(::heightAt),
            offsets.filter { it.x in left..right }.minOfOrNull { it.y } ?: size.height,
        )
    }

    /** The y of the line at [x]: the piece of [line] over it, halved until it is found. */
    private fun heightAt(x: Float): Float {
        val (a, b) = offsets.zipWithNext().first { (a, b) -> x in minOf(a.x, b.x)..maxOf(a.x, b.x) }
        var from = 0f
        var to = 1f
        repeat(HALVINGS) {
            val t = (from + to) / 2
            val s = 1 - t
            val share = 1.5f * s * t + t * t * t
            if (abs(share * (b.x - a.x)) < abs(x - a.x)) from = t else to = t
        }
        return a.y + (b.y - a.y) * from * from * (3 - 2 * from)
    }

    fun place(texts: List<Pair<DayPoint, TextLayoutResult>>): List<Pair<Offset, TextLayoutResult>> {
        val taken = mutableListOf(Rect(last, 2 * dot))
        return texts.mapNotNull { (point, text) ->
            val (width, height) = text.size.width.toFloat() to text.size.height.toFloat()
            val room = maxOf(margin, size.width - margin - width)
            val x = (at(point).x - width / 2).coerceIn(margin, room)
            val y = (crest(x, x + width) - height - edge / 2).coerceAtLeast(0f)
            val box = Rect(Offset(x, y), Size(width, height))
            if (taken.any { it.overlaps(box) }) return@mapNotNull null
            taken += box
            Offset(x, y) to text
        }
    }
}

private val DOT_RADIUS = 4.5.dp

/** Between the dot and the card's outline, which smooth corners draw up to 1 dp further in. */
private val CORNER_GAP = 2.dp

/** Steps to a place on the line within a thousandth of its piece. */
private const val HALVINGS = 10

/** Hours in a day. */
private const val HOURS = 24.0

/** The smallest span of levels that fills the height of a [DayCurve]. */
private const val MIN_RANGE = 10.0
