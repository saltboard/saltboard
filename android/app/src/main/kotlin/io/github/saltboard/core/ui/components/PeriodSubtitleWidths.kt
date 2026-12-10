// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

/**
 * Width budget of the period top bar's subtitle row, `period text · freshness  BETA` (pure, unit-tested; all
 * values in px):
 * - the channel badge ([ChannelBadge]) always gets its intrinsic width (it never wraps or shrinks); a stable
 *   release has none (width 0, and no gap before it);
 * - the period text ellipsizes first, down to [minPart] (or its own width when shorter);
 * - then the freshness text ellipsizes, also down to [minPart];
 * - if even that does not fit, the freshness part is dropped, so the period text is never squeezed out;
 * - the "·" separator is shown only between two present parts.
 */
internal object PeriodSubtitleWidths {

    /** Widths to measure the parts with; [freshness] null = not shown (and no separator). */
    data class Allotment(val period: Int, val freshness: Int?, val separator: Boolean)

    /**
     * @param maxWidth the row's maximum width ([Int.MAX_VALUE] when unbounded)
     * @param badge the badge's intrinsic width (0 = no badge)
     * @param gap the space between two parts
     * @param separator the "·" width
     * @param period the period text's single-line width (0 = no period text)
     * @param freshness the freshness text's single-line width, null when there is none
     * @param minPart the narrowest an ellipsized text part may get
     */
    fun allot(
        maxWidth: Int,
        badge: Int,
        gap: Int,
        separator: Int,
        period: Int,
        freshness: Int?,
        minPart: Int,
    ): Allotment {
        val available = (maxWidth - if (badge > 0) badge + gap else 0).coerceAtLeast(0)
        if (freshness == null ||
            freshness <= 0
        ) {
            return Allotment(minOf(period, available), null, separator = false)
        }
        if (period <= 0) return Allotment(0, minOf(freshness, available), separator = false)
        val joint = separator + 2 * gap
        val periodFloor = minOf(period, minPart)
        val freshnessFloor = minOf(freshness, minPart)
        if (periodFloor + joint + freshnessFloor > available) {
            return Allotment(minOf(period, available), null, separator = false)
        }
        val freshnessWidth = minOf(freshness, available - joint - periodFloor)
        val periodWidth = minOf(period, available - joint - freshnessWidth)
        return Allotment(periodWidth, freshnessWidth, separator = true)
    }
}
