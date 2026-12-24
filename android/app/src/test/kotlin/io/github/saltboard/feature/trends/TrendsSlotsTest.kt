// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The small bars of a tile: a day each in a week, a calendar week each in a month ([slots]). */
class TrendsSlotsTest {
    private val eps = 1e-9

    private fun summary(period: TrendsPeriod, range: DateRange, today: LocalDate) =
        TrendsSamples.summary(period, TrendsSamples.parts(period, range, today), today)

    @Test
    fun aWeekKeepsItsSevenDays() {
        val week = summary(TrendsPeriod.Week, TrendsSamples.runningWeek, TrendsSamples.today)
        val perDay = listOf(1.0, null, 3.0, 4.0, null, null, null)
        assertEquals(perDay, slots(week, perDay, averaged = true))
    }

    @Test
    fun aMonthHasASlotForEachOfItsWeeks() {
        // November 2026 begins on a Sunday: weeks of 1, 7, 7, 7, 7 and 1 day.
        val month = summary(TrendsPeriod.Month, TrendsSamples.closedMonth, TrendsSamples.today)
        val ones = List<Double?>(30) { 1.0 }
        assertEquals(listOf(1.0, 7.0, 7.0, 7.0, 7.0, 1.0), slots(month, ones, averaged = false))
        assertEquals(List(6) { 1.0 }, slots(month, ones, averaged = true))
    }

    @Test
    fun anUnfinishedTodayDoesNotPullItsWeekDown() {
        // Tuesday 1 to Thursday 3 December.
        val month = summary(TrendsPeriod.Month, TrendsSamples.runningMonth, TrendsSamples.today)
        val perDay = List(31) { listOf(10.0, 20.0, 1.0).getOrNull(it) }
        val averages = slots(month, perDay, averaged = true)
        assertEquals(5, averages.size)
        assertEquals(15.0, averages[0]!!, eps)
        assertNull(averages[1])
        assertEquals(31.0, slots(month, perDay, averaged = false)[0]!!, eps)
        // Alone in its week, today is all there is.
        val first = LocalDate.parse("2026-12-01")
        val start = summary(TrendsPeriod.Month, TrendsSamples.runningMonth, first)
        val onlyToday = List(31) { if (it == 0) 10.0 else null }
        assertEquals(10.0, slots(start, onlyToday, averaged = true)[0]!!, eps)
    }
}
