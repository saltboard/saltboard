// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardSpacing

/**
 * How a chart draws one of its marks, as its [ChartLegend] swatch shows it. The marks differ by
 * shape, never by colour alone (docs/ux-metric-detail.md "Legend").
 */
enum class LegendMark {
    /** Single points (weigh-ins). */
    Dots,

    /** A solid line (a moving average). */
    Line,

    /** A dashed reference line (the 7 h line, a goal); [ChartReferenceLine] with `dashed`. */
    Dashed,

    /** A dotted reference line (Garmin's sleep need); [ChartReferenceLine] with `dotted`. */
    Dotted,

    /** A bar or one of its parts ([SegmentSwatch]). */
    Bar,

    /** The baseline band of the person's usual range ([baselineBandColors]). */
    Band,
}

/** One legend entry: its [mark] in [color] ([Color.Unspecified]: `onSurfaceVariant`) and [text]. */
@Immutable
data class ChartLegendItem(
    val mark: LegendMark,
    val text: String,
    val color: Color = Color.Unspecified,
)

/**
 * The legend under a chart: what each mark is, so labels never sit on the data (#135). Each entry
 * is a 16 dp swatch drawn like its mark, then its text; the entries wrap at large font sizes and
 * follow the layout direction. TalkBack reads the texts; the swatches are decorative.
 */
@Composable
fun ChartLegend(items: List<ChartLegendItem>, modifier: Modifier = Modifier) {
    if (items.isEmpty()) return
    FlowRow(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        items.forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
            ) {
                LegendSwatch(item)
                Text(
                    item.text,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The 16 × 12 dp swatch of [item], drawn with the chart's own stroke widths and dash steps. Lines
 * run from the start edge, so a dash pattern starts where the reader starts ([LayoutDirection]).
 */
@Composable
private fun LegendSwatch(item: ChartLegendItem) {
    val variant = MaterialTheme.colorScheme.onSurfaceVariant
    val color = if (item.color == Color.Unspecified) variant else item.color
    if (item.mark == LegendMark.Bar) {
        SegmentSwatch(color)
        return
    }
    val band = baselineBandColors().band
    Canvas(Modifier.size(width = 16.dp, height = 12.dp)) {
        val y = size.height / 2
        val rtl = layoutDirection == LayoutDirection.Rtl
        val start = Offset(if (rtl) size.width else 0f, y)
        val end = Offset(if (rtl) 0f else size.width, y)
        when (item.mark) {
            LegendMark.Dots -> listOf(0.25f, 0.75f).forEach {
                drawCircle(color, radius = 2.dp.toPx(), center = Offset(size.width * it, y))
            }

            LegendMark.Line -> drawLine(
                color,
                start,
                end,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            LegendMark.Dashed, LegendMark.Dotted -> {
                val dash = if (item.mark == LegendMark.Dotted) 2.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color,
                    start,
                    end,
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, 4.dp.toPx())),
                )
            }

            // Drawn above, as the segments of a bar are.
            LegendMark.Bar -> Unit

            LegendMark.Band -> drawRect(
                band,
                topLeft = Offset(0f, 2.dp.toPx()),
                size = Size(size.width, size.height - 4.dp.toPx()),
            )
        }
    }
}
