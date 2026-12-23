// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.BodyBatteryEventV2
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.CaloriesV2
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.SleepScore
import io.github.saltboard.data.model.SleepScores
import io.github.saltboard.data.model.StressV2
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.d
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.prevWeek
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.snapshot
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.summarize
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.week
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests of #303: the change lines of Week and Month compare completed days only, so an
 * unfinished today never reads as a fall; totals, averages and charts still show it. Synthetic
 * values: a completed day is 20 % above the same day of the period before, and today has hardly
 * begun.
 */
class TrendsComparisonTest {
    private val eps = 1e-9
    private val wednesday = d("2026-11-25")

    /** A day whose day metrics all follow [size] (1.0 = a usual whole day). */
    private fun day(date: LocalDate, size: Double, charge: Int? = 40) = DailySummaryV2(
        calendarDate = "$date",
        movement = MovementV2(
            steps = GoalValueV2(
                value = 10_000 * size,
                goal = 10_000.0,
                distanceInMeters = 8_000 * size,
            ),
        ),
        calories = CaloriesV2(burnedActive = 500 * size),
        heartRate = HeartRateV2(restingValue = (50 * size).toInt()),
        intensityMinutes = IntensityMinutesV2(goal = 150, moderate = (20 * size).toInt()),
        stress = StressV2(avgLevel = (30 * size).toInt()),
        bodyBattery = BodyBatteryV2(
            maxValue = (70 * size).toInt(),
            minValue = 10,
            activityEvents = charge?.let { listOf(BodyBatteryEventV2("SLEEP", it)) },
        ),
    )

    /** The days of [range] up to [today]: [size] each, today only a tenth of a usual day. */
    private fun days(range: DateRange, today: LocalDate, size: Double) =
        range.days().filter { !it.isAfter(today) }
            .map { day(it, if (it == today) 0.1 else size) }

    private fun page(
        period: TrendsPeriod,
        range: DateRange,
        today: LocalDate,
        baseline: List<DailySummaryV2>? = null,
    ): TrendsSummary {
        val previous = period.previous(range)
        return summarize(
            period,
            snapshot(range, days(range, today, size = 1.2)),
            snapshot(previous, days(previous, today, size = 1.0)),
            baseline,
            today,
        )
    }

    private fun dayChanges(s: TrendsSummary): List<Change?> = listOf(
        s.steps.change,
        s.distance.change,
        s.activeKcal.change,
        s.restingHr.change,
        s.stress.change,
        s.bodyBattery.change,
    )

    @Test
    fun anUnfinishedTodayIsNotAFall() {
        val s = page(TrendsPeriod.Week, week, wednesday)
        assertEquals(20.0, s.steps.change!!.delta, eps)
        dayChanges(s).forEachIndexed { i, change ->
            assertEquals("change $i", Direction.Up, change!!.direction)
        }
        assertEquals(10.0, s.restingHr.change!!.delta, eps)
        assertEquals(6.0, s.stress.change!!.delta, eps)
        assertEquals(14.0, s.bodyBattery.change!!.delta, eps)
        // The totals, the averages and the chart still show today.
        assertEquals(25_000.0, s.steps.total!!, eps)
        assertEquals(25_000.0 / 3, s.steps.dailyAverage!!, eps)
        assertEquals(1_000.0, s.steps.perDay[2]!!, eps)
    }

    @Test
    fun aRunningWeekComparesWithTheSameWeekdays() {
        // The weekend of the week before was twice as active: not comparable on a Wednesday.
        val before = prevWeek.days().mapIndexed { i, date -> day(date, if (i < 5) 1.0 else 2.0) }
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, days(week, wednesday, size = 1.2)),
            snapshot(prevWeek, before),
            null,
            wednesday,
        )
        assertEquals(20.0, s.steps.change!!.delta, eps)
    }

    @Test
    fun theFirstDayHasNoDayComparison() {
        val usual = (1L..28L).map { day(week.start.minusDays(it), size = 1.0) }
        val monday = page(TrendsPeriod.Week, week, week.start, usual)
        val december = DateRange.month(d("2026-12-01"))
        val first = page(TrendsPeriod.Month, december, december.start, usual)
        for (s in listOf(monday, first)) {
            dayChanges(s).forEachIndexed { i, change -> assertNull("change $i", change) }
            assertNull(s.intensity.change)
            assertNull(s.steps.changeVsBaseline)
            assertNull(s.restingHr.changeVsBaseline)
            assertFalse(s.comparesDays)
            // What is there still shows.
            assertEquals(1_000.0, s.steps.total!!, eps)
            assertEquals(10_000.0, s.steps.baseline!!, eps)
            // The night that ended today is complete.
            assertNotNull(s.bodyBattery.chargeChange)
        }
    }

    @Test
    fun theFirstDayWaitsForNoDayComparison() {
        val s = TrendsAggregator.summarize(
            TrendsPeriod.Week,
            TrendsParts(
                current = snapshot(week, days(week, week.start, size = 1.0)),
                previous = PeriodParts(prevWeek),
            ),
            week.start,
        )
        assertFalse(s.steps.changePending)
        assertFalse(s.distance.changePending)
        assertFalse(s.restingHr.changePending)
        assertFalse(s.bodyBattery.changePending)
        assertTrue(s.bodyBattery.chargeChangePending)
        // The "usual" value itself still loads.
        assertTrue(s.steps.baselinePending)
        assertFalse(CardShape.Steps.fitting(s).change)
        assertTrue(CardShape.Sleep.fitting(s).change)
        assertTrue(CardShape.Hrv.fitting(s).change)
    }

    @Test
    fun onTheLastDayTodayIsStillLeftOut() {
        val sunday = page(TrendsPeriod.Week, week, week.endInclusive)
        assertEquals(20.0, sunday.steps.change!!.delta, eps)
        // A running week's total is not compared with a full one.
        assertNull(sunday.intensity.change)
        val november = DateRange.month(d("2026-11-01"))
        val last = page(TrendsPeriod.Month, november, november.endInclusive)
        assertEquals(20.0, last.steps.change!!.delta, eps)
    }

    @Test
    fun aRunningMonthComparesTheSameFirstDays() {
        val march = DateRange.month(d("2026-03-01"))
        val february = TrendsPeriod.Month.previous(march)
        // The first ten days of February were usual ones, the rest twice as active.
        val before = february.days().map { day(it, if (it.dayOfMonth <= 10) 1.0 else 2.0) }
        fun on(today: String) = summarize(
            TrendsPeriod.Month,
            snapshot(march, days(march, d(today), size = 1.2)),
            snapshot(february, before),
            null,
            d(today),
        )
        val eleventh = on("2026-03-11")
        assertEquals(20.0, eleventh.steps.change!!.delta, eps)
        assertEquals(20.0, eleventh.intensity.change!!.delta, eps)
        // 30 completed days against the 28 that February has.
        val last = on("2026-03-31")
        val februaryMean = (10 * 1.0 + 18 * 2.0) / 28
        assertEquals((1.2 / februaryMean - 1) * 100, last.steps.change!!.delta, 1e-6)
    }

    @Test
    fun aPastPeriodComparesWholeWithWhole() {
        val before = prevWeek.days().mapIndexed { i, date -> day(date, if (i < 6) 1.0 else 8.0) }
        val after = week.endInclusive.plusDays(1)
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, week.days().map { day(it, size = 1.0) }),
            snapshot(prevWeek, before),
            null,
            after,
        )
        assertEquals(-50.0, s.steps.change!!.delta, eps)
        assertEquals(-50.0, s.intensity.change!!.delta, eps)
    }

    @Test
    fun yourUsualIsComparedWithCompletedDaysToo() {
        val usual = (1L..28L).map { day(week.start.minusDays(it), size = 1.0) }
        val s = page(TrendsPeriod.Week, week, wednesday, usual)
        assertEquals(20.0, s.steps.changeVsBaseline!!.delta, eps)
        assertEquals(10.0, s.restingHr.changeVsBaseline!!.delta, eps)
        assertEquals(6.0, s.stress.changeVsBaseline!!.delta, eps)
    }

    private fun night(date: LocalDate, hours: Double, score: Int?) = DailySleep(
        calendarDate = "$date",
        sleepTimeSeconds = (hours * 3600).toInt(),
        sleepScores = score?.let { SleepScores(overall = SleepScore(value = it)) },
    )

    private fun hrv(date: LocalDate, value: Int) =
        HrvSummary(calendarDate = "$date", lastNightAvg = value)

    @Test
    fun theNightThatEndsTodayCountsOnceItIsThere() {
        val before = prevWeek.days().mapIndexed { i, date -> night(date, 7.0 + i, 70 + i) }
        val hrvBefore = prevWeek.days().mapIndexed { i, date -> hrv(date, 40 + 10 * i) }
        fun s(nights: Int) = summarize(
            TrendsPeriod.Week,
            snapshot(
                week,
                sleep = week.days().take(nights).map { night(it, 9.0, 80) },
                hrv = week.days().take(nights).map { hrv(it, 60) },
            ),
            snapshot(prevWeek, sleep = before, hrv = hrvBefore),
            null,
            wednesday,
        )
        // Mon–Wed: 9 h against (7 + 8 + 9) / 3; 60 ms against (40 + 50 + 60) / 3.
        val withTonight = s(nights = 3)
        assertEquals(3_600.0, withTonight.sleep.durationChange!!.delta, eps)
        assertEquals(9.0, withTonight.sleep.scoreChange!!.delta, eps)
        assertEquals(10.0, withTonight.hrv.change!!.delta, eps)
        // Not synced yet, Mon–Tue: 9 h against 7.5 h, 60 ms against 45 ms.
        val waiting = s(nights = 2)
        assertEquals(5_400.0, waiting.sleep.durationChange!!.delta, eps)
        assertEquals(15.0, waiting.hrv.change!!.delta, eps)
    }

    @Test
    fun theOvernightChargeCountsTonightAndTheDaysHighDoesNot() {
        // A usual night, then a night of 70 after which the day has just begun.
        val shown = week.days().take(3).mapIndexed { i, date ->
            day(date, if (i == 2) 0.1 else 1.0, charge = if (i == 2) 70 else 40)
        }
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, shown),
            snapshot(prevWeek, prevWeek.days().map { day(it, size = 1.0) }),
            null,
            wednesday,
        )
        assertEquals(10.0, s.bodyBattery.chargeChange!!.delta, eps)
        assertEquals(0.0, s.bodyBattery.change!!.delta, eps)
    }

    @Test
    fun onlyTheRunningPeriodIsComparedWithTheLastOne() {
        val monday = week.endInclusive.plusDays(1)
        assertEquals(
            Reference.LastWeek,
            page(TrendsPeriod.Week, week, week.endInclusive).previousReference(),
        )
        assertEquals(
            Reference.WeekBefore,
            page(TrendsPeriod.Week, week, monday).previousReference(),
        )
        val november = DateRange.month(d("2026-11-01"))
        assertEquals(
            Reference.LastMonth,
            page(TrendsPeriod.Month, november, november.endInclusive).previousReference(),
        )
        assertEquals(
            Reference.MonthBefore,
            page(TrendsPeriod.Month, november, d("2026-12-01")).previousReference(),
        )
    }
}
