// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saltboard.R

/**
 * Colours of the baseline band, the one way Saltboard draws a person's usual range behind a
 * series (android/docs/design.md §5, docs/ux-metric-detail.md "Usual band"): a
 * `surfaceContainerHighest` [band] behind an `onSurfaceVariant` [line], with a `primary` [dot]
 * on the latest point. The band is only a surface step, so it is never the only cue: a legend
 * and the chart's TalkBack description ([describeUsualRange]) name the range.
 */
@Immutable
internal data class BaselineBandColors(val band: Color, val line: Color, val dot: Color)

/** [BaselineBandColors] of the current theme (light, dark and dynamic colour alike). */
@Composable
internal fun baselineBandColors(): BaselineBandColors = MaterialTheme.colorScheme.let {
    BaselineBandColors(
        band = it.surfaceContainerHighest,
        line = it.onSurfaceVariant,
        dot = it.primary,
    )
}

/**
 * Draws [band] (nothing when null) across [plot], its values placed by [yToPx]; at least 1 px
 * tall, so a band of zero width still shows.
 */
internal fun DrawScope.drawBaselineBand(
    color: Color,
    band: ClosedFloatingPointRange<Double>?,
    plot: Rect,
    yToPx: (Double) -> Float,
) {
    if (band == null) return
    val top = yToPx(band.endInclusive)
    val bottom = yToPx(band.start)
    drawRect(color, Offset(plot.left, top), Size(plot.width, (bottom - top).coerceAtLeast(1f)))
}

/** The `primary` dot on the latest point at [center]. */
internal fun DrawScope.drawLatestDot(color: Color, center: Offset) {
    drawCircle(color, LATEST_DOT_RADIUS.toPx(), center)
}

/**
 * [description] followed by "Usual range ‹low› to ‹high›.": the spoken summary of a chart that
 * draws a baseline band. [low] and [high] are formatted values, [high] with its unit.
 */
@Composable
fun describeUsualRange(description: String, low: String, high: String): String =
    stringResource(R.string.chart_desc_usual_range, description, low, high)

/** Radius of the latest-point dot: larger than the 2 dp points of a sparse series. */
private val LATEST_DOT_RADIUS = 3.dp
