// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.MeHistoryPart
import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchItem
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class PrefetchPlannerTest {
    private val today = LocalDate.parse("2026-12-03") // Thursday

    private fun days(focus: LocalDate, metered: Boolean = false) =
        PrefetchPlanner.plan(PrefetchFocus.Day(focus), today, metered)
            .filterIsInstance<PrefetchItem.Day>()
            .map { it.date }

    /** The app's rules (neighbours on). */
    private val withNeighbours = PrefetchRules.App

    private fun week(date: String) = DateRange.isoWeek(LocalDate.parse(date))

    private fun month(date: String) = DateRange.month(LocalDate.parse(date))

    /**
     * Opening the app warms, in order, the days, the current and previous week and the
     * current and previous month, each with its comparison period; nothing after the months.
     */
    @Test
    fun todayWarmsDaysThenWeeksThenMonths() {
        val items = PrefetchPlanner.plan(PrefetchFocus.Day(today), today, metered = false)
        assertEquals(
            listOf(
                PrefetchItem.Day(today.minusDays(1)),
                PrefetchItem.Day(today.minusDays(2)),
                PrefetchItem.Day(today.minusDays(3)),
                PrefetchItem.Period(week("2026-11-30"), week("2026-11-23")),
                PrefetchItem.Period(week("2026-11-23"), week("2026-11-16")),
                PrefetchItem.Period(month("2026-12-01"), month("2026-11-01")),
                PrefetchItem.Period(month("2026-11-01"), month("2026-10-01")),
            ),
            items,
        )
    }

    /** Mobile data: days ±1 and the current week and month only. */
    @Test
    fun meteredWarmsTheNearestDaysAndTheCurrentPeriodsOnly() {
        val d = LocalDate.parse("2026-11-20")
        assertEquals(
            listOf(
                PrefetchItem.Day(d.minusDays(1)),
                PrefetchItem.Day(d.plusDays(1)),
                PrefetchItem.Period(week("2026-11-30"), week("2026-11-23")),
                PrefetchItem.Period(month("2026-12-01"), month("2026-11-01")),
            ),
            PrefetchPlanner.plan(PrefetchFocus.Day(d), today, metered = true),
        )
    }

    @Test
    fun weekAndMonthPrefetchTheirNeighbours() {
        val pastWeek = PrefetchFocus.Period(week("2026-11-18"), PeriodKind.Week)
        assertEquals(
            listOf(
                PrefetchItem.Period(week("2026-11-09"), week("2026-11-02")),
                PrefetchItem.Period(week("2026-11-23"), week("2026-11-16")),
            ),
            PrefetchPlanner.plan(pastWeek, today, metered = false),
        )
        val pastMonth = PrefetchFocus.Period(month("2026-10-01"), PeriodKind.Month)
        assertEquals(
            listOf(
                PrefetchItem.Period(month("2026-09-01"), month("2026-08-01")),
                PrefetchItem.Period(month("2026-11-01"), month("2026-10-01")),
            ),
            PrefetchPlanner.plan(pastMonth, today, metered = false),
        )
        // Metered: the previous period only.
        assertEquals(
            listOf(PrefetchItem.Period(month("2026-09-01"), month("2026-08-01"))),
            PrefetchPlanner.plan(pastMonth, today, metered = true),
        )
    }

    /**
     * Trends also prefetches what a tap on the other length opens, after the neighbours: the month
     * of the shown week (or the week of the month), with its comparison period. Not on mobile data.
     */
    @Test
    fun trendsPrefetchesTheOtherLengthLast() {
        val week = PrefetchFocus.Period(
            week("2026-10-14"),
            PeriodKind.Week,
            otherLength = month("2026-10-01"),
        )
        assertEquals(
            listOf(
                PrefetchItem.Period(week("2026-10-05"), week("2026-09-28")),
                PrefetchItem.Period(week("2026-10-19"), week("2026-10-12")),
                PrefetchItem.Period(month("2026-10-01"), month("2026-09-01")),
            ),
            PrefetchPlanner.plan(week, today, metered = false),
        )
        val month = PrefetchFocus.Period(
            month("2026-10-01"),
            PeriodKind.Month,
            otherLength = week("2026-10-19"),
        )
        assertEquals(
            PrefetchItem.Period(week("2026-10-19"), week("2026-10-12")),
            PrefetchPlanner.plan(month, today, metered = false).last(),
        )
        listOf(week, month).forEach { focus ->
            val alone = focus.copy(otherLength = null)
            assertEquals(
                PrefetchPlanner.plan(alone, today, metered = true),
                PrefetchPlanner.plan(focus, today, metered = true),
            )
            assertEquals(
                PrefetchPlanner.plan(alone, today, metered = false),
                PrefetchPlanner.plan(
                    focus,
                    today,
                    metered = false,
                    PrefetchRules.App.copy(otherLength = false),
                ),
            )
        }
    }

    @Test
    fun scopeIsConfigurable() {
        val d = LocalDate.parse("2026-11-20")
        val small = PrefetchRules.App.copy(
            dayRadius = 1,
            warmPeriods = setOf(PeriodKind.Week),
            warmPreviousPeriods = 0,
            meteredWarmPeriods = emptySet(),
            periodNeighbours = emptySet(),
            meteredPeriodNeighbours = emptySet(),
        )
        assertEquals(
            listOf(
                PrefetchItem.Day(d.minusDays(1)),
                PrefetchItem.Day(d.plusDays(1)),
                PrefetchItem.Period(week("2026-11-30"), week("2026-11-23")),
            ),
            PrefetchPlanner.plan(PrefetchFocus.Day(d), today, metered = false, small),
        )
        assertEquals(
            emptyList<PrefetchItem>(),
            PrefetchPlanner.plan(PrefetchFocus.Day(d), today, metered = true, small)
                .filterIsInstance<PrefetchItem.Period>(),
        )
        val pastWeek = PrefetchFocus.Period(week("2026-11-18"), PeriodKind.Week)
        assertEquals(
            emptyList<PrefetchItem>(),
            PrefetchPlanner.plan(pastWeek, today, metered = false, small),
        )
    }

    @Test
    fun daysAreNearestFirstPastBeforeFuture() {
        val d = LocalDate.parse("2026-11-20")
        assertEquals(
            listOf(
                d.minusDays(1),
                d.plusDays(1),
                d.minusDays(2),
                d.plusDays(2),
                d.minusDays(3),
                d.plusDays(3),
            ),
            days(d),
        )
    }

    @Test
    fun neverDaysAfterToday() {
        assertEquals(
            listOf(today.minusDays(1), today.minusDays(2), today.minusDays(3)),
            days(today),
        )
        assertEquals(
            listOf(today.minusDays(2), today, today.minusDays(3), today.minusDays(4)),
            days(today.minusDays(1)),
        )
    }

    @Test
    fun neverBeforeTheHistoryLimit() {
        val oldest = today.minusYears(3)
        assertEquals(
            listOf(oldest.plusDays(1), oldest.plusDays(2), oldest.plusDays(3)),
            days(oldest),
        )
    }

    @Test
    fun meteredKeepsOnlyTheNearestDays() {
        val d = LocalDate.parse("2026-11-20")
        assertEquals(listOf(d.minusDays(1), d.plusDays(1)), days(d, metered = true))
    }

    @Test
    fun weekPrefetchesThePreviousWeekThenTheNextOne() {
        val week = DateRange.isoWeek(LocalDate.parse("2026-11-18")) // 16..22 Nov
        val items = PrefetchPlanner.plan(
            PrefetchFocus.Period(week, PeriodKind.Week),
            today,
            metered = false,
            withNeighbours,
        )
        assertEquals(
            listOf(
                PrefetchItem.Period(
                    DateRange.isoWeek(LocalDate.parse("2026-11-09")),
                    DateRange.isoWeek(LocalDate.parse("2026-11-02")),
                ),
                PrefetchItem.Period(DateRange.isoWeek(LocalDate.parse("2026-11-23")), week),
            ),
            items,
        )
    }

    @Test
    fun currentPeriodHasNoFutureNeighbour() {
        val week = DateRange.isoWeek(today)
        val items = PrefetchPlanner.plan(
            PrefetchFocus.Period(week, PeriodKind.Week),
            today,
            metered = false,
            withNeighbours,
        )
        assertEquals(1, items.size)
        val month = DateRange.month(today)
        val months = PrefetchPlanner.plan(
            PrefetchFocus.Period(month, PeriodKind.Month),
            today,
            metered = false,
            withNeighbours,
        )
        assertEquals(
            listOf(
                PrefetchItem.Period(
                    DateRange.month(LocalDate.parse("2026-11-01")),
                    DateRange.month(LocalDate.parse("2026-10-01")),
                ),
            ),
            months,
        )
    }

    @Test
    fun meteredKeepsOnlyThePreviousPeriod() {
        val week = DateRange.isoWeek(LocalDate.parse("2026-11-18"))
        assertEquals(
            listOf(
                PrefetchItem.Period(
                    DateRange.isoWeek(LocalDate.parse("2026-11-09")),
                    DateRange.isoWeek(LocalDate.parse("2026-11-02")),
                ),
            ),
            PrefetchPlanner.plan(
                PrefetchFocus.Period(week, PeriodKind.Week),
                today,
                metered = true,
                withNeighbours,
            ),
        )
    }

    @Test
    fun monthShiftKeepsCalendarMonths() {
        val jan = DateRange.month(LocalDate.parse("2027-01-15"))
        assertEquals(
            DateRange.month(LocalDate.parse("2026-12-01")),
            PrefetchPlanner.shift(jan, PeriodKind.Month, -1),
        )
        assertEquals(
            DateRange.month(LocalDate.parse("2027-02-01")),
            PrefetchPlanner.shift(jan, PeriodKind.Month, 1),
        )
    }

    /**
     * A metric detail prefetches only its own request of the days next to the shown one (#142):
     * the day before, then the day after, and no warm-up of weeks or months.
     */
    @Test
    fun aMetricDetailPrefetchesItsRequestOfTheNeighbouringDaysOnly() {
        val d = LocalDate.parse("2026-11-20")
        val focus = PrefetchFocus.MetricDay(d, DayCalls.hrv)
        val expected = listOf(
            PrefetchItem.DayPart(d.minusDays(1), DayCalls.hrv),
            PrefetchItem.DayPart(d.plusDays(1), DayCalls.hrv),
        )
        assertEquals(expected, PrefetchPlanner.plan(focus, today, metered = false))
        assertEquals(expected, PrefetchPlanner.plan(focus, today, metered = true))
    }

    /** The metric detail's neighbours keep the day limits: never after today or before 3 years. */
    @Test
    fun aMetricDetailNeverPrefetchesAfterTodayOrBeforeTheHistoryLimit() {
        assertEquals(
            listOf(PrefetchItem.DayPart(today.minusDays(1), DayCalls.sleep)),
            PrefetchPlanner.plan(PrefetchFocus.MetricDay(today, DayCalls.sleep), today, false),
        )
        val oldest = today.minusYears(PrefetchRules.App.historyYears)
        assertEquals(
            listOf(PrefetchItem.DayPart(oldest.plusDays(1), DayCalls.sleep)),
            PrefetchPlanner.plan(PrefetchFocus.MetricDay(oldest, DayCalls.sleep), today, false),
        )
    }

    /** The radius is a rule: a wider one takes the nearest days first, the past first. */
    @Test
    fun aMetricDetailFollowsItsRadiusRule() {
        val d = LocalDate.parse("2026-11-20")
        val rules = PrefetchRules(metricDayRadius = 2)
        assertEquals(
            listOf(d.minusDays(1), d.plusDays(1), d.minusDays(2), d.plusDays(2)),
            PrefetchPlanner.plan(PrefetchFocus.MetricDay(d, DayCalls.summary), today, false, rules)
                .map { (it as PrefetchItem.DayPart).date },
        )
    }

    /**
     * Behind Me the usual years of VO2max come a year at a time, newest block first; nothing on
     * mobile data, and nothing when the years are read.
     */
    @Test
    fun meReadsTheUsualYearsOneByOneOnWifiOnly() {
        val readFrom = Vo2Blocks.startOf(today.minusDays(200))
        val focus = PrefetchFocus.Vo2Years(readFrom)
        val item = PrefetchPlanner.plan(focus, today, metered = false).single()
        val blocks = (item as PrefetchItem.Vo2Years).blocks
        assertEquals(readFrom.minusDays(1), blocks.first().endInclusive)
        assertEquals(readFrom.minusDays(Vo2Blocks.EMPTY_YEAR_DAYS), blocks.last().start)
        blocks.zipWithNext().forEach { (newer, older) ->
            assertEquals(newer.start.minusDays(1), older.endInclusive)
        }
        assertEquals(emptyList<PrefetchItem>(), PrefetchPlanner.plan(focus, today, metered = true))
        // The last year ends where the usual history begins.
        val nearEnd = PrefetchFocus.Vo2Years(Vo2Blocks.usualStart(today).plusDays(56))
        val last = PrefetchPlanner.plan(nearEnd, today, metered = false).single()
        assertEquals(2, (last as PrefetchItem.Vo2Years).blocks.size)
        val read = PrefetchFocus.Vo2Years(Vo2Blocks.usualStart(today))
        assertEquals(emptyList<PrefetchItem>(), PrefetchPlanner.plan(read, today, metered = false))
    }

    @Test
    fun meReadsItsPastOnWifiOnly() = MeHistoryPart.entries.forEach { part ->
        val focus = PrefetchFocus.MeHistory(part)
        val items = PrefetchPlanner.plan(focus, today, metered = false)
        assertEquals(listOf(PrefetchItem.MeHistory(part, today)), items)
        assertEquals(emptyList<PrefetchItem>(), PrefetchPlanner.plan(focus, today, metered = true))
    }
}
