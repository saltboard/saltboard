// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate

/**
 * The 28-day blocks in which the VO2max history is read, one request each, aligned to fixed days so
 * that Me, the detail and prefetch ask for the same cache keys.
 */
object Vo2Blocks {
    /** "Show earlier" ends with the block of this day, so an empty search has an end. */
    val OLDEST: LocalDate = LocalDate.of(2012, 1, 1)

    /** Blocks of one step back in time: 13 × 28 = 364 days, nearly a year. */
    const val YEAR_BLOCKS = 13

    /**
     * Days without an estimate before the first one after which it counts as the first ever:
     * [YEAR_BLOCKS] blocks. A shorter break is a break.
     */
    const val EMPTY_YEAR_DAYS = 364L

    private val days = HistorySource.MaxMet.chunkDays.toLong()

    /** The first day of the block that holds [day]. */
    fun startOf(day: LocalDate): LocalDate =
        LocalDate.ofEpochDay(Math.floorDiv(day.toEpochDay(), days) * days)

    /**
     * The first day of the usual history of [date], the years the detail reads by itself: the
     * range All and the 28 days before it, whose last value starts its line.
     */
    fun usualStart(date: LocalDate): LocalDate =
        startOf(date.minusDays(DetailRange.All.days - 1L + TrendMath.BASELINE_DAYS))

    /** The blocks before [day] back to [oldest], newest first; empty when [oldest] is not older. */
    fun between(oldest: LocalDate, day: LocalDate): List<DateRange> =
        generateSequence(day.minusDays(days)) { it.minusDays(days) }
            .takeWhile { !it.isBefore(oldest) }
            .map { DateRange(it, it.plusDays(days - 1)) }
            .toList()
}
