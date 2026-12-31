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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import io.github.saltboard.core.ui.theme.RectRadii
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import kotlin.math.roundToInt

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

/**
 * The dashed line of [PeriodBars], with a value of its own on every day, so days that share one
 * have one line through them. It leaves out a day without a value. [label] stands at the end of the
 * line, outside the bars.
 */
@Immutable
data class PeriodBarLine(val values: List<Double?>, val label: String? = null)

/**
 * What [PeriodBars] draws, one entry per day.
 *
 * @property values null = no bar but a dot on the ground: a day without data, or still to come.
 * @property labels under the bars; null = none.
 * @property texts the values: every bar has its own, or, where the widest does not fit, none has
 *   ([BarPlot.showsValues]); the day itself then says it, by a touch and to TalkBack.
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

/**
 * The days of a week or a month as bars from zero, oldest at the start, with a dashed [line]. It
 * takes no gestures and has no semantics: the card around it opens the days or the metric and says
 * the values in words.
 *
 * @param height of the highest bar; the labels come under it.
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
        BarTexts.measure(data, line, style, measurer)
    }
    val labels = with(density) { texts.labelHeight.toDp() }
    Spacer(
        modifier.fillMaxWidth().height(height + LABEL_GAP + labels).drawWithCache {
            val rtl = layoutDirection == LayoutDirection.Rtl
            val plot = plotOf(data, line, texts, height, spanOf(texts, size.width, rtl))
            onDrawBehind {
                drawDays(plot, data, texts, colors, corners)
                line?.let { drawLine(plot, data, texts, colors) }
            }
        },
    )
}

/** The laid out texts of [PeriodBars]. */
internal class BarTexts(
    val labels: List<TextLayoutResult?>,
    val values: List<TextLayoutResult?>,
    val line: TextLayoutResult?,
) {
    val labelHeight: Int = labels.maxOfOrNull { it?.size?.height ?: 0 } ?: 0

    companion object {
        fun measure(
            data: PeriodBarData,
            line: PeriodBarLine?,
            style: TextStyle,
            measurer: TextMeasurer,
        ): BarTexts {
            val strong = style.copy(fontWeight = FontWeight.SemiBold)
            // Close digits, so that five of them stand in a bar of a week on a 360 dp phone.
            val value = strong.copy(letterSpacing = 0.sp)
            fun measured(text: String?, style: TextStyle) =
                text?.let { measurer.measure(it, style, softWrap = false) }
            return BarTexts(
                labels = data.labels.mapIndexed { i, label ->
                    measured(label, if (i == data.today) strong else style)
                },
                values = data.texts.map { measured(it, value) },
                line = measured(line?.label, strong),
            )
        }
    }
}

/** The part of [width] px that the days share: all but the room of the line's label. */
internal fun Density.spanOf(texts: BarTexts, width: Float, rtl: Boolean): PlotSpan =
    PlotSpan.of(width, texts.line?.let { it.size.width + LINE_GAP.toPx() } ?: 0f, rtl)

/** The plot of [data] on [span], as it is drawn. */
internal fun Density.plotOf(
    data: PeriodBarData,
    line: PeriodBarLine?,
    texts: BarTexts,
    height: Dp,
    span: PlotSpan,
): BarPlot = BarPlot(
    values = data.values,
    lines = line?.values.orEmpty(),
    span = span,
    ground = height.toPx(),
    stub = STUB.toPx(),
    texts = ValueRoom(
        sizes = texts.values.map { text -> text?.size?.toSize() },
        pad = TEXT_PAD.toPx(),
        side = TEXT_SIDE.toPx(),
        gap = BAR_GAP.toPx(),
    ),
)

/**
 * What the values of the days need, in px: their [sizes], [pad] above and below, [side] at both
 * sides, and the [gap] that stays between two bars.
 */
internal data class ValueRoom(
    val sizes: List<Size?>,
    val pad: Float,
    val side: Float,
    val gap: Float,
)

/**
 * Where the bars stand, in px: [ground] is the zero line, and the highest value or the highest of
 * the [lines], one per day, reaches the top. A small value is never lower than [stub].
 */
internal class BarPlot(
    private val values: List<Double?>,
    private val lines: List<Double?>,
    val span: PlotSpan,
    val ground: Float,
    private val stub: Float,
    private val texts: ValueRoom,
) {
    private val top = (values + lines).filterNotNull().maxOrNull()?.takeIf { it > 0 } ?: 1.0

    val slot: Float = span.width / values.size.coerceAtLeast(1)

    /** The width the widest value needs in its bar. */
    private val textWidth: Float = (texts.sizes.maxOfOrNull { it?.width ?: 0f } ?: 0f)
        .let { if (it > 0) it + 2 * texts.side else 0f }

    /**
     * One rule for the whole chart: a day without its number would look like a day without data.
     */
    val showsValues: Boolean = textWidth > 0 && textWidth <= slot - texts.gap

    /** The bars grow for their values, down to a narrow gap. */
    private val barWidth: Float =
        if (showsValues) maxOf(slot * BAR_SHARE, textWidth) else slot * BAR_SHARE

    private fun heightOf(value: Double): Float = (value / top).toFloat() * ground

    /** Where the line lies on the day at [index]; null without one. */
    fun lineY(index: Int): Float? = lines.getOrNull(index)?.let { ground - heightOf(it) }

    fun middle(index: Int): Float = span.xAt((index + 0.5f) / values.size)

    /** The bar of the day at [index]; null without a value. */
    fun bar(index: Int): Rect? = values[index]?.let { value ->
        val left = middle(index) - barWidth / 2
        Rect(left, ground - heightOf(value).coerceAtLeast(stub), left + barWidth, ground)
    }

    /**
     * Where the value of the day at [index] stands: at the top of its bar, under the line where
     * that would cross it, or on top of a bar too low for it. Null without a value, and on every
     * day when one of them does not fit.
     */
    fun textSpot(index: Int): Rect? {
        val bar = bar(index)
        val size = texts.sizes.getOrNull(index)
        if (bar == null || size == null || !showsValues) return null
        val y = topOfText(bar, size.height, lineY(index))
        val left = bar.center.x - size.width / 2
        return Rect(left, y, left + size.width, y + size.height)
    }

    private fun topOfText(bar: Rect, height: Float, lineY: Float?): Float {
        val room = height + 2 * texts.pad
        if (room > bar.height) return bar.top - texts.pad - height
        val underLine = lineY?.takeIf { it in bar.top..bar.top + room }?.plus(texts.pad)
        val fits = underLine != null && underLine + height + texts.pad <= ground
        return if (fits) underLine else bar.top + texts.pad
    }

    /**
     * The stretches of days at the same height, from left to right. Between two of them on
     * neighbouring days the line has a [gap], in px, so a step reads as one.
     */
    private fun lineRuns(gap: Float): List<Pair<LineRun, List<Int>>> {
        val days = values.indices.sortedBy(::middle)
        val starts = days.indices.filter { it == 0 || lineY(days[it]) != lineY(days[it - 1]) }
        return starts.mapIndexedNotNull { n, first ->
            val end = starts.getOrElse(n + 1) { days.size }
            val y = lineY(days[first]) ?: return@mapIndexedNotNull null
            val stepBefore = first > 0 && lineY(days[first - 1]) != null
            val stepAfter = end < days.size && lineY(days[end]) != null
            val run = LineRun(
                from = span.left + first * slot + if (stepBefore) gap / 2 else 0f,
                to = span.left + end * slot - if (stepAfter) gap / 2 else 0f,
                y = y,
            )
            run to days.subList(first, end)
        }
    }

    /**
     * The line in the parts it is drawn in. Over a bar it takes the colour of the bar's text, so it
     * is seen there too, and it leaves out a value that stands in its way. A step has a [gap] in
     * px.
     */
    fun linePieces(gap: Float): List<LinePiece> = lineRuns(gap).flatMap { (run, days) ->
        val pieces = mutableListOf<LinePiece>()
        for (piece in days.flatMap { piecesOf(it, run) }) {
            val last = pieces.lastOrNull()
            if (last != null && last.isContinuedBy(piece)) {
                pieces[pieces.lastIndex] = last.copy(to = piece.to)
            } else {
                pieces += piece
            }
        }
        pieces
    }

    /** The part of the [run] on the day at [index]. */
    private fun piecesOf(index: Int, run: LineRun): List<LinePiece> {
        val from = maxOf(middle(index) - slot / 2, run.from)
        val to = minOf(middle(index) + slot / 2, run.to)
        val crossed = bar(index)?.takeIf { it.top < run.y }
        val spot = textSpot(index)?.takeIf { run.y in it.top..it.bottom }
        fun piece(left: Float, right: Float, bar: Int? = null) =
            LinePiece(maxOf(left, from), minOf(right, to), run, bar)
        val pieces = when {
            crossed != null -> listOf(
                piece(from, crossed.left),
                piece(crossed.left, spot?.left ?: crossed.right, index),
                piece(spot?.right ?: crossed.right, crossed.right, index),
                piece(crossed.right, to),
            )

            spot != null -> listOf(piece(from, spot.left), piece(spot.right, to))

            else -> listOf(piece(from, to))
        }
        return pieces.filter { it.to > it.from }
    }
}

/** A stretch of the line of [PeriodBars] at the height [y], over days that share it. */
internal data class LineRun(val from: Float, val to: Float, val y: Float) {
    /**
     * The length of its dashes and of the spaces between them: about [usual], and so that it starts
     * and ends with a whole dash.
     */
    fun dash(usual: Float): Float {
        val dashes = (((to - from) / usual + 1) / 2).roundToInt().coerceAtLeast(1)
        return (to - from) / (2 * dashes - 1)
    }
}

/** A part of a [run]; [bar] is the day whose bar it crosses, null on the card. */
internal data class LinePiece(
    val from: Float,
    val to: Float,
    val run: LineRun,
    val bar: Int? = null,
) {
    /** [next], of the same run, starts where this one ends (up to rounding) and looks the same. */
    fun isContinuedBy(next: LinePiece): Boolean =
        bar == null && next.bar == null && next.from - to < SAME_PLACE_PX
}

/** Two edges closer than this, in px, are the same one. */
private const val SAME_PLACE_PX = 0.01f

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
            val spot = plot.textSpot(i)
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
    val usual = DASH.toPx()
    plot.linePieces(gap = usual).forEach { piece ->
        // One rhythm of dashes along each run.
        val dash = piece.run.dash(usual)
        val phase = (piece.from - piece.run.from) % (2 * dash)
        val effect = PathEffect.dashPathEffect(floatArrayOf(dash, dash), phase)
        val onBar = piece.bar != null && piece.bar != data.today
        drawLine(
            if (onBar) colors.onBar else colors.ink,
            Offset(piece.from, piece.run.y),
            Offset(piece.to, piece.run.y),
            1.5.dp.toPx(),
            pathEffect = effect,
        )
    }
    val end = plot.lineY(data.values.lastIndex)
    if (texts.line != null && end != null) {
        val label = texts.line
        val left = plot.span.axisLabelX(label.size.width.toFloat(), LINE_GAP.toPx())
        drawText(label, colors.ink, Offset(left, (end - label.size.height / 2f).coerceAtLeast(0f)))
    }
}

/** The part of a day's slot that its bar fills, unless its value needs more. */
private const val BAR_SHARE = 0.76f

/** Between the ground and the labels. */
private val LABEL_GAP = 4.dp

/** Between a value and the top of its bar or the line, and between it and the sides of its bar. */
private val TEXT_PAD = 3.dp
private val TEXT_SIDE = 1.dp

/** Between two bars that have grown for their values. */
private val BAR_GAP = 2.dp

/** A dash of the line; also the space between two, and between two runs at different heights. */
private val DASH = 4.dp

/** Between the bars and the label of the line. */
private val LINE_GAP = 8.dp

/** The height of a day known to be 0, and the least of any other. */
private val STUB = 3.dp
