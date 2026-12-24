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
import androidx.compose.runtime.ReadOnlyComposable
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
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import io.github.saltboard.core.ui.theme.CardTone
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------------------------------------------------------------- shared frame

/**
 * Shared chart frame: Y gridlines + axis labels at the end edge, X labels, the scrub gesture and
 * the marker. X positions are fractions (0..1) of the time axis, mapped through a [PlotSpan] so
 * that RTL layouts mirror them; [drawData] draws the series into the plot rect with `span.xAt`.
 *
 * @param ink the colours of the axis, for the card the chart lies on.
 * @param scrub false for a picture of the data on a card that opens the metric: no gestures and no
 *   TalkBack actions, so the tap goes to the card.
 */
@Composable
internal fun ChartCanvas(
    modifier: Modifier,
    height: Dp,
    yTicks: List<Double>,
    yFormatter: (Double) -> String,
    xLabels: List<AxisLabel>,
    dotUnderLabelAt: Float?,
    invertY: Boolean = false,
    itemCount: Int,
    indexAtFraction: (Float) -> Int?,
    fractionOfIndex: (Int) -> Float,
    tooltipText: (Int) -> String,
    contentDescription: String?,
    onSelect: ((Int) -> Unit)? = null,
    ink: ChartInk = chartInk(),
    scrub: Boolean = true,
    drawData: DrawScope.(
        plot: Rect,
        span: PlotSpan,
        yToPx: (Double) -> Float,
        selected: Int?,
    ) -> Unit,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = MaterialTheme.colorScheme
    val labelStyle = MaterialTheme.typography.labelSmall.tabularNumbers().copy(color = ink.label)
    val tooltipStyle = MaterialTheme.typography.labelMedium.tabularNumbers().copy(
        color = colors.inverseOnSurface,
    )
    val tooltipColor = colors.inverseSurface
    val corners = SaltboardTheme.corners
    val guideColor = colors.onSurfaceVariant
    val dotColor = SaltboardTheme.colors.seriesSteps

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val yLabelLayouts: List<TextLayoutResult> = remember(yTicks, labelStyle) {
        yTicks.map { measurer.measure(yFormatter(it), labelStyle) }
    }
    val xLabelLayouts: List<Pair<AxisLabel, TextLayoutResult>> = remember(xLabels, labelStyle) {
        xLabels.map { it to measurer.measure(it.text, labelStyle) }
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

    val scrubbing = Modifier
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
                if (scrub && itemCount > 0) {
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
            .then(if (scrub) scrubbing else Modifier),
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
                ink.grid,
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

        // X labels (clamped inside the plot, thinned out to fit) and the highlight dot.
        drawXLabels(xLabelLayouts, span, top = plot.bottom + gapPx, gap = gapPx)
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
            corners.fillRoundRect(
                this,
                tooltipColor,
                topLeft = Offset(left, 0f),
                size = Size(w, h),
                radius = 4.dp.toPx(),
            )
            drawText(tooltipLayout, topLeft = Offset(left + padH, padV))
        }
    }
}

/**
 * The colours of a chart's axis and levels on its card: the theme's on a neutral card
 * ([chartInk]), those of the card's own [CardTone] on a coloured one ([on]).
 *
 * @property level a value that holds over a stretch ([ChartLevel]), with its label.
 * @property card what lies behind the chart: the edge around a [level].
 */
@Immutable
data class ChartInk(val label: Color, val grid: Color, val level: Color, val card: Color) {
    companion object {
        /** On a card of [tone]. */
        fun on(tone: CardTone): ChartInk = ChartInk(
            label = tone.content,
            grid = tone.content.copy(alpha = GRID_ON_TONE_ALPHA),
            level = tone.content,
            card = tone.container,
        )

        private const val GRID_ON_TONE_ALPHA = 0.28f
    }
}

/** [ChartInk] of the current theme, for a neutral card. */
@Composable
@ReadOnlyComposable
fun chartInk(): ChartInk = MaterialTheme.colorScheme.let {
    ChartInk(
        label = it.onSurfaceVariant,
        grid = it.outlineVariant.copy(alpha = 0.5f),
        level = it.onSurface,
        card = it.surface,
    )
}

/**
 * Resolved styling of reference lines (goal/average): onSurfaceVariant, labelSmall. [chip] is the
 * card colour behind every label, so a label stays readable where it crosses a dark (selected) bar
 * or a line.
 */
internal class RefLineStyle(
    val color: Color,
    val measurer: TextMeasurer,
    val textStyle: TextStyle,
    val chip: Color,
    val corners: SaltboardCorners,
)

@Composable
internal fun rememberRefLineStyle(): RefLineStyle {
    val measurer = rememberTextMeasurer()
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val textStyle = MaterialTheme.typography.labelSmall.copy(color = color)
    // SaltboardCard's container, slightly see-through so the bar under the label still reads as a bar.
    val chip = SaltboardTheme.topics.neutral.container.copy(alpha = REF_LABEL_CHIP_ALPHA)
    val corners = SaltboardTheme.corners
    return remember(measurer, color, textStyle, chip, corners) {
        RefLineStyle(color, measurer, textStyle, chip, corners)
    }
}

/** Opacity of the chip behind reference-line labels: high enough for 4.5:1 over any bar. */
private const val REF_LABEL_CHIP_ALPHA = 0.9f

/** Padding of the label chip (horizontal, vertical). */
private val REF_LABEL_PAD_H = 4.dp

private val REF_LABEL_PAD_V = 1.dp

/** Draws [lines], then their labels placed by [placeReferenceLabels] so that close lines' labels never overlap. */
internal fun DrawScope.drawReferenceLines(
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
    val origins = placeReferenceLabels(
        lineYs = labeled.map { ys[it] },
        sizes = chips,
        bounds = Rect(plot.left, 0f, plot.right, plot.bottom),
        gap = 1.dp.toPx(),
        startAtRight = layoutDirection == LayoutDirection.Rtl,
    )
    layouts.forEachIndexed { i, layout ->
        style.corners.fillRoundRect(
            this,
            color = style.chip,
            topLeft = origins[i],
            size = chips[i],
            radius = 4.dp.toPx(),
        )
        drawText(layout, topLeft = origins[i] + Offset(padH, padV))
    }
}

/** Draws [labels] below the plot of [span] at [top], thinned out by [fittingLabels]. */
private fun DrawScope.drawXLabels(
    labels: List<Pair<AxisLabel, TextLayoutResult>>,
    span: PlotSpan,
    top: Float,
    gap: Float,
) {
    val placed = labels
        .filter { (label, layout) ->
            label.room == null || label.room * span.width >= layout.size.width
        }
        .map { (label, layout) ->
            val maxLeft = (span.right - layout.size.width).coerceAtLeast(span.left)
            val left = (span.xAt(label.at) - layout.size.width / 2f).coerceIn(span.left, maxLeft)
            layout to left..left + layout.size.width
        }
    fittingLabels(placed.map { it.second }, gap).forEach { i ->
        val (layout, box) = placed[i]
        drawText(layout, topLeft = Offset(box.start, top))
    }
}

/**
 * An X label [at] a fraction of the time axis. With [room], the part of the axis it names, it is
 * left out when its text is wider than that (a year of which the chart shows a few weeks).
 */
internal data class AxisLabel(val at: Float, val text: String, val room: Float? = null)

// ---------------------------------------------------------------- pure helpers (unit-tested)

/**
 * The indices of the axis labels to draw so that none overlap: every one, every second, every third
 * and so on, always with the last (newest) one. [boxes] are their left and right px in time order,
 * [gap] the least px between two.
 */
internal fun fittingLabels(boxes: List<ClosedFloatingPointRange<Float>>, gap: Float): List<Int> {
    fun every(step: Int) = boxes.indices.filter { (boxes.lastIndex - it) % step == 0 }
    fun apart(a: ClosedFloatingPointRange<Float>, b: ClosedFloatingPointRange<Float>) =
        a.endInclusive + gap <= b.start || b.endInclusive + gap <= a.start
    return (1..boxes.size).map(::every).firstOrNull { kept ->
        kept.zipWithNext().all { (i, j) -> apart(boxes[i], boxes[j]) }
    }.orEmpty()
}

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
