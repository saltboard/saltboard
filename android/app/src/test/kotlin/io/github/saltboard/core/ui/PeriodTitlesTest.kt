// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeriodTitlesTest {
    private val locale = Locale.ENGLISH
    private val today = LocalDate.parse("2026-12-03")
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun dayRelativeAndDates() {
        assertEquals(
            DayTitle(RelativePeriod.Today, "Thu, 3 Dec"),
            PeriodTitles.day(today, today, locale),
        )
        assertEquals(
            RelativePeriod.Yesterday,
            PeriodTitles.day(d("2026-12-02"), today, locale).relative,
        )
        val other = PeriodTitles.day(d("2026-11-25"), today, locale)
        assertNull(other.relative)
        assertEquals("Wed, 25 Nov", other.date)
    }

    /** The top bar takes its form from these, so they are the long ones of each kind. */
    @Test
    fun theSampleTitlesAreTheWideOnesOfEveryMonth() {
        val days = PeriodTitles.sampleTitles(PeriodKind.Day, locale)
        assertEquals(12, days.size)
        assertEquals("28 Sep 2026", days[8])
        val weeks = PeriodTitles.sampleTitles(PeriodKind.Week, locale)
        assertEquals("28 Sep – 4 Oct", weeks[8])
        assertEquals("28 Nov – 4 Dec", weeks.last())
        val months = PeriodTitles.sampleTitles(PeriodKind.Month, locale)
        assertEquals(12, months.size)
        assertEquals("September", months[8])
    }

    @Test
    fun dayAddsYearOutsideCurrentYear() {
        assertEquals("Wed, 3 Dec 2025", PeriodTitles.day(d("2025-12-03"), today, locale).date)
    }

    @Test
    fun yesterdayAcrossNewYear() {
        val newYear = d("2027-01-01")
        val title = PeriodTitles.day(d("2026-12-31"), newYear, locale)
        assertEquals(RelativePeriod.Yesterday, title.relative)
        assertEquals("Thu, 31 Dec 2026", title.date)
    }

    @Test
    fun weekInCurrentYear() {
        assertEquals(
            "30 Nov – 6 Dec",
            PeriodTitles.week(d("2026-11-30"), d("2026-12-06"), today, locale),
        )
        assertEquals(
            "7 – 13 Dec",
            PeriodTitles.week(d("2026-12-07"), d("2026-12-13"), today, locale),
        )
    }

    @Test
    fun weekInOtherYear() {
        assertEquals(
            "1 – 7 Dec 2025",
            PeriodTitles.week(d("2025-12-01"), d("2025-12-07"), today, locale),
        )
    }

    @Test
    fun weekSpanningYearsShowsBothYears() {
        assertEquals(
            "29 Dec 2025 – 4 Jan 2026",
            PeriodTitles.week(d("2025-12-29"), d("2026-01-04"), d("2026-01-02"), locale),
        )
        assertEquals(
            "28 Dec 2026 – 3 Jan 2027",
            PeriodTitles.week(d("2026-12-28"), d("2027-01-03"), today, locale),
        )
    }

    @Test
    fun monthCurrentAndOtherYear() {
        assertEquals("December", PeriodTitles.month(YearMonth.of(2026, 12), today, locale))
        assertEquals("October 2025", PeriodTitles.month(YearMonth.of(2025, 10), today, locale))
    }

    @Test
    fun theDayBarNamesTheDayAndGivesTheWholeDateUnderIt() {
        assertEquals(
            BarTitle(RelativePeriod.Today, "3 Dec", "Thursday, 3 Dec"),
            PeriodTitles.dayBar(today, today, locale),
        )
        assertEquals(
            BarTitle(RelativePeriod.Yesterday, "2 Dec", "Wednesday, 2 Dec"),
            PeriodTitles.dayBar(d("2026-12-02"), today, locale),
        )
        assertEquals(
            BarTitle(null, "25 Nov", "Wednesday"),
            PeriodTitles.dayBar(d("2026-11-25"), today, locale),
        )
        assertEquals(
            BarTitle(null, "3 Dec 2025", "Wednesday"),
            PeriodTitles.dayBar(d("2025-12-03"), today, locale),
        )
    }

    private fun weekBar(start: String, now: LocalDate = today) =
        PeriodTitles.weekBar(d(start), d(start).plusDays(6), now, locale)

    @Test
    fun theWeekBarKeepsTheYearUnderAnOlderWeek() {
        assertEquals(
            BarTitle(RelativePeriod.ThisWeek, "30 Nov – 6 Dec", "30 Nov – 6 Dec"),
            weekBar("2026-11-30"),
        )
        assertEquals(RelativePeriod.LastWeek, weekBar("2026-11-23").relative)
        assertEquals(BarTitle(null, "16 – 22 Nov", "2026"), weekBar("2026-11-16"))
        assertEquals(BarTitle(null, "1 – 7 Dec", "2025"), weekBar("2025-12-01"))
        // Both years stand in the title: there is nothing left for the second line.
        assertEquals(BarTitle(null, "29 Dec 2025 – 4 Jan 2026", null), weekBar("2025-12-29"))
    }

    @Test
    fun theMonthBarStartsWithACapitalLetterInEveryLanguage() {
        val polish = Locale.forLanguageTag("pl")
        val now = LocalDate.parse("2026-12-23")
        fun bar(month: String) = PeriodTitles.monthBar(YearMonth.parse(month), now, polish)
        assertEquals(
            BarTitle(RelativePeriod.ThisMonth, "Grudzień", "Grudzień 2026"),
            bar("2026-12"),
        )
        assertEquals(RelativePeriod.LastMonth, bar("2026-11").relative)
        assertEquals(BarTitle(null, "Październik", "2025"), bar("2025-10"))
    }
}
