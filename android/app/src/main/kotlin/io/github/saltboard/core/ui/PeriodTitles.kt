// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/*
 * Titles of the pinned period top bar (docs/ux-period-navigation.md section 1). Pure functions so that
 * they are unit-tested (PeriodTitlesTest). The year is added only when it is not the current year.
 * Written through CLDR skeletons and ICU's interval format (docs/ux-i18n.md 3.3); the examples are
 * British English (the JVM fallback): `Dec 1 – 7` in American English, `12月1日～7日` in Japanese.
 *
 *   Day    "Today", "Yesterday", "Wed, 3 Dec", "Wed, 3 Dec 2025"
 *   Week   "1 – 7 Dec", "27 Nov – 3 Dec", "1 – 7 Dec 2025", "29 Dec 2025 – 4 Jan 2026"
 *   Month  "December", "October 2025"
 */

enum class RelativeDay { Today, Yesterday }

/** [relative] is set for today/yesterday (the screen shows a word); [date] is always the formatted date. */
data class DayTitle(val relative: RelativeDay?, val date: String)

object PeriodTitles {
    fun day(date: LocalDate, today: LocalDate, locale: Locale = Format.locale()): DayTitle {
        val skeleton =
            if (date.year == today.year) DateSkeleton.DAY_TITLE else DateSkeleton.DAY_TITLE_YEAR
        val text = Format.date(date, skeleton, locale)
        val relative = when (date) {
            today -> RelativeDay.Today
            today.minusDays(1) -> RelativeDay.Yesterday
            else -> null
        }
        return DayTitle(relative, text)
    }

    /**
     * A week (or any range of days) through [Format.dateRange]: the year only when an end is not
     * in [today]'s year (then on both ends when they differ).
     */
    fun week(
        start: LocalDate,
        end: LocalDate,
        today: LocalDate,
        locale: Locale = Format.locale(),
    ): String {
        val thisYear = start.year == today.year && end.year == today.year
        val skeleton = if (thisYear) DateSkeleton.DAY_MONTH else DateSkeleton.DAY_MONTH_YEAR
        return Format.dateRange(start, end, skeleton, locale)
    }

    fun month(month: YearMonth, today: LocalDate, locale: Locale = Format.locale()): String {
        val skeleton =
            if (month.year == today.year) DateSkeleton.MONTH else DateSkeleton.MONTH_YEAR
        return Format.date(month.atDay(1), skeleton, locale)
    }
}
