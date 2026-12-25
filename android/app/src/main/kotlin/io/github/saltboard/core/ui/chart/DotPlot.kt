// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.haptics.perform
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlin.math.floor
import kotlin.math.roundToInt

/*
 * One dot per value on a line from low to high; equal and close values stand on each other. For a
 * small group in which one member is named (docs/ux-me.md section 6).
 */

/** The colours of a [DotPlot]: the [dots], and what names one of them, its [mark] and label. */
data class DotPlotColors(val dots: Color, val mark: Color)

/** The [values] of a [DotPlot] between the ends of [range]; the one at [marked] is named. */
data class DotPlotData(
    val values: List<Double>,
    val range: ClosedFloatingPointRange<Double>,
    val marked: Int,
)

/**
 * The values of [data] as dots from low to high, given in time order. The marked one has a shape of
 * its own; dots below it are filled, the others rings. The dot at [selected] has a line up to its
 * text of [labels], one per value.
 *
 * A dot is far smaller than a finger, so the whole plot is the tap target: a tap or a drag selects
 * the nearest dot ([onSelect]), and the left and right arrow keys step through the values in time
 * order. The plot keeps its height for any values. TalkBack's actions belong to the card, which
 * reads the plot in words.
 */
@Composable
fun DotPlot(
    data: DotPlotData,
    selected: Int,
    labels: List<String>,
    colors: DotPlotColors,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val style = MaterialTheme.typography.labelLarge.tabularNumbers()
        .copy(color = colors.mark, textAlign = TextAlign.Center)
    val measurer = rememberTextMeasurer()
    val shape = saltboardShape(SaltboardShape.Sunny)
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(selected)
    val select by rememberUpdatedState(onSelect)
    var focused by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth.toFloat()
        val texts: List<TextLayoutResult> = remember(labels, style, density, width) {
            val room = Constraints(maxWidth = width.toInt())
            labels.map { measurer.measure(it, style, constraints = room) }
        }
        val labelHeight = with(density) { texts.maxOf { it.size.height }.toDp() }
        val dots = remember(data, width, density, rtl) {
            with(density) {
                dotCentres(
                    dotGrid(data, width, STACK_HEIGHT.toPx(), MAX_PITCH.toPx()),
                    PlotSpan(0f, width, rtl),
                )
            }
        }
        val plotTop = with(density) { (labelHeight + STEM).toPx() }

        fun selectAt(at: Offset) {
            val index = dots.nearest(at - Offset(0f, plotTop)) ?: return
            if (index == current) return
            haptics.perform(SaltboardHaptic.Choice)
            select(index)
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(labelHeight + STEM + STACK_HEIGHT + AXIS)
                .stepKeys(rtl) { delta ->
                    val next = current + delta
                    (next in data.values.indices).also { if (it) select(next) }
                }
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .pointerInput(dots) { detectTapGestures(onTap = ::selectAt) }
                .pointerInput(dots) {
                    androidx.compose.foundation.gestures.detectDragGestures(onDragStart = ::selectAt) { change, _ ->
                        change.consume()
                        selectAt(change.position)
                    }
                },
        ) {
            // The arrow keys act here now.
            if (focused) drawRect(colors.mark, style = Stroke(2.dp.toPx()))
            val axisY = size.height - AXIS.toPx() / 2
            drawLine(
                colors.dots,
                Offset(0f, axisY),
                Offset(size.width, axisY),
                strokeWidth = 1.dp.toPx(),
            )
            drawLabel(texts[selected], dots, selected, plotTop, colors.mark)
            translate(top = plotTop) { drawDots(data, dots, selected, shape, colors) }
        }
    }
}

/** The left and right arrow keys as steps back and forward in time, following the reading order. */
private fun Modifier.stepKeys(rtl: Boolean, step: (Int) -> Boolean): Modifier {
    val earlier = if (rtl) Key.DirectionRight else Key.DirectionLeft
    val later = if (rtl) Key.DirectionLeft else Key.DirectionRight
    return onKeyEvent { event ->
        when {
            event.type != KeyEventType.KeyDown -> false
            event.key == earlier -> step(-1)
            event.key == later -> step(1)
            else -> false
        }
    }
}

/** The marked dot in its [shape], the lower ones filled, the others as rings. */
private fun DrawScope.drawDots(
    data: DotPlotData,
    dots: DotCentres,
    selected: Int,
    shape: Shape,
    colors: DotPlotColors,
) {
    val radius = dots.pitch / 2 * DOT_SHARE
    val ring = minOf(1.5.dp.toPx(), radius / 2)
    val marked = data.values[data.marked]
    dots.centres.forEachIndexed { i, centre ->
        if (i == data.marked) {
            val side = Size(dots.pitch, dots.pitch)
            val outline = shape.createOutline(side, layoutDirection, this)
            translate(centre.x - side.width / 2, centre.y - side.height / 2) {
                drawOutline(outline, colors.mark)
            }
        } else if (data.values[i] < marked) {
            drawCircle(colors.dots, radius, centre)
        } else {
            drawCircle(colors.dots, radius - ring / 2, centre, style = Stroke(ring))
        }
        if (i == selected && i != data.marked) {
            drawCircle(colors.mark, radius, centre, style = Stroke(2 * ring))
        }
    }
}

/** The [text] over its dot, inside the plot, and a line from it down to the dot's stack. */
private fun DrawScope.drawLabel(
    text: TextLayoutResult,
    dots: DotCentres,
    selected: Int,
    plotTop: Float,
    color: Color,
) {
    val x = dots.centres[selected].x
    val width = text.size.width.toFloat()
    val left = (x - width / 2).coerceIn(0f, (size.width - width).coerceAtLeast(0f))
    drawText(text, topLeft = Offset(left, plotTop - STEM.toPx() - text.size.height))
    val stackTop = dots.centres.filter { it.x == x }.minOf { it.y } - dots.pitch / 2
    drawLine(
        color,
        Offset(x, plotTop - STEM.toPx()),
        Offset(x, plotTop + stackTop),
        strokeWidth = 1.5.dp.toPx(),
    )
}

// ---------------------------------------------------------------- pure helpers (unit-tested)

/** The place of a dot: its [column] from the low end and its [row] from the axis up. */
internal data class DotCell(val column: Int, val row: Int)

/** The [cells] of the values on a grid of [columns], each [pitch] px wide and high. */
internal data class DotGrid(
    val pitch: Float,
    val columns: Int,
    val cells: List<DotCell>,
    val width: Float,
    val height: Float,
)

/**
 * The largest grid of squares up to [maxPitch] px in [width] × [height] px in which no stack of
 * [data] is higher than the plot, so two dots never touch: a smaller dot also makes narrower
 * columns. The marked one lies on top of its stack, where its line can reach it.
 */
internal fun dotGrid(data: DotPlotData, width: Float, height: Float, maxPitch: Float): DotGrid {
    val (values, range, marked) = data
    // All dots on one stack: they always fit then.
    val smallest = minOf(maxPitch, height / values.size)
    var pitch = maxPitch
    while (true) {
        val columns = floor(width / pitch).toInt().coerceAtLeast(1)
        val span = (range.endInclusive - range.start).takeIf { it > 0 } ?: 1.0
        val inColumn = values.map { value ->
            (((value - range.start) / span).coerceIn(0.0, 1.0) * (columns - 1)).roundToInt()
        }
        val highest = inColumn.groupingBy { it }.eachCount().values.max()
        if (highest * pitch <= height || pitch <= smallest) {
            val order = values.indices.sortedWith(compareBy({ it == marked }, { values[it] }))
            val filled = IntArray(columns)
            val cells = arrayOfNulls<DotCell>(values.size)
            order.forEach { i ->
                val column = inColumn[i]
                cells[i] = DotCell(column, filled[column]++)
            }
            return DotGrid(pitch, columns, cells.map { checkNotNull(it) }, width, height)
        }
        pitch = maxOf(smallest, pitch * PITCH_STEP)
    }
}

/** The [centres] of the dots, px from the top left corner of the plot. */
internal data class DotCentres(val pitch: Float, val centres: List<Offset>) {
    /** The dot nearest to [at], however far away it is. */
    fun nearest(at: Offset): Int? =
        centres.indices.minByOrNull { (centres[it] - at).getDistanceSquared() }
}

/** The dots of [grid] with the lowest value at the start edge of [span]. */
internal fun dotCentres(grid: DotGrid, span: PlotSpan): DotCentres {
    val half = grid.pitch / 2
    val between = (grid.width - grid.pitch) / (grid.columns - 1).coerceAtLeast(1)
    return DotCentres(
        grid.pitch,
        grid.cells.map { cell ->
            val x = span.xAt((half + cell.column * between) / grid.width)
            Offset(x, grid.height - half - cell.row * grid.pitch)
        },
    )
}

/** The part of its square that a dot fills; the rest keeps it apart from its neighbours. */
private const val DOT_SHARE = 0.84f

/** How much smaller the next grid is when the last one was too high. */
private const val PITCH_STEP = 0.95f

/** The largest square of a dot, and the room of the stacks: eight of them. */
private val MAX_PITCH = 13.dp
private val STACK_HEIGHT = 104.dp

/** Between the label and the plot, and the axis under it. */
private val STEM = 8.dp
private val AXIS = 4.dp
