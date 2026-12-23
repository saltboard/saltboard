// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.stats

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The days a week or a month is compared on (docs/health.md §2), at the edges of both. */
class ComparableDaysTest {
    private fun d(s: String) = LocalDate.parse(s)

    private fun days(from: String, to: String) = DateRange(d(from), d(to))

    /** Mon 23 – Sun 29 Nov against Mon 16 – Sun 22 Nov. */
    private fun week(today: String, todayIsFinal: Boolean = false) = comparableDays(
        DateRange.isoWeek(d("2026-11-23")),
        DateRange.isoWeek(d("2026-11-16")),
        d(today),
        todayIsFinal,
    )

    private fun month(first: String, today: String, todayIsFinal: Boolean = false) = comparableDays(
        DateRange.month(d(first)),
        DateRange.month(d(first).minusMonths(1)),
        d(today),
        todayIsFinal,
    )

    @Test
    fun aRunningWeekComparesItsCompletedDaysWithTheSameWeekdays() {
        assertEquals(
            ComparableDays(days("2026-11-23", "2026-11-24"), days("2026-11-16", "2026-11-17")),
            week(today = "2026-11-25"),
        )
    }

    @Test
    fun theFirstDayOfAPeriodHasNothingToCompare() {
        assertNull(week(today = "2026-11-23"))
        assertNull(month("2026-12-01", today = "2026-12-01"))
    }

    @Test
    fun theLastDayOfAPeriodIsNotCompletedYet() {
        assertEquals(
            ComparableDays(days("2026-11-23", "2026-11-28"), days("2026-11-16", "2026-11-21")),
            week(today = "2026-11-29"),
        )
        assertEquals(
            ComparableDays(days("2026-11-01", "2026-11-29"), days("2026-10-01", "2026-10-29")),
            month("2026-11-01", today = "2026-11-30"),
        )
    }

    @Test
    fun aPastPeriodComparesWholeWithWhole() {
        val whole =
            ComparableDays(days("2026-11-23", "2026-11-29"), days("2026-11-16", "2026-11-22"))
        // From the day after its end on.
        assertEquals(whole, week(today = "2026-11-30"))
        assertEquals(whole, week(today = "2026-12-25"))
        // February against all 31 days of January.
        assertEquals(
            ComparableDays(days("2026-02-01", "2026-02-28"), days("2026-01-01", "2026-01-31")),
            month("2026-02-01", today = "2026-03-01"),
        )
    }

    @Test
    fun aLongerMonthComparesWithAllOfAShorterOne() {
        val february = days("2026-02-01", "2026-02-28")
        assertEquals(
            ComparableDays(days("2026-03-01", "2026-03-28"), february),
            month("2026-03-01", today = "2026-03-29"),
        )
        assertEquals(
            ComparableDays(days("2026-03-01", "2026-03-30"), february),
            month("2026-03-01", today = "2026-03-31"),
        )
        // A leap February has its 29th.
        assertEquals(
            days("2028-02-01", "2028-02-29"),
            month("2028-03-01", today = "2028-03-31")!!.previous,
        )
    }

    @Test
    fun aFinalTodayCountsAsCompleted() {
        assertEquals(
            ComparableDays(days("2026-11-23", "2026-11-23"), days("2026-11-16", "2026-11-16")),
            week(today = "2026-11-23", todayIsFinal = true),
        )
        // On the last day the period is whole, so it is compared as it will be tomorrow.
        assertEquals(week(today = "2026-11-30"), week(today = "2026-11-29", todayIsFinal = true))
        assertEquals(
            days("2026-01-01", "2026-01-31"),
            month("2026-02-01", today = "2026-02-28", todayIsFinal = true)!!.previous,
        )
    }

    @Test
    fun aPeriodThatHasNotStartedHasNothingToCompare() {
        assertNull(week(today = "2026-11-20", todayIsFinal = true))
    }
}
