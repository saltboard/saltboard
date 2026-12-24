// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrendsPeriodTest {
    private val today = LocalDate.parse("2026-12-03") // Thursday
    private fun d(s: String) = LocalDate.parse(s)

    @Test
    fun weekPages() {
        assertEquals(0, TrendsPeriod.Week.pageOf(DateRange.isoWeek(today), today))
        assertEquals(1, TrendsPeriod.Week.pageOf(DateRange.isoWeek(d("2026-11-25")), today))
        assertEquals(DateRange.isoWeek(d("2026-11-16")), TrendsPeriod.Week.rangeForPage(2, today))
    }

    @Test
    fun monthPagesAcrossYears() {
        assertEquals(0, TrendsPeriod.Month.pageOf(DateRange.month(today), today))
        assertEquals(12, TrendsPeriod.Month.pageOf(DateRange.month(d("2025-12-15")), today))
        assertEquals(DateRange.month(d("2025-10-01")), TrendsPeriod.Month.rangeForPage(14, today))
    }

    @Test
    fun maxPageIsThreeYearsBack() {
        assertEquals(36, TrendsPeriod.Month.maxPage(today))
        val lastWeek = TrendsPeriod.Week.rangeForPage(TrendsPeriod.Week.maxPage(today), today)
        assertEquals(DateRange.isoWeek(d("2023-12-03")), lastWeek)
    }

    @Test
    fun monthPageFromEndOfMonth() {
        val endOfMonth = d("2026-12-31")
        assertEquals(
            DateRange.month(d("2026-11-01")),
            TrendsPeriod.Month.rangeForPage(1, endOfMonth),
        )
    }

    private fun week(date: String) = DateRange.isoWeek(d(date))

    private fun month(date: String) = DateRange.month(d(date))

    private fun counterpart(
        range: DateRange,
        today: LocalDate = this.today,
        lastWeek: DateRange? = null,
    ) = TrendsPeriod.counterpart(range, today, lastWeek)

    @Test
    fun aRangeKnowsItsLength() {
        assertEquals(TrendsPeriod.Week, TrendsPeriod.of(week("2026-12-28")))
        assertEquals(TrendsPeriod.Month, TrendsPeriod.of(month("2026-02-01")))
    }

    @Test
    fun aWeekLeadsToTheMonthOfMostOfItsDays() {
        assertEquals(month("2026-11-01"), counterpart(week("2026-11-18")))
        // Weeks over the end of a month: 4, 5, 7 and 4 of their days are in the month they lead to.
        assertEquals(month("2026-10-01"), counterpart(week("2026-10-01")))
        assertEquals(month("2026-07-01"), counterpart(week("2026-07-01")))
        assertEquals(month("2025-12-01"), counterpart(week("2025-12-28")))
        assertEquals(month("2026-01-01"), counterpart(week("2026-01-01")))
        // Every week of three years: at least four of its days are in the month.
        var monday = d("2024-01-01")
        while (monday.isBefore(d("2026-11-30"))) {
            val week = DateRange.isoWeek(monday)
            val month = counterpart(week)
            assertTrue("$week in $month", week.days().count { it in month } >= 4)
            monday = monday.plusWeeks(1)
        }
    }

    /** "This week" and "This month" belong together, also where the week's Thursday does not. */
    @Test
    fun theCurrentPeriodsBelongTogether() {
        listOf("2026-12-03", "2026-09-30", "2027-01-01", "2026-11-01").map(::d).forEach { day ->
            val week = DateRange.isoWeek(day)
            val month = DateRange.month(day)
            assertEquals("$day", month, counterpart(week, today = day))
            assertEquals("$day", week, counterpart(month, today = day))
            assertEquals("$day", week, counterpart(month, today = day, lastWeek = week))
        }
    }

    @Test
    fun aMonthLeadsBackToTheWeekShownBefore() {
        val shown = week("2026-10-07")
        assertEquals(shown, counterpart(month("2026-10-01"), lastWeek = shown))
        // Also in the running month.
        val earlier = week("2026-11-01")
        assertEquals(month("2026-10-01"), counterpart(earlier))
        val first = week("2026-12-01")
        assertEquals(first, counterpart(month("2026-12-01"), d("2026-12-20"), lastWeek = first))
        // Another month since: that month's own week.
        assertEquals(week("2026-08-24"), counterpart(month("2026-08-01"), lastWeek = shown))
        assertEquals(week("2026-12-03"), counterpart(month("2026-12-01"), lastWeek = shown))
    }

    @Test
    fun anOlderMonthLeadsToItsLastFullWeek() {
        // August 2026 ends on a Monday, May 2026 on a Sunday, February 2027 is four weeks.
        assertEquals(week("2026-08-24"), counterpart(month("2026-08-01")))
        assertEquals(week("2026-05-25"), counterpart(month("2026-05-01")))
        assertEquals(week("2027-02-22"), counterpart(month("2027-02-01"), d("2027-03-20")))
        // And that week leads back to the month.
        (1..30L).map { DateRange.month(today.minusMonths(it)) }.forEach { month ->
            val week = counterpart(month)
            assertTrue("$week in $month", week.days().all { it in month })
            assertEquals(month, counterpart(week))
        }
    }

    @Test
    fun theOtherLengthNeverLeavesTheThreeYears() {
        val oldest = today.minusYears(3)
        assertEquals(DateRange.month(oldest), counterpart(DateRange.isoWeek(oldest)))
        val weekOfOldestMonth = counterpart(DateRange.month(oldest))
        val page = TrendsPeriod.Week.pageOf(weekOfOldestMonth, today)
        assertTrue(page <= TrendsPeriod.Week.maxPage(today))
        // The last full week of the oldest month starts before the limit and holds it.
        val late = d("2026-12-30")
        assertEquals(week("2023-12-30"), counterpart(month("2023-12-01"), today = late))
    }
}
