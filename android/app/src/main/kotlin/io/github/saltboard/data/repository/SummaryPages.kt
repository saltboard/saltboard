// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate

/**
 * The requests behind the person's own months (docs/ux-me.md section 6): the daily summaries of the
 * last [MONTHS] completed months in pages of [DAYS] days, the most Garmin answers at once
 * ([GarminLimits.DAILY_SUMMARIES_DAYS]).
 *
 * The pages are aligned to fixed days, so a page keeps its cache key and, once its last day has
 * settled, is never read again. Only the newest one grows: it ends with the last completed month and
 * is read once more after each month. Its earlier cuts are cache leftovers ([leftoverKeys]).
 */
object SummaryPages {
    const val DAYS = GarminLimits.DAILY_SUMMARIES_DAYS

    /** Three years, as far as the app goes back; one dot each. */
    const val MONTHS = 36

    /** The first day of the oldest and the last day of the newest month shown on [today]. */
    fun months(today: LocalDate): DateRange {
        val running = today.withDayOfMonth(1)
        return DateRange(running.minusMonths(MONTHS.toLong()), running.minusDays(1))
    }

    /** The pages that cover [months], newest first: at most four. */
    fun of(today: LocalDate): List<DateRange> {
        val months = months(today)
        return months.alignedChunks(DAYS).mapNotNull { it.clipTo(months.endInclusive) }.reversed()
    }

    /**
     * The cache keys (`[keyPrefix]/start/end`) of pages that nothing asks for any more on [today]:
     * the cuts of the two newest pages at the ends of earlier months, and the page before the
     * oldest one.
     */
    fun leftoverKeys(today: LocalDate, keyPrefix: String): List<String> {
        val pages = of(today)
        val cuts = pages.take(2).flatMap { page ->
            generateSequence(page.start.withDayOfMonth(1).plusMonths(1)) { it.plusMonths(1) }
                .map { it.minusDays(1) }
                .takeWhile { it.isBefore(page.endInclusive) }
                .map { DateRange(page.start, it) }
        }
        val oldest = pages.last().start
        val gone = DateRange(oldest.minusDays(DAYS.toLong()), oldest.minusDays(1))
        return (cuts + gone).map { "$keyPrefix/${it.start}/${it.endInclusive}" }
    }
}
