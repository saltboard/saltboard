// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.RectRadii
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How a [DivergingBar] is painted (docs/ux-activity-extras.md 2.4). */
enum class DivergingBarStyle {
    /** The fastest bar (whole scope) or the selected bar (lap scope): the series color at 100%. */
    Strong,

    /** Other bars in the whole scope: 55%. */
    Muted,

    /** Other bars while one is selected: 28%. */
    Faint,

    /** Warm-up, recovery, cool-down: `outlineVariant`. */
    Grey,

    /** A stub lap (under half the median distance): a dashed outline, clipped to the span. */
    Stub,

    /** A pool rest: a 2 dp tick on the zero line, without width. */
    Tick,
}

/**
 * One bar: [weight] is its share of the width (distance or time); [value] is how far above
 * (positive = better, e.g. faster) or below the zero line it is, in the chart unit; null = no bar.
 * [number] is printed under the bar when it is at least 12 dp wide; [directLabel] (e.g. "★ 7:41")
 * sits at its tip; [tooltip] shows while scrubbing.
 */
@Immutable
data class DivergingBar(
    val weight: Double,
    val value: Double?,
    val style: DivergingBarStyle,
    val number: String? = null,
    val directLabel: String? = null,
    val tooltip: String? = null,
)

/** Faint background area behind the bars: points with x and y in 0..1 (y = 1 at the top). */
@Immutable
data class ChartBackdrop(val x: List<Float>, val y: List<Float>)

/**
 * Bars that grow up and down from a centred zero line (the average), with three gridlines: +[span],
 * zero, -[span] (design.md 5). Bar width follows [DivergingBar.weight]; a bar that leaves the span
 * ends in a point at its edge. Labels: [upLabel] and [downLabel] at the top and bottom start
 * corners, clear of the direct labels ([directionWordX]), [topAxis]/[zeroAxis]/[bottomAxis] at the
 * end edge; in RTL the bars run right → left ([PlotSpan]).
 *
 * A tap shows a bar's tooltip for a moment, a horizontal drag scrubs with it; each newly marked bar
 * ticks. [description] is the TalkBack summary; its actions step through the tooltips
 * ([chartSteps]).
 */
@Composable
fun SaltboardDivergingBarChart(
    bars: List<DivergingBar>,
    span: Double,
    color: Color,
    upLabel: String,
    downLabel: String,
    topAxis: String,
    zeroAxis: String,
    bottomAxis: String,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = 170.dp,
    backdrop: ChartBackdrop? = null,
) {
    val measurer = rememberTextMeasurer()
    val haptics = LocalHapticFeedback.current
    val label = MaterialTheme.typography.labelSmall.tabularNumbers()
    val onVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val outlineVariant = MaterialTheme.colorScheme.outlineVariant
    val grid = outlineVariant.copy(alpha = SaltboardTheme.lines.grid)
    val onSurface = MaterialTheme.colorScheme.onSurface
    val inverseSurface = MaterialTheme.colorScheme.inverseSurface
    val inverseOn = MaterialTheme.colorScheme.inverseOnSurface
    val currentBars by rememberUpdatedState(bars)
    var scrub by remember { mutableStateOf<Int?>(null) }
    val scope = rememberCoroutineScope()
    var hide by remember { mutableStateOf<Job?>(null) }
    // Bar geometry of the last draw, used to hit-test taps and drags.
    val hits = remember { mutableListOf<ClosedFloatingPointRange<Float>>() }
    val corners = SaltboardTheme.corners
    fun hit(x: Float): Int? = hits.indexOfFirst { x in it }.takeIf {
        it >= 0 &&
            currentBars[it].style != DivergingBarStyle.Tick
    }

    fun mark(index: Int?) {
        if (index != null && index != scrub) haptics.perform(SaltboardHaptic.Choice)
        scrub = index
    }

    // What a step can stop at: a rest and a lap without a value have no tooltip to read.
    val stops = remember(bars) {
        bars.indices.filter { bars[it].style != DivergingBarStyle.Tick && bars[it].tooltip != null }
    }

    /** The marker stays until the next step or tap. */
    fun step(stop: Int) {
        hide?.cancel()
        scrub = stops[stop]
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics { contentDescription = description }
            .chartSteps(
                count = stops.size,
                current = scrub?.let(stops::indexOf)?.takeIf { it >= 0 },
                text = { bars[stops[it]].tooltip.orEmpty() },
                onStep = ::step,
            )
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    mark(hit(offset.x))
                    hide?.cancel()
                    hide = scope.launch {
                        delay(TAP_TOOLTIP_MILLIS)
                        scrub = null
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        hide?.cancel()
                        mark(hit(it.x))
                    },
                    onDragEnd = { scrub = null },
                    onDragCancel = { scrub = null },
                ) { change, _ ->
                    hit(change.position.x)?.let(::mark)
                }
            },
    ) {
        val corner = 4.dp.toPx()
        val gap = 2.dp.toPx()
        val axisTexts = listOf(topAxis, zeroAxis, bottomAxis)
            .map { measurer.measure(it, label.copy(color = onVariant)) }
        val axisGap = 4.dp.toPx()
        // Both grow with the font, so the numbers of the axis are never cut.
        val axisWidth = maxOf(44.dp.toPx(), axisTexts.maxOf { it.size.width } + 2 * axisGap)
        val labelBand = maxOf(18.dp.toPx(), axisTexts.first().size.height.toFloat())
        // Laps run from the start edge (right in RTL); the value axis sits at the end edge.
        val xSpan = PlotSpan.of(size.width, axisWidth, layoutDirection == LayoutDirection.Rtl)
        val plot = Rect(xSpan.left, labelBand, xSpan.right, size.height - labelBand)
        val zeroY = plot.center.y
        val half = plot.height / 2f
        fun y(value: Double): Float = zeroY - (value.coerceIn(-span, span) / span * half).toFloat()

        // Backdrop (elevation profile), faint.
        backdrop?.takeIf { it.x.size >= 2 }?.let { b ->
            val path = Path().apply {
                moveTo(xSpan.xAt(b.x.first()), plot.bottom)
                b.x.indices.forEach { i ->
                    lineTo(
                        xSpan.xAt(b.x[i]),
                        plot.bottom - b.y[i] * plot.height,
                    )
                }
                lineTo(xSpan.xAt(b.x.last()), plot.bottom)
                close()
            }
            drawPath(path, onVariant.copy(alpha = 0.10f))
        }

        // Gridlines: +span and -span faint, the average dashed.
        drawLine(
            grid,
            Offset(plot.left, plot.top),
            Offset(plot.right, plot.top),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            grid,
            Offset(plot.left, plot.bottom),
            Offset(plot.right, plot.bottom),
            strokeWidth = 1.dp.toPx(),
        )

        // Bars.
        val widthBars = bars.count { it.weight > 0.0 }
        val total = bars.sumOf { it.weight.coerceAtLeast(0.0) }
        val usable = (plot.width - gap * (widthBars - 1).coerceAtLeast(0)).coerceAtLeast(1f)
        hits.clear()
        val directLabels = mutableListOf<Rect>()
        // Distance from the start edge; each bar's left px comes from xSpan.
        var offset = 0f
        bars.forEachIndexed { index, bar ->
            val w = if (total >
                0.0
            ) {
                (bar.weight.coerceAtLeast(0.0) / total * usable).toFloat()
            } else {
                0f
            }
            val x = if (xSpan.rtl) xSpan.right - offset - w else xSpan.left + offset
            hits += if (w > 0f) x..(x + w) else x..x
            val value = bar.value
            if (bar.style == DivergingBarStyle.Tick) {
                // Between the previous bar and the next one, on the start side of this slot.
                val tickX = if (xSpan.rtl) x + w + gap / 2 else x - gap / 2
                drawLine(
                    outlineVariant,
                    Offset(tickX, zeroY - 3.dp.toPx()),
                    Offset(tickX, zeroY + 3.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                )
            } else if (value != null && w > 0f) {
                val top = minOf(y(value), zeroY)
                val bottom = maxOf(y(value), zeroY)
                val up = value >= 0
                val rect = Rect(x, top, x + w, bottom.coerceAtLeast(top + 1f))
                val radius = minOf(corner, w / 2)
                val topRadius = if (up) radius else 0f
                val bottomRadius = if (up) 0f else radius
                val path = if (abs(value) > span + SPAN_TOLERANCE) {
                    pointedBar(rect, up, tip = minOf(6.dp.toPx(), rect.height))
                } else {
                    corners.roundRectPath(
                        rect,
                        RectRadii(topRadius, topRadius, bottomRadius, bottomRadius),
                    )
                }
                when (bar.style) {
                    DivergingBarStyle.Stub -> drawPath(
                        path,
                        color.copy(alpha = 0.8f),
                        style = Stroke(
                            width = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(
                                floatArrayOf(4.dp.toPx(), 3.dp.toPx()),
                            ),
                        ),
                    )

                    else -> drawPath(
                        path,
                        when (bar.style) {
                            DivergingBarStyle.Strong -> color
                            DivergingBarStyle.Muted -> color.copy(alpha = 0.55f)
                            DivergingBarStyle.Faint -> color.copy(alpha = 0.28f)
                            else -> outlineVariant
                        },
                    )
                }
                // Lap number on the other side of the zero line, when the bar is wide enough.
                if (bar.number != null && w >= 12.dp.toPx()) {
                    val layout = measurer.measure(bar.number, label.copy(color = onVariant))
                    val ty = if (up) {
                        zeroY + 2.dp.toPx()
                    } else {
                        zeroY - 2.dp.toPx() -
                            layout.size.height
                    }
                    drawText(layout, topLeft = Offset(x + (w - layout.size.width) / 2, ty))
                }
                bar.directLabel?.let { text ->
                    val layout = measurer.measure(text, label.copy(color = onSurface))
                    val ty = if (up) {
                        (top - layout.size.height).coerceAtLeast(0f)
                    } else {
                        (bottom).coerceAtMost(size.height - layout.size.height)
                    }
                    // Clear of the axis, whose numbers stand right beside the plot.
                    val clear = LABEL_GAP.toPx()
                    val from = plot.left + if (xSpan.rtl) clear else 0f
                    val to = plot.right - layout.size.width - if (xSpan.rtl) 0f else clear
                    val tx = (x + (w - layout.size.width) / 2).coerceIn(from, maxOf(from, to))
                    drawText(layout, topLeft = Offset(tx, ty))
                    directLabels += Rect(Offset(tx, ty), layout.size.toSize())
                }
            }
            if (w > 0f) offset += w + gap
        }

        // Zero line (the average) on top of the bars, dashed.
        drawLine(
            onVariant,
            Offset(plot.left, zeroY),
            Offset(plot.right, zeroY),
            strokeWidth = 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
        )

        // Labels: values at the end edge, direction words in the corners.
        axisTexts.zip(listOf(plot.top, zeroY, plot.bottom)).forEach { (layout, ly) ->
            val axisX = xSpan.axisLabelX(layout.size.width.toFloat(), axisGap)
            drawText(layout, topLeft = Offset(axisX, ly - layout.size.height / 2f))
        }
        listOf(upLabel to true, downLabel to false).forEach { (word, up) ->
            val layout = measurer.measure(word, label.copy(color = onVariant))
            val top = if (up) 0f else size.height - layout.size.height
            directionWordX(layout.size.toSize(), top, xSpan, directLabels, LABEL_GAP.toPx())
                ?.let { drawText(layout, topLeft = Offset(it, top)) }
        }

        // Scrub tooltip (design.md 5): a guide and an inverse-surface box above the plot.
        scrub?.let { index ->
            val range = hits.getOrNull(index) ?: return@let
            val cx = (range.start + range.endInclusive) / 2
            drawLine(
                onVariant,
                Offset(cx, plot.top),
                Offset(cx, plot.bottom),
                strokeWidth = 1.dp.toPx(),
            )
            val text = bars.getOrNull(index)?.tooltip ?: return@let
            val layout = measurer.measure(text, label.copy(color = inverseOn))
            val padH = 6.dp.toPx()
            val padV = 3.dp.toPx()
            val boxW = layout.size.width + 2 * padH
            val left = (cx - boxW / 2).coerceIn(0f, (size.width - boxW).coerceAtLeast(0f))
            corners.fillRoundRect(
                this,
                inverseSurface,
                topLeft = Offset(left, 0f),
                size = Size(boxW, layout.size.height + 2 * padV),
                radius = 4.dp.toPx(),
            )
            drawText(layout, topLeft = Offset(left + padH, padV))
        }
    }
}

/**
 * The left x of a direction word of [size] at the height [top] that keeps [gap] px from the direct
 * [labels] of the bars: in the start corner, else in the end corner, as far from the value axis;
 * null where neither has room, as a word under a label reads as neither.
 */
private fun directionWordX(
    size: Size,
    top: Float,
    span: PlotSpan,
    labels: List<Rect>,
    gap: Float,
): Float? {
    fun isFree(x: Float) = labels.none { it.inflate(gap).overlaps(Rect(Offset(x, top), size)) }
    val start = span.startLabelX(size.width)
    val end = if (span.rtl) span.left + gap else span.right - gap - size.width
    return start.takeIf(::isFree)
        ?: end.takeIf { it >= span.left && it + size.width <= span.right && isFree(it) }
}

/** [rect] with a point of [tip] px at its far end: the value lies beyond the axis. */
private fun pointedBar(rect: Rect, up: Boolean, tip: Float): Path = Path().apply {
    val base = if (up) rect.bottom else rect.top
    val end = if (up) rect.top else rect.bottom
    val shoulder = if (up) end + tip else end - tip
    moveTo(rect.left, base)
    lineTo(rect.left, shoulder)
    lineTo(rect.center.x, end)
    lineTo(rect.right, shoulder)
    lineTo(rect.right, base)
    close()
}

/** A value this close to the span still lies on it. */
internal const val SPAN_TOLERANCE = 1e-6

/** Between a bar's direct label and the direction words or the numbers of the axis. */
private val LABEL_GAP = 8.dp

/** How long the tooltip of a tapped bar stays. */
private const val TAP_TOOLTIP_MILLIS = 2_000L
