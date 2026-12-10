// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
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
}
