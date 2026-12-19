// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.tabularNumbers

/**
 * Measures the chart frame from the actual label sizes, so axes and the today dot grow with the font
 * scale instead of spilling out of the canvas.
 */
internal fun DrawScope.measuredFrame(
    measurer: TextMeasurer,
    style: TextStyle,
    tooltipStyle: TextStyle,
    ticks: List<Double>,
    formatTick: (Double) -> String,
    count: Int,
): Frame {
    val axisWidth =
        (ticks.maxOfOrNull { measurer.measure(formatTick(it), style).size.width } ?: 0) +
            6.dp.toPx()
    // Label + 2 dp gap + today dot (3 dp gap + 4 dp dot).
    val xAxisHeight = measurer.measure("0", style).size.height + 2.dp.toPx() + 7.dp.toPx()
    // Room for the tooltip above the plot: label + 2 x 4 dp padding + 2 dp gap.
    val top = measurer.measure("0", tooltipStyle).size.height + 10.dp.toPx()
    // The value axis at the end edge; time from the start edge (right in RTL, PlotSpan).
    val rtl = layoutDirection == LayoutDirection.Rtl
    return Frame(
        span = PlotSpan.of(size.width, axisWidth, rtl, minPlotWidth = size.width * 0.5f),
        top = top,
        bottom = (size.height - xAxisHeight).coerceAtLeast(top + 1f),
        min = ticks.first(),
        max = ticks.last(),
        count = count,
    )
}

/** Alpha of the day labels after today: present but clearly not yet (45 % `onSurfaceVariant`). */
private const val FUTURE_LABEL_ALPHA = 0.45f

/**
 * Text layouts the measurer keeps (default 8). The labels are measured inside the draw pass,
 * which runs on every frame of a tooltip drag; with up to 31 day labels in two styles plus the
 * ticks, a larger cache turns every re-measure into a lookup.
 */
internal const val LABEL_CACHE_SIZE = 96

/** Height of the baseline tick of a day Garmin counted as 0 (a known 0, not a missing day). */
internal val ZERO_TICK_HEIGHT = 2.dp

/** Plot frame: [span] (horizontal, mirrored in RTL), [top]/[bottom] px, Y scale [min]..[max]. */
internal class Frame(
    val span: PlotSpan,
    val top: Float,
    val bottom: Float,
    val min: Double,
    val max: Double,
    val count: Int,
) {
    val left: Float get() = span.left
    val right: Float get() = span.right
    val slot: Float get() = span.width / count.coerceAtLeast(1)
    fun x(index: Int): Float = span.xAt((index + 0.5f) / count.coerceAtLeast(1))
    fun y(value: Double): Float =
        (bottom - ((value - min) / (max - min)).toFloat() * (bottom - top))
}

@Composable
internal fun chartTextStyle(): TextStyle =
    MaterialTheme.typography.labelSmall.tabularNumbers().copy(
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

internal fun DrawScope.drawGridAndAxes(
    frame: Frame,
    ticks: List<Double>,
    formatTick: (Double) -> String,
    xLabels: List<String?>,
    highlightIndex: Int?,
    measurer: TextMeasurer,
    style: TextStyle,
    gridColor: Color,
    highlightColor: Color,
    futureFrom: Int? = null,
) {
    ticks.forEach { tick ->
        val y = frame.y(tick)
        drawLine(
            gridColor,
            Offset(frame.left, y),
            Offset(frame.right, y),
            strokeWidth = 1.dp.toPx(),
        )
        val layout = measurer.measure(formatTick(tick), style)
        val labelX = frame.span.axisLabelX(layout.size.width.toFloat(), 4.dp.toPx())
        drawText(layout, topLeft = Offset(labelX, y - layout.size.height / 2f))
    }
    // Days after today keep their label, faded to 45 % (docs/ux-empty-states.md section 5).
    val futureStyle = style.copy(color = style.color.copy(alpha = FUTURE_LABEL_ALPHA))
    xLabels.forEachIndexed { i, label ->
        if (label == null || i >= frame.count) return@forEachIndexed
        val isFuture = futureFrom != null && i >= futureFrom
        val layout = measurer.measure(label, if (isFuture) futureStyle else style)
        val x = frame.x(i)
        drawText(layout, topLeft = Offset(x - layout.size.width / 2f, frame.bottom + 2.dp.toPx()))
        if (i == highlightIndex) {
            drawCircle(
                highlightColor,
                radius = 2.dp.toPx(),
                center = Offset(
                    x,
                    frame.bottom + 2.dp.toPx() + layout.size.height + 3.dp.toPx(),
                ),
            )
        }
    }
}

/** How a chart's tooltip looks: its text [style], [background] chip, [guide] line and [corners]. */
internal class TooltipLook(
    val style: TextStyle,
    val background: Color,
    val guide: Color,
    val corners: SaltboardCorners,
)

internal fun DrawScope.drawTooltip(
    frame: Frame,
    index: Int,
    text: String,
    measurer: TextMeasurer,
    look: TooltipLook,
) {
    val x = frame.x(index)
    drawLine(look.guide, Offset(x, frame.top), Offset(x, frame.bottom), strokeWidth = 1.dp.toPx())
    val layout = measurer.measure(text, look.style)
    val padH = 8.dp.toPx()
    val padV = 4.dp.toPx()
    val w = layout.size.width + 2 * padH
    val h = layout.size.height + 2 * padV
    val left = (x - w / 2f).coerceIn(0f, (size.width - w).coerceAtLeast(0f))
    val top = (frame.top - h - 2.dp.toPx()).coerceAtLeast(0f)
    look.corners.fillRoundRect(
        this,
        look.background,
        topLeft = Offset(left, top),
        size = Size(w, h),
        radius = 4.dp.toPx(),
    )
    drawText(layout, topLeft = Offset(left + padH, top + padV))
}
