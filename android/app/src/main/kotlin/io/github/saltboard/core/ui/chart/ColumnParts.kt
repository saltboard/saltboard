// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardCorners

/**
 * The two parts of every bar of a [SaltboardColumnChart] (android/docs/design.md section 5): the
 * first one stands on the baseline, the second one on top of it, and together they are as high as
 * the bar's value.
 *
 * @property first the first part of each value, in its unit; null where the parts are not known:
 *   such a bar is plain, in [unknownColor].
 */
@Immutable
data class ColumnParts(val first: List<Double?>, val secondColor: Color, val unknownColor: Color) {
    /** The first part of bar [i] as a share of its [value]; null where it is not known. */
    internal fun share(i: Int, value: Double): Float? =
        first.getOrNull(i)?.let { (it / value).toFloat() }
}

/** The heights of the parts of a bar and the gap between them, in px; they fill the bar. */
internal data class PartHeights(val first: Float, val gap: Float, val second: Float)

/**
 * Splits a bar of [height] px, the first part with [share] (0 to 1) of it. A part that is not 0 is
 * at least [least] px high, which the other one gives; a bar too low for two such parts and the
 * [gap] has no gap, and a part that is 0 is not there at all.
 */
internal fun partHeights(height: Float, share: Float, gap: Float, least: Float): PartHeights {
    if (share <= 0f) return PartHeights(0f, 0f, height)
    if (share >= 1f) return PartHeights(height, 0f, 0f)
    val between = if (height >= gap + 2 * least) gap else 0f
    val usable = height - between
    val smallest = minOf(least, usable / 2)
    val first = (usable * share).coerceIn(smallest, usable - smallest)
    return PartHeights(first, between, usable - first)
}

/**
 * The gap between the parts of a bar [width] px wide, at most [full] px: a quarter of the width,
 * and none where that is under [thinnest] px, as with the 90 bars of a quarter.
 */
internal fun partGap(width: Float, full: Float, thinnest: Float): Float =
    (width / 4).coerceAtMost(full).takeIf { it >= thinnest } ?: 0f

/**
 * One [bar] in its [parts], the first one with [share] of it (null: not known). Only the top of the
 * bar is rounded.
 */
internal fun DrawScope.drawColumnInParts(
    parts: ColumnParts,
    firstColor: Color,
    share: Float?,
    bar: Rect,
    corners: SaltboardCorners,
) {
    if (share == null) {
        drawColumn(parts.unknownColor, bar.topLeft, bar.width, bar.bottom, corners)
        return
    }
    val heights = partHeights(
        height = bar.height,
        share = share,
        gap = partGap(bar.width, full = 2.dp.toPx(), thinnest = 0.75.dp.toPx()),
        least = 2.dp.toPx(),
    )
    if (heights.second <= 0f) {
        drawColumn(firstColor, bar.topLeft, bar.width, bar.bottom, corners)
        return
    }
    val line = bar.top + heights.second
    drawColumn(parts.secondColor, bar.topLeft, bar.width, line, corners)
    if (heights.first > 0f) {
        drawRect(
            firstColor,
            topLeft = Offset(bar.left, bar.bottom - heights.first),
            size = Size(bar.width, heights.first),
        )
    }
}
