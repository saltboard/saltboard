// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme

/*
 * Small pictures of the last days for a card that already says the number and opens the metric: one
 * slot per day, oldest at the start, no axis and no gestures. Give them a height; the card says in
 * words what they show.
 */

/**
 * The [values] as a line in [color] with a dot in [dot] on the latest; a day without a value (null)
 * is a gap, a day alone between two gaps a point. The lowest and the highest value fill the height,
 * unless they lie closer than [minRange]: a steady value is a flat line, not a mountain.
 *
 * @param band the person's usual range behind the line, in [bandColor]; the height holds it too.
 */
@Composable
fun SmallLine(
    values: List<Double?>,
    minRange: Double,
    color: Color,
    dot: Color,
    modifier: Modifier = Modifier,
    band: ClosedFloatingPointRange<Double>? = null,
    bandColor: Color = Color.Unspecified,
) {
    val corners = SaltboardTheme.corners
    Spacer(
        modifier.fillMaxWidth().drawWithCache {
            val known = values.filterNotNull()
            if (known.isEmpty()) return@drawWithCache onDrawBehind {}
            val radius = 4.dp.toPx()
            val rtl = layoutDirection == LayoutDirection.Rtl
            val span = PlotSpan(radius, size.width - radius, rtl)
            val shown = known + listOfNotNull(band?.start, band?.endInclusive)
            val range = maxOf(shown.max() - shown.min(), minRange)
            val low = (shown.max() + shown.min() - range) / 2
            fun y(value: Double): Float {
                val share = ((value - low) / range).toFloat()
                return size.height - radius - share * (size.height - 2 * radius)
            }
            val points = values.mapIndexed { i, value ->
                value?.let {
                    Offset(span.xAt(i.toFloat() / (values.size - 1).coerceAtLeast(1)), y(it))
                }
            }
            val line = Path()
            points.forEachIndexed { i, point ->
                when {
                    point == null -> Unit

                    points.getOrNull(i - 1) != null -> line.lineTo(point.x, point.y)

                    else -> {
                        line.moveTo(point.x, point.y)
                        // The round cap makes a point of a day alone.
                        line.lineTo(point.x, point.y)
                    }
                }
            }
            val stroke = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                if (band != null) {
                    val top = y(band.endInclusive)
                    corners.fillRoundRect(
                        this,
                        bandColor,
                        Offset(0f, top),
                        Size(size.width, (y(band.start) - top).coerceAtLeast(1f)),
                        radius,
                    )
                }
                drawPath(line, color, style = stroke)
                points.lastOrNull { it != null }?.let { drawCircle(dot, radius, it) }
            }
        },
    )
}

/** The [values] as bars from zero in [color]; a day without a value (null) keeps its slot empty. */
@Composable
fun SmallBars(values: List<Double?>, color: Color, modifier: Modifier = Modifier) {
    val corners = SaltboardTheme.corners
    Spacer(
        modifier.fillMaxWidth().drawWithCache {
            val top = values.filterNotNull().maxOrNull()?.takeIf { it > 0 }
                ?: return@drawWithCache onDrawBehind {}
            val span = PlotSpan(0f, size.width, layoutDirection == LayoutDirection.Rtl)
            val slot = size.width / values.size
            val gap = minOf(6.dp.toPx(), slot * GAP_SHARE)
            val radius = minOf(5.dp.toPx(), (slot - gap) / 2)
            onDrawBehind {
                values.forEachIndexed { i, value ->
                    if (value == null) return@forEachIndexed
                    val height = (value / top * size.height).toFloat().coerceAtLeast(2 * radius)
                    val middle = span.xAt((i + 0.5f) / values.size)
                    corners.fillRoundRect(
                        this,
                        color,
                        topLeft = Offset(middle - (slot - gap) / 2, size.height - height),
                        size = Size(slot - gap, height),
                        radius = radius,
                    )
                }
            }
        },
    )
}

/** The part of a day's slot that stays free at most. */
private const val GAP_SHARE = 0.3f
