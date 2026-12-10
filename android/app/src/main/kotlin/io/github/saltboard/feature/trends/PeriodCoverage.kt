// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import java.time.LocalDate

/**
 * How many days of a Week or Month have a value, out of the days that have already happened
 * (docs/ux-empty-states.md section 5): averages of a partly empty period say "3 of 7 days", and
 * the chart descriptions say "3 of 7 days with data". Future days of the current period are not
 * counted as missing, so on a Wednesday the most a week can have is 3 of 3.
 *
 * @property withData days (or nights) up to today that have a value.
 * @property elapsed days of the period up to and including today; the whole period once it ended.
 */
data class PeriodCoverage(val withData: Int, val elapsed: Int) {
    /** No day of the period has a value yet. */
    val isEmpty: Boolean get() = withData == 0

    /** Some days have a value and some do not: the averages name how many. */
    val isPartial: Boolean get() = withData in 1 until elapsed

    companion object {
        /**
         * The coverage of [values] (one per day of [days], null = no value) on [today]. Values of
         * days after today are ignored: they cannot exist yet.
         */
        fun of(values: List<Any?>, days: List<LocalDate>, today: LocalDate): PeriodCoverage {
            var withData = 0
            var elapsed = 0
            days.forEachIndexed { i, day ->
                if (day.isAfter(today)) return@forEachIndexed
                elapsed++
                if (values.getOrNull(i) != null) withData++
            }
            return PeriodCoverage(withData, elapsed)
        }
    }
}

/** The coverage of one of this summary's per-day series ([PeriodCoverage.of]). */
internal fun TrendsSummary.coverage(values: List<Any?>): PeriodCoverage =
    PeriodCoverage.of(values, days, today)
