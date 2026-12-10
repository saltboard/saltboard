// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Where the icon, the number and the unit line may go inside a hero ring (docs/ux-home.md 5.1), so
 * they stay inside the ring's inner circle with some padding instead of touching the ring
 * (long text such as "end of day" or "11,422" comes close).
 *
 * The three rows are stacked and centred on the ring's centre with fixed heights ([ICON_DP],
 * [NUMBER_DP], [UNIT_DP], scaled with the ring below [DESIGN_DIAMETER_DP]). Each row may be as wide
 * as the inner circle is at the row's edge furthest from the centre; the texts auto-size to that.
 * All lengths are dp.
 */
internal object RingTextLayout {
    /** Ring diameter the row heights are designed for (the hero's 104 dp ring). */
    const val DESIGN_DIAMETER_DP = 104f

    /** Gap kept between any text and the ring's inner edge. */
    const val PADDING_DP = 3f

    /** Height of the icon row at the design diameter. */
    const val ICON_DP = 18f

    /** Height of the number row at the design diameter. */
    const val NUMBER_DP = 28f

    /** Height of the unit row at the design diameter. */
    const val UNIT_DP = 14f

    /** Row heights and the widths the number and the unit line may take in one ring. */
    data class Rows(
        val iconDp: Float,
        val numberHeightDp: Float,
        val unitHeightDp: Float,
        val numberWidthDp: Float,
        val unitWidthDp: Float,
    )

    /**
     * Width of the inner circle of a ring of [diameterDp] with a [strokeDp] stroke, less
     * [PADDING_DP], at [distanceDp] above or below the centre; 0 when that is outside it.
     */
    fun chord(diameterDp: Float, strokeDp: Float, distanceDp: Float): Float {
        val radius = diameterDp / 2f - strokeDp - PADDING_DP
        val d = abs(distanceDp)
        if (radius <= 0f || d >= radius) return 0f
        return 2f * sqrt(radius * radius - d * d)
    }

    /** The rows of a ring of [diameterDp] (its smaller side) with a [strokeDp] stroke. */
    fun rows(diameterDp: Float, strokeDp: Float): Rows {
        val scale = (diameterDp / DESIGN_DIAMETER_DP).coerceAtMost(1f)
        val icon = ICON_DP * scale
        val number = NUMBER_DP * scale
        val unit = UNIT_DP * scale
        val top = -(icon + number + unit) / 2f
        val numberTop = top + icon
        val numberBottom = numberTop + number
        val unitBottom = numberBottom + unit
        return Rows(
            iconDp = icon,
            numberHeightDp = number,
            unitHeightDp = unit,
            numberWidthDp = chord(diameterDp, strokeDp, max(abs(numberTop), abs(numberBottom))),
            unitWidthDp = chord(diameterDp, strokeDp, unitBottom),
        )
    }
}
