// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import java.time.LocalDate

/** The highest and the lowest day of a series, for the spoken summary of its chart. */
data class SeriesSummary(
    val highest: Pair<Double, LocalDate>,
    val lowest: Pair<Double, LocalDate>,
) {
    companion object {
        /**
         * The summary of [values], one per day of [days]; null when fewer than two days have a value,
         * as one day is neither high nor low.
         */
        fun of(days: List<LocalDate>, values: List<Double?>): SeriesSummary? {
            val known = days.zip(values).mapNotNull { (day, value) -> value?.let { it to day } }
            if (known.size < 2) return null
            return SeriesSummary(
                highest = known.maxBy { it.first },
                lowest = known.minBy { it.first },
            )
        }
    }
}
