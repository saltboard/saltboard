// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.RectRadii
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers

/** The colours of [PeriodBars] on one card. */
@Immutable
data class PeriodBarColors(
    val bar: Color,
    /** Text and the line where they lie on a bar. */
    val onBar: Color,
    /** Text and the line on the card. */
    val ink: Color,
    /** Labels of days without a bar, and their dots. */
    val quiet: Color,
)

/** The dashed line of [PeriodBars] at [value]; [label] stands at its end, outside the bars. */
@Immutable
data class PeriodBarLine(val value: Double, val label: String? = null)

/**
 * What [PeriodBars] draws, one entry per day.
 *
 * @property values null = no bar but a dot on the ground: a day without data, or still to come.
 * @property labels under the bars; null = none.
 * @property texts the value on its bar, where it fits ([BarText.placeOf]).
 * @property today drawn as an outline: the day is not over.
 * @property zeroes days that are known to be 0, a low stub instead of a dot.
 */
@Immutable
data class PeriodBarData(
    val values: List<Double?>,
    val labels: List<String?>,
    val texts: List<String?> = emptyList(),
    val today: Int? = null,
    val zeroes: List<Boolean> = emptyList(),
)

/** Where the value of a bar is written. */
enum class BarText {
    Inside,
    Above,

    /** There is no room: the day itself says it, by a touch and to TalkBack. */
    None,
    ;

    companion object {
        /**
         * Inside the bar if the text fits it, else above it if it fits the day's [slot]; the
         * paddings are part of the text's size.
         */
        fun placeOf(textWidth: Float, textHeight: Float, bar: Size, slot: Float): BarText = when {
            textWidth <= bar.width && textHeight <= bar.height -> Inside
            textWidth <= slot -> Above
            else -> None
        }
    }
}

/**
 * The days of a week or a month as bars from zero, oldest at the start, with a dashed [line]. It
 * takes no gestures and has no semantics: the card around it opens the days or the metric and says
 * the values in words.
 *
 * @param height of the bars with the values above them; the labels come under it.
 */
@Composable
fun PeriodBars(
    data: PeriodBarData,
    colors: PeriodBarColors,
    height: Dp,
    modifier: Modifier = Modifier,
    line: PeriodBarLine? = null,
) {
    val corners = SaltboardTheme.corners
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val style = MaterialTheme.typography.labelMedium.tabularNumbers()
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Texts are laid out once per content, not in every frame of a scroll or a swipe.
    val texts = remember(data, line, style, density, direction) {
        val strong = style.copy(fontWeight = FontWeight.SemiBold)
        fun measured(text: String?, style: TextStyle) = text?.let { measurer.measure(it, style) }
        BarTexts(
            labels = data.labels.mapIndexed { i, label ->
                measured(label, if (i == data.today) strong else style)
            },
            values = data.texts.map { measured(it, strong) },
            line = measured(line?.label, strong),
        )
    }
    val labels = with(density) { texts.labelHeight.toDp() }
    Spacer(
        modifier.fillMaxWidth().height(height + LABEL_GAP + labels).drawWithCache {
            val gutter = texts.line?.let { it.size.width + LINE_GAP.toPx() } ?: 0f
            val plot = BarPlot(
                values = data.values,
                line = line?.value,
                span = PlotSpan.of(size.width, gutter, layoutDirection == LayoutDirection.Rtl),
                ground = height.toPx(),
                headroom = texts.valueHeight + if (texts.valueHeight > 0) TEXT_GAP.toPx() else 0f,
                stub = STUB.toPx(),
            )
            onDrawBehind {
                drawDays(plot, data, texts, colors, corners)
                line?.let { drawLine(plot, data, texts, colors) }
            }
        },
    )
}

/** The laid out texts of [PeriodBars]. */
private class BarTexts(
    val labels: List<TextLayoutResult?>,
    val values: List<TextLayoutResult?>,
    val line: TextLayoutResult?,
) {
    val labelHeight: Int = labels.maxOfOrNull { it?.size?.height ?: 0 } ?: 0
    val valueHeight: Int = values.maxOfOrNull { it?.size?.height ?: 0 } ?: 0
}

/**
 * Where the bars stand, in px: [ground] is the zero line, and the highest value or the line reaches
 * [headroom] under the top. A small value is never lower than [stub].
 */
internal class BarPlot(
    private val values: List<Double?>,
    line: Double?,
    val span: PlotSpan,
    val ground: Float,
    private val headroom: Float,
    private val stub: Float,
) {
    private val top = (values.filterNotNull() + listOfNotNull(line)).maxOrNull()?.takeIf { it > 0 }
        ?: 1.0

    val slot: Float = span.width / values.size.coerceAtLeast(1)

    private fun heightOf(value: Double): Float = (value / top).toFloat() * (ground - headroom)

    val lineY: Float? = line?.let { ground - heightOf(it) }

    fun middle(index: Int): Float = span.xAt((index + 0.5f) / values.size)

    /** The bar of the day at [index]; null without a value. */
    fun bar(index: Int): Rect? = values[index]?.let { value ->
        val width = slot * BAR_SHARE
        val left = middle(index) - width / 2
        Rect(left, ground - heightOf(value).coerceAtLeast(stub), left + width, ground)
    }

    /** Where a value text of [width] × [height] with [pad] around it stands; null = no room. */
    fun textSpot(index: Int, width: Int, height: Int, pad: Float): Rect? {
        val bar = bar(index) ?: return null
        val left = bar.center.x - width / 2f
        val place = BarText.placeOf(width + pad, height + 2 * pad, bar.size, slot)
        val y = when (place) {
            BarText.Inside -> bar.top + pad
            BarText.Above -> bar.top - pad / 2 - height
            BarText.None -> return null
        }
        return Rect(left, y, left + width, y + height)
    }

    /**
     * The line from end to end. Over a bar it takes the colour of the bar's text, so it is seen
     * there too, and it leaves out the values at their [spots], which it would strike through: also
     * the one above the bar of a day just under the line.
     */
    fun linePieces(spots: List<Rect?>): List<LinePiece> {
        val y = lineY ?: return emptyList()
        val pieces = mutableListOf<LinePiece>()
        var x = span.left
        values.indices.sortedBy(::middle).forEach { i ->
            val crossed = bar(i)?.takeIf { it.top < y }
            val spot = spots.getOrNull(i)?.takeIf { y in it.top..it.bottom }
            if (crossed != null) {
                pieces += LinePiece(x, crossed.left)
                pieces += LinePiece(crossed.left, spot?.left ?: crossed.right, i)
                if (spot != null) pieces += LinePiece(spot.right, crossed.right, i)
                x = crossed.right
            } else if (spot != null) {
                pieces += LinePiece(x, spot.left)
                x = spot.right
            }
        }
        pieces += LinePiece(x, span.right)
        return pieces.filter { it.to > it.from }
    }
}

/** A part of the line of [PeriodBars]; [bar] is the day whose bar it crosses, null on the card. */
internal data class LinePiece(val from: Float, val to: Float, val bar: Int? = null)

/** The bars, today's outline, the marks of days without one, the values and the labels. */
private fun DrawScope.drawDays(
    plot: BarPlot,
    data: PeriodBarData,
    texts: BarTexts,
    colors: PeriodBarColors,
    corners: SaltboardCorners,
) {
    data.values.indices.forEach { i ->
        val bar = plot.bar(i)
        val open = i == data.today
        if (bar != null) {
            drawBar(bar, open, colors, corners)
        } else {
            drawNoBar(plot, i, known = data.zeroes.getOrElse(i) { false }, colors)
        }
        texts.values.getOrNull(i)?.let { text ->
            val spot = plot.textSpot(i, text.size.width, text.size.height, TEXT_PAD.toPx())
            if (spot != null) {
                val onBar = !open && bar != null && spot.top >= bar.top
                drawText(text, if (onBar) colors.onBar else colors.ink, spot.topLeft)
            }
        }
        texts.labels.getOrNull(i)?.let { label ->
            drawText(
                label,
                if (bar == null && !open) colors.quiet else colors.ink,
                Offset(plot.middle(i) - label.size.width / 2f, plot.ground + LABEL_GAP.toPx()),
            )
        }
    }
}

/** A day's bar: filled, or a dashed outline while the day is [open]. */
private fun DrawScope.drawBar(
    bar: Rect,
    open: Boolean,
    colors: PeriodBarColors,
    corners: SaltboardCorners,
) {
    val radius = minOf(6.dp.toPx(), bar.width / 3)
    if (!open) {
        corners.fillRoundRect(this, colors.bar, bar.topLeft, bar.size, radius)
        return
    }
    val stroke = 2.dp.toPx()
    val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
    drawPath(
        corners.roundRectPath(bar.deflate(stroke / 2), RectRadii(radius)),
        colors.bar,
        style = Stroke(stroke, pathEffect = dash),
    )
}

/** On the ground: a stub for a day [known] to be 0, a dot for one without data or still to come. */
private fun DrawScope.drawNoBar(
    plot: BarPlot,
    index: Int,
    known: Boolean,
    colors: PeriodBarColors,
) {
    val y = plot.ground - STUB.toPx()
    val middle = plot.middle(index)
    if (known) {
        val width = plot.slot * BAR_SHARE
        drawRect(colors.bar, Offset(middle - width / 2, y), Size(width, STUB.toPx()))
    } else {
        drawCircle(colors.quiet, minOf(2.dp.toPx(), plot.slot / 4), Offset(middle, y))
    }
}

/** The dashed line in its [BarPlot.linePieces], with its label. */
private fun DrawScope.drawLine(
    plot: BarPlot,
    data: PeriodBarData,
    texts: BarTexts,
    colors: PeriodBarColors,
) {
    val y = plot.lineY ?: return
    val step = 4.dp.toPx()
    val spots = data.values.indices.map { i ->
        texts.values.getOrNull(i)
            ?.let { plot.textSpot(i, it.size.width, it.size.height, TEXT_PAD.toPx()) }
    }
    plot.linePieces(spots).forEach { piece ->
        // One rhythm of dashes along the whole line.
        val phase = (piece.from - plot.span.left) % (2 * step)
        val effect = PathEffect.dashPathEffect(floatArrayOf(step, step), phase)
        val onBar = piece.bar != null && piece.bar != data.today
        drawLine(
            if (onBar) colors.onBar else colors.ink,
            Offset(piece.from, y),
            Offset(piece.to, y),
            1.5.dp.toPx(),
            pathEffect = effect,
        )
    }
    texts.line?.let { label ->
        val left = plot.span.axisLabelX(label.size.width.toFloat(), LINE_GAP.toPx())
        drawText(label, colors.ink, Offset(left, (y - label.size.height / 2f).coerceAtLeast(0f)))
    }
}

/** The part of a day's slot that its bar fills. */
private const val BAR_SHARE = 0.76f

/** Between the ground and the labels, and between a value and the edge of its bar. */
private val LABEL_GAP = 4.dp
private val TEXT_PAD = 3.dp
private val TEXT_GAP = 3.dp

/** Between the bars and the label of the line. */
private val LINE_GAP = 8.dp

/** The height of a day known to be 0, and the least of any other. */
private val STUB = 3.dp
