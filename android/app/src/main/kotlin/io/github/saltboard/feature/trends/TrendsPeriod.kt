// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * How long a period Trends shows: Week = ISO week (Monday to Sunday), Month = calendar month
 * (product.md "Common behavior"). The names are stored (`AppPreferences.trendsLength`).
 */
enum class TrendsPeriod {
    Week,
    Month,
    ;

    /** The other length, one tap away in the button group. */
    val other: TrendsPeriod get() = if (this == Week) Month else Week

    fun rangeContaining(date: LocalDate): DateRange = when (this) {
        Week -> DateRange.isoWeek(date)
        Month -> DateRange.month(date)
    }

    /** [rangeContaining] [date], kept between the oldest period Trends goes back to and [today]. */
    fun rangeShown(date: LocalDate, today: LocalDate): DateRange {
        val min = minDate(today)
        return rangeContaining(
            when {
                date.isAfter(today) -> today
                date.isBefore(min) -> min
                else -> date
            },
        )
    }

    fun shift(date: LocalDate, steps: Long): LocalDate = when (this) {
        Week -> date.plusWeeks(steps)
        Month -> date.plusMonths(steps)
    }

    /** The period right before [range] (previous week / previous calendar month). */
    fun previous(range: DateRange): DateRange = rangeContaining(shift(range.start, -1))

    /** Pager page of [range]: 0 = the period containing [today], 1 = the one before, ... */
    fun pageOf(range: DateRange, today: LocalDate): Int = when (this) {
        Week -> ChronoUnit.WEEKS.between(range.start, rangeContaining(today).start)
        Month -> ChronoUnit.MONTHS.between(YearMonth.from(range.start), YearMonth.from(today))
    }.toInt()

    /** Last page: the period containing the day 3 years ago (product.md: "Prev/next works for 3 years back"). */
    fun maxPage(today: LocalDate): Int = pageOf(rangeContaining(minDate(today)), today)

    fun rangeForPage(page: Int, today: LocalDate): DateRange =
        rangeContaining(shift(today, -page.toLong()))

    companion object {
        /** Days from a week's Monday to its Thursday, and to its Sunday. */
        private const val TO_THURSDAY = 3L
        private const val TO_SUNDAY = 6L

        fun minDate(today: LocalDate): LocalDate = today.minusYears(HISTORY_YEARS.toLong())

        /** The length of [range], which is a whole ISO week or a whole calendar month. */
        fun of(range: DateRange): TrendsPeriod =
            if (range.start.plusDays(TO_SUNDAY) == range.endInclusive) Week else Month

        /**
         * The period of the other length that belongs to [range]: what the button group shows next
         * (docs/ux-period-navigation.md section 7).
         *
         * - Week to month: this week to this month; any other week to the month that holds its
         *   Thursday, which is the month of most of its days (ISO 8601 gives a week to the year of
         *   its Thursday for the same reason).
         * - Month to week: back to [lastWeek], the week shown before, while the month is still the
         *   one it leads to; else this month to this week, and an older month to its last full
         *   week.
         */
        fun counterpart(range: DateRange, today: LocalDate, lastWeek: DateRange?): DateRange {
            if (of(range) == Week) return monthOf(range, today)
            val week = when {
                lastWeek != null && monthOf(lastWeek, today) == range -> lastWeek
                today in range -> Week.rangeContaining(today)
                else -> Week.previous(Week.rangeContaining(range.endInclusive.plusDays(1)))
            }
            return Week.rangeShown(week.start, today)
        }

        private fun monthOf(week: DateRange, today: LocalDate): DateRange = Month.rangeShown(
            if (today in week) today else week.start.plusDays(TO_THURSDAY),
            today,
        )
    }
}
