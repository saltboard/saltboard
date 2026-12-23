// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/*
 * The two lines of the top bar and the names of days, weeks and months (docs/ux-period-navigation.md
 * section 1). Pure functions so that they are unit-tested (PeriodTitlesTest). Written through CLDR
 * skeletons and ICU's interval format (docs/ux-i18n.md 3.3); the examples are British English (the
 * JVM fallback): `Dec 1 – 7` in American English, `12月1日～7日` in Japanese.
 *
 *                 Title             Second line
 *   Day           "Today"           "Wednesday, 23 Dec"   ("Yesterday" too)
 *                 "21 Dec"          "Monday"              (another year: "21 Dec 2025")
 *   Week          "This week"       "21 – 27 Dec"         ("Last week" too)
 *                 "7 – 13 Dec"      "2026"
 *                 "28 Dec 2026 – 3 Jan 2027"              (both years: no second line)
 *   Month         "This month"      "December 2026"       ("Last month" too)
 *                 "October"         "2025"
 */

/** A period with a name of its own; [word] is that name. */
enum class RelativePeriod(@StringRes val word: Int) {
    Today(R.string.period_today),
    Yesterday(R.string.period_yesterday),
    ThisWeek(R.string.period_this_week),
    LastWeek(R.string.period_last_week),
    ThisMonth(R.string.period_this_month),
    LastMonth(R.string.period_last_month),
}

/** What a screen steps through with ‹ and ›; [words] are the names its periods can have. */
enum class PeriodKind(val words: List<RelativePeriod>) {
    Day(listOf(RelativePeriod.Today, RelativePeriod.Yesterday)),
    Week(listOf(RelativePeriod.ThisWeek, RelativePeriod.LastWeek)),
    Month(listOf(RelativePeriod.ThisMonth, RelativePeriod.LastMonth)),
}

/** [relative] is set for today/yesterday (the screen shows a word); [date] is always the formatted date. */
data class DayTitle(val relative: RelativePeriod?, val date: String)

/**
 * The top bar's two lines: the word of [relative], or [title] when the period has none, and
 * [detail] under it: the whole date under a word, what the title leaves out under a date, null
 * when it leaves out nothing.
 */
data class BarTitle(val relative: RelativePeriod?, val title: String, val detail: String?) {
    /** The first line: the period's name, or its date. */
    @Composable
    @ReadOnlyComposable
    fun firstLine(): String = relative?.let { stringResource(it.word) } ?: title
}

object PeriodTitles {
    fun day(date: LocalDate, today: LocalDate, locale: Locale = Format.locale()): DayTitle {
        val skeleton =
            if (date.year == today.year) DateSkeleton.DAY_TITLE else DateSkeleton.DAY_TITLE_YEAR
        return DayTitle(relativeDay(date, today), Format.date(date, skeleton, locale))
    }

    private fun relativeDay(date: LocalDate, today: LocalDate): RelativePeriod? = when (date) {
        today -> RelativePeriod.Today
        today.minusDays(1) -> RelativePeriod.Yesterday
        else -> null
    }

    /** The bar over a day's data. */
    fun dayBar(date: LocalDate, today: LocalDate, locale: Locale = Format.locale()): BarTitle {
        val relative = relativeDay(date, today)
        val title =
            if (date.year == today.year) DateSkeleton.DAY_MONTH else DateSkeleton.DAY_MONTH_YEAR
        val detail =
            if (relative != null) DateSkeleton.WHOLE_WEEKDAY_DAY_MONTH else DateSkeleton.WEEKDAY
        return BarTitle(
            relative,
            Format.date(date, title, locale),
            startCased(Format.date(date, detail, locale), locale),
        )
    }

    /** The bar over the data of the week from [start] to [end]. */
    fun weekBar(
        start: LocalDate,
        end: LocalDate,
        today: LocalDate,
        locale: Locale = Format.locale(),
    ): BarTitle {
        val relative = when (today) {
            in start..end -> RelativePeriod.ThisWeek
            in start.plusWeeks(1)..end.plusWeeks(1) -> RelativePeriod.LastWeek
            else -> null
        }
        val sameYear = start.year == end.year
        val range = Format.dateRange(
            start,
            end,
            if (sameYear) DateSkeleton.DAY_MONTH else DateSkeleton.DAY_MONTH_YEAR,
            locale,
        )
        val detail = when {
            relative != null -> range
            sameYear -> Format.date(start, DateSkeleton.YEAR, locale)
            else -> null
        }
        return BarTitle(relative, range, detail)
    }

    /** The bar over a month's data. */
    fun monthBar(month: YearMonth, today: LocalDate, locale: Locale = Format.locale()): BarTitle {
        val current = YearMonth.from(today)
        val relative = when (month) {
            current -> RelativePeriod.ThisMonth
            current.minusMonths(1) -> RelativePeriod.LastMonth
            else -> null
        }
        val detail = if (relative != null) DateSkeleton.MONTH_YEAR else DateSkeleton.YEAR
        fun text(skeleton: String) =
            startCased(Format.date(month.atDay(1), skeleton, locale), locale)
        return BarTitle(relative, text(DateSkeleton.MONTH), text(detail))
    }

    /**
     * A date title of every month for the periods of [kind], as wide as they get (two-digit days, a
     * year that is not the current one): the top bar takes its form from the widest of them, so the
     * form stays while the user steps. Left out is the one week a year that names two years.
     */
    fun sampleTitles(kind: PeriodKind, locale: Locale = Format.locale()): List<String> {
        val months = if (kind == PeriodKind.Week) 1..11 else 1..12
        return months.map { month ->
            val start = LocalDate.of(SAMPLE_YEAR, month, SAMPLE_DAY)
            val today = start.plusYears(2)
            when (kind) {
                PeriodKind.Day -> dayBar(start, today, locale)
                PeriodKind.Week -> weekBar(start, start.plusDays(6), today, locale)
                PeriodKind.Month -> monthBar(YearMonth.from(start), today, locale)
            }.title
        }
    }

    /** Any year and a day whose week ends in the next month; digits are equally wide. */
    private const val SAMPLE_YEAR = 2026
    private const val SAMPLE_DAY = 28

    /** A line of its own starts with a capital letter, also where day and month names have none. */
    private fun startCased(text: String, locale: Locale): String =
        text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }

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
