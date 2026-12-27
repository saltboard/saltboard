// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate

/**
 * The ranges behind [DayCalls] and [PeriodCalls] beyond the shown day or period, defined once, so
 * the screens and prefetch (`RepositoryPrefetchTarget`) ask for the same cache keys
 * (architecture.md section 10.1).
 */
object ScreenRequests {
    /** Days before the shown day in Today's context (its 28-day baselines). */
    const val DAY_CONTEXT_DAYS = 28L

    /** Today's context of [date]: the [DAY_CONTEXT_DAYS] days before it and the day itself. */
    fun dayContext(date: LocalDate): DateRange = DateRange(date.minusDays(DAY_CONTEXT_DAYS), date)

    /** Days that Me compares the last 28 days with ([comparedBefore]). */
    const val COMPARED_BEFORE_DAYS = 90

    /**
     * The days before [dayContext] of [today] that Me compares the last weeks with: 90 days or 12
     * weeks before the last 28 days or four weeks (docs/health.md section 2.4). All of them have
     * settled, so they are read once.
     */
    fun comparedBefore(today: LocalDate): DateRange =
        DateRange.lastDays(dayContext(today).start.minusDays(1), COMPARED_BEFORE_DAYS)

    /** The baseline of a week or month: the [TrendMath.BASELINE_DAYS] days before it. */
    fun periodBaseline(range: DateRange): DateRange =
        DateRange.lastDays(range.start.minusDays(1), TrendMath.BASELINE_DAYS)
}
