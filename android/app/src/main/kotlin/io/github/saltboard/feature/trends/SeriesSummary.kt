// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import java.time.LocalDate

/**
 * What a period chart's TalkBack description says about its values (design.md section 8,
 * docs/ux-empty-states.md section 7): the average of the days with a value and the highest and
 * lowest day. Days without a value are left out (missing is not zero, health.md section 1).
 *
 * @property average mean of the values, in the series' own unit.
 * @property highest the largest value and its day (the first one on a tie).
 * @property lowest the smallest value and its day (the first one on a tie).
 */
data class SeriesSummary(
    val average: Double,
    val highest: Pair<Double, LocalDate>,
    val lowest: Pair<Double, LocalDate>,
) {
    companion object {
        /** The summary of [values] (one per day of [days]), or null when no day has a value. */
        fun of(days: List<LocalDate>, values: List<Double?>): SeriesSummary? {
            val indexed = values.withIndex().mapNotNull { (i, v) ->
                if (v == null || i >= days.size) null else v to days[i]
            }
            if (indexed.isEmpty()) return null
            return SeriesSummary(
                average = indexed.map { it.first }.average(),
                highest = indexed.maxBy { it.first },
                lowest = indexed.minBy { it.first },
            )
        }
    }
}
