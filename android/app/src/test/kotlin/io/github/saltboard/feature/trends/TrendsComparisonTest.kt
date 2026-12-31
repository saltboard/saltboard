// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests of #303: the change lines of Trends compare completed days only, so an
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

    /** The change of [kind], which the card may leave out as about the same or too weak. */
    private fun TrendsSummary.row(kind: ComparedKind): ComparedRow? =
        changes?.rows?.firstOrNull { it.kind == kind }

    @Test
    fun anUnfinishedTodayIsNotAFall() {
        val s = page(TrendsPeriod.Week, week, wednesday)
        assertEquals(20.0, s.steps.change!!.change.delta, eps)
        // Every average is that of Monday and Tuesday.
        assertEquals(Headline(12_000.0, days = 2, soFar = false), s.steps.headline)
        assertEquals(9_600.0, s.distance.headline!!.value, eps)
        assertEquals(600.0, s.activeKcal.headline!!.value, eps)
        assertEquals(60.0, s.restingHr.headline!!.value, eps)
        assertEquals(36.0, s.stress.headline!!.value, eps)
        assertEquals(84.0, s.bodyBattery.high.headline!!.value, eps)
        // The totals and the days still show today, and say so.
        assertEquals(25_000.0, s.steps.total!!, eps)
        assertTrue(s.steps.todayInTotal)
        assertEquals(1_000.0, s.steps.perDay[2]!!, eps)
        assertTrue(s.changes!!.rows.all { it.change.direction == Direction.Up })
        assertEquals(ComparedDays(DateRange(week.start, d("2026-11-24"))), s.changes.days)
    }

    /** Goal days are the completed days, and today once nothing can take the goal away. */
    @Test
    fun todayCountsAsAGoalDayOnlyOnceItHasReachedTheGoal() {
        fun on(todaySteps: Double) = summarize(
            TrendsPeriod.Week,
            snapshot(
                week,
                week.days().take(3).map { day(it, if (it == wednesday) todaySteps else 1.2) },
            ),
            null,
            null,
            wednesday,
        ).steps
        on(0.9).let {
            assertEquals(2 to 2, it.daysAtGoal to it.goalDays)
            assertFalse(it.todayAtGoal)
        }
        on(1.0).let {
            assertEquals(3 to 3, it.daysAtGoal to it.goalDays)
            assertTrue(it.todayAtGoal)
        }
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
        assertEquals(20.0, s.steps.change!!.change.delta, eps)
    }

    @Test
    fun theFirstDayShowsTodaySoFarAndComparesNothing() {
        val usual = (1L..28L).map { day(week.start.minusDays(it), size = 1.0) }
        val monday = page(TrendsPeriod.Week, week, week.start, usual)
        val december = DateRange.month(d("2026-12-01"))
        val first = page(TrendsPeriod.Month, december, december.start, usual)
        for (s in listOf(monday, first)) {
            assertNull(s.comparedDays)
            assertNull(s.changes)
            assertFalse(s.changesPending)
            assertNull(s.steps.change)
            assertNull(s.restingHr.againstUsual)
            assertEquals(Headline(1_000.0, days = 1, soFar = true), s.steps.headline)
            assertTrue(s.restingHr.headline!!.soFar)
            assertEquals(0, s.steps.goalDays)
            // What is there still shows.
            assertEquals(1_000.0, s.steps.total!!, eps)
            assertEquals(50.0, s.restingHr.usual!!, eps)
        }
    }

    @Test
    fun aPageWaitsForEveryPartItCompares() {
        val parts = TrendsParts(
            current = snapshot(week, days(week, wednesday, size = 1.0)),
            previous = PeriodParts(prevWeek),
        )
        val s = TrendsAggregator.summarize(TrendsPeriod.Week, parts, wednesday)
        assertTrue(s.steps.changePending)
        assertTrue(s.changesPending)
        assertNull(s.changes)
        // On the first day there is nothing to wait for.
        val first = TrendsAggregator.summarize(TrendsPeriod.Week, parts, week.start)
        assertFalse(first.steps.changePending)
        assertFalse(first.changesPending)
        assertTrue(s.restingHr.usualPending)
    }

    /**
     * Three rows at most, those that moved most against their own threshold, in the card's order.
     */
    @Test
    fun theCardNamesTheThreeStrongestChanges() {
        fun compared(now: Double, then: Double) = Compared(now, then, ComparedDays(week))
        val changes = PeriodChanges.of(
            mapOf(
                ComparedKind.Steps to compared(8_000.0, 10_000.0),
                ComparedKind.Sleep to compared(6.0 * 3_600, 7.0 * 3_600),
                ComparedKind.RestingHr to compared(53.0, 50.0),
                ComparedKind.Hrv to compared(50.0, 49.0),
                ComparedKind.Stress to compared(40.0, 30.0),
            ),
            week,
        )!!
        assertEquals(
            listOf(ComparedKind.Steps, ComparedKind.Sleep, ComparedKind.Stress),
            changes.rows.map { it.kind },
        )
        val quiet = PeriodChanges.of(mapOf(ComparedKind.Hrv to compared(50.0, 49.0)), week)!!
        assertTrue(quiet.rows.isEmpty())
        // Without a period before there is no card.
        val alone = Compared(50.0, null, ComparedDays(week))
        assertNull(PeriodChanges.of(mapOf(ComparedKind.Hrv to alone), week))
    }

    /** Only days worn in both weeks are compared, and only when they are at least half (#350). */
    @Test
    fun daysWithoutTheWatchAreLeftOutOfBothWeeks() {
        val thursday = d("2026-11-26")
        fun on(worn: Set<Int>, wornBefore: Set<Int>) = summarize(
            TrendsPeriod.Week,
            // Every day of this week is 20 % above the usual one; the Tuesday before was a race.
            snapshot(week, worn.map { day(week.start.plusDays(it.toLong()), 1.2) }),
            snapshot(
                prevWeek,
                prevWeek.days().mapIndexedNotNull { i, date ->
                    if (i in wornBefore) day(date, if (i == 1) 3.0 else 1.0) else null
                },
            ),
            null,
            thursday,
        )
        // Monday alone does not speak for three days.
        val monday = on(worn = setOf(0), wornBefore = setOf(0, 1, 2))
        assertNull(monday.steps.change)
        assertFalse(monday.steps.changePending)
        assertNull(monday.changes)
        assertNull(on(worn = setOf(0, 1, 2), wornBefore = setOf(1)).steps.change)
        // Monday and Wednesday, without the Tuesday before that has no counterpart.
        val two = on(worn = setOf(0, 2), wornBefore = setOf(0, 1, 2))
        assertEquals(20.0, two.steps.change!!.change.delta, eps)
        val named = ComparedDays(DateRange(week.start, wednesday), worn = 2)
        assertEquals(named, two.steps.changeDays)
        assertEquals(two.steps.changeDays, two.changes!!.days)
        assertFalse(two.steps.changeDays!!.whole)
    }

    @Test
    fun onTheLastDayTodayIsStillLeftOut() {
        val sunday = page(TrendsPeriod.Week, week, week.endInclusive)
        assertEquals(20.0, sunday.steps.change!!.change.delta, eps)
        // A running week's total is not compared with a full one.
        assertNull(sunday.row(ComparedKind.Intensity))
        val november = DateRange.month(d("2026-11-01"))
        val last = page(TrendsPeriod.Month, november, november.endInclusive)
        assertEquals(20.0, last.steps.change!!.change.delta, eps)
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
        assertEquals(20.0, eleventh.steps.change!!.change.delta, eps)
        assertEquals(20.0, eleventh.row(ComparedKind.Intensity)!!.change.delta, eps)
        // 30 completed days against the 28 that February has.
        val last = on("2026-03-31")
        val februaryMean = (10 * 1.0 + 18 * 2.0) / 28
        // The change is that of the shown numbers, so to a step.
        assertEquals((1.2 / februaryMean - 1) * 100, last.steps.change!!.change.delta, 0.01)
    }

    /** An average week needs seven days: before that the tile shows none, so none is compared. */
    @Test
    fun aMonthComparesItsIntensityFromSevenCompletedDaysOn() {
        val december = DateRange.month(d("2026-12-01"))
        fun on(today: String) = page(TrendsPeriod.Month, december, d(today))
        assertNull(on("2026-12-07").row(ComparedKind.Intensity))
        assertTrue(on("2026-12-07").intensity.perWeek!!.soFar)
        val eighth = on("2026-12-08")
        val row = eighth.row(ComparedKind.Intensity)!!
        assertFalse(eighth.intensity.perWeek!!.soFar)
        assertEquals(eighth.intensity.perWeek.value, row.recent, eps)
    }

    @Test
    fun aPastPeriodComparesWholeWithWhole() {
        // Steps and intensity alone: the card names only the strongest changes.
        fun moved(date: LocalDate, size: Double) = day(date, size).copy(
            heartRate = null,
            stress = null,
            bodyBattery = null,
        )
        val before = prevWeek.days().mapIndexed { i, date -> moved(date, if (i < 6) 1.0 else 8.0) }
        val after = week.endInclusive.plusDays(1)
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, week.days().map { moved(it, 1.0) }),
            snapshot(prevWeek, before),
            null,
            after,
        )
        assertEquals(-50.0, s.steps.change!!.change.delta, eps)
        assertEquals(-50.0, s.row(ComparedKind.Intensity)!!.change.delta, eps)
    }

    @Test
    fun yourUsualIsComparedWithCompletedDaysToo() {
        val usual = (1L..28L).map { day(week.start.minusDays(it), size = 1.0) }
        val s = page(TrendsPeriod.Week, week, wednesday, usual)
        assertEquals(Direction.Up, s.restingHr.againstUsual)
        assertEquals(Direction.Up, s.stress.againstUsual)
        assertEquals(Direction.Up, s.bodyBattery.high.againstUsual)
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
        assertEquals(3_600.0, withTonight.row(ComparedKind.Sleep)!!.change.delta, eps)
        assertEquals(10.0, withTonight.row(ComparedKind.Hrv)!!.change.delta, eps)
        assertEquals(3, withTonight.row(ComparedKind.Hrv)!!.days.range.dayCount)
        // Not synced yet, Mon–Tue: 9 h against 7.5 h, 60 ms against 45 ms.
        val waiting = s(nights = 2)
        assertEquals(5_400.0, waiting.row(ComparedKind.Sleep)!!.change.delta, eps)
        assertEquals(15.0, waiting.row(ComparedKind.Hrv)!!.change.delta, eps)
    }
}
