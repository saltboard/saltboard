// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * One point of a [Sparkline]: [fraction] is its place on the time axis (0 = start, 1 = end),
 * [hollow] marks the current, still partial, week or month.
 */
data class SparkPoint(val fraction: Float, val value: Double, val hollow: Boolean = false)

/**
 * The Snapshot tab's 40 dp trend line (ux-snapshot-tab.md §1.1) in the baseline band style
 * ([baselineBandColors]): the baseline [band] behind the line, an optional dashed [reference]
 * (7 h for sleep), and the `primary` dot on the latest point (hollow while that week or month
 * runs). With [connect] false the points are drawn alone (weigh-ins: no line, no
 * smoothing). Decorative: the tile's text carries the numbers. Time runs from the start edge, so
 * the line mirrors in right-to-left layouts ([PlotSpan]).
 */
@Composable
fun Sparkline(
    points: List<SparkPoint>,
    modifier: Modifier = Modifier,
    band: ClosedFloatingPointRange<Double>? = null,
    reference: Double? = null,
    connect: Boolean = true,
) {
    if (points.isEmpty()) return
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val colors = baselineBandColors()
    val referenceColor = MaterialTheme.colorScheme.outline
    val surface = MaterialTheme.colorScheme.surfaceContainer
    Canvas(modifier.fillMaxWidth().height(SPARKLINE_HEIGHT)) {
        val dot = 4.dp.toPx()
        val inset = dot
        val span = PlotSpan(inset, size.width - inset, rtl)
        val values = points.map { it.value } +
            listOfNotNull(band?.start, band?.endInclusive, reference)
        val low = values.min()
        val high = values.max()
        val range = (high - low).takeIf { it > 0.0 } ?: 1.0
        val top = inset
        val bottom = size.height - inset
        fun y(v: Double): Float = (bottom - (v - low) / range * (bottom - top)).toFloat()

        band?.let { drawBaselineBand(colors.band, top = y(it.endInclusive), bottom = y(it.start)) }
        reference?.let {
            drawLine(
                referenceColor,
                Offset(0f, y(it)),
                Offset(size.width, y(it)),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }
        val sorted = points.sortedBy { it.fraction }
        val offsets = sorted.map { Offset(span.xAt(it.fraction), y(it.value)) }
        if (connect && offsets.size > 1) {
            val path = Path().apply {
                moveTo(offsets.first().x, offsets.first().y)
                offsets.drop(1).forEach { lineTo(it.x, it.y) }
            }
            drawPath(
                path,
                colors.line,
                style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        } else if (!connect) {
            offsets.dropLast(1).forEach { drawCircle(colors.line, dot / 2, it) }
        }
        drawLatestDot(colors.dot, offsets.last(), hollow = sorted.last().hollow, fill = surface)
    }
}

/** Height of a [Sparkline] in a Snapshot tile. */
val SPARKLINE_HEIGHT = 40.dp
