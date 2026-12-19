// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.afterWeek
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.d
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.day
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.prevWeek
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.snapshot
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.summarize
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.week
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrendsAggregationTest {
    private val eps = 1e-9

    // ------------------------------------------------------------ TrendMath

    @Test
    fun meanAndSumSkipMissingValues() {
        assertEquals(15.0, TrendMath.mean(listOf(10.0, null, 20.0))!!, eps)
        assertEquals(30.0, TrendMath.sum(listOf(10.0, null, 20.0))!!, eps)
        assertNull(TrendMath.mean(listOf(null, null)))
        assertNull(TrendMath.sum(emptyList()))
    }

    @Test
    fun baselineNeedsFourteenValidDays() {
        val thirteen = List(13) { 50.0 } + List(15) { null }
        assertNull(TrendMath.baseline(thirteen))
        val fourteen = List(14) { 50.0 } + List(14) { null }
        assertEquals(50.0, TrendMath.baseline(fourteen)!!, eps)
    }

    @Test
    fun changeWithinThresholdIsAboutTheSameAndUncolored() {
        val c = TrendMath.change(58.0, 56.0, 3.0, Polarity.LowerIsBetter)!!
        assertEquals(Direction.Same, c.direction)
        assertEquals(Tone.Neutral, c.tone)
        assertEquals(2.0, c.delta, eps)
    }

    @Test
    fun changeToneFollowsPolarity() {
        val rhrUp = TrendMath.change(60.0, 55.0, 3.0, Polarity.LowerIsBetter)!!
        assertEquals(Direction.Up, rhrUp.direction)
        assertEquals(Tone.Attention, rhrUp.tone)
        val rhrDown = TrendMath.change(50.0, 55.0, 3.0, Polarity.LowerIsBetter)!!
        assertEquals(Tone.Good, rhrDown.tone)
        val weight = TrendMath.change(80.0, 78.0, 0.1, Polarity.Neutral)!!
        assertEquals(Direction.Up, weight.direction)
        assertEquals(Tone.Neutral, weight.tone)
    }

    @Test
    fun percentChange() {
        val c = TrendMath.change(
            11_000.0,
            10_000.0,
            10.0,
            Polarity.HigherIsBetter,
            percent = true,
        )!!
        assertEquals(10.0, c.delta, eps)
        assertEquals(Direction.Up, c.direction)
        assertEquals(Tone.Good, c.tone)
        assertTrue(c.isPercent)
        assertNull(TrendMath.change(1.0, 0.0, 10.0, Polarity.HigherIsBetter, percent = true))
        assertNull(TrendMath.change(null, 5.0, 1.0, Polarity.HigherIsBetter))
    }

    @Test
    fun heatLevels() {
        assertNull(TrendMath.heatLevel(null, 10_000.0))
        assertEquals(0, TrendMath.heatLevel(1_000.0, 10_000.0))
        assertEquals(2, TrendMath.heatLevel(6_000.0, 10_000.0))
        assertEquals(3, TrendMath.heatLevel(9_999.0, 10_000.0))
        assertEquals(4, TrendMath.heatLevel(12_000.0, 10_000.0))
    }

    @Test
    fun perWeekAverage() {
        assertEquals(150.0, TrendsAggregator.perWeekAverage(600.0, 28)!!, eps)
        assertNull(TrendsAggregator.perWeekAverage(null, 28))
        assertNull(TrendsAggregator.perWeekAverage(100.0, 0))
    }

    // ------------------------------------------------------------ week summary

    @Test
    fun weekStepsAverageSkipsUnwornDaysAndTotalsMatch() {
        val current = snapshot(
            week,
            days = listOf(
                day("2026-11-23", steps = 8_000.0),
                day("2026-11-24", steps = 0.0), // not worn -> no data
                day("2026-11-25", steps = 12_000.0),
            ),
        )
        val previous =
            snapshot(
                prevWeek,
                days = listOf(
                    day("2026-11-16", steps = 5_000.0),
                    day("2026-11-17", steps = 5_000.0),
                ),
            )
        val s = summarize(TrendsPeriod.Week, current, previous, null, afterWeek)

        assertEquals(7, s.days.size)
        assertEquals(10_000.0, s.steps.dailyAverage!!, eps)
        assertEquals(20_000.0, s.steps.total!!, eps)
        assertEquals(2, s.steps.validDays)
        assertEquals(1, s.steps.daysAtGoal)
        assertNull(s.steps.perDay[1])
        val change = s.steps.change!!
        assertEquals(100.0, change.delta, eps)
        assertEquals(Tone.Good, change.tone)
        assertNull(s.steps.baseline) // no baseline data
        assertTrue(s.isComplete)
    }

    @Test
    fun weekRestingHrMeanChangeAndBaseline() {
        val current =
            snapshot(week, days = listOf(day("2026-11-23", rhr = 60), day("2026-11-24", rhr = 62)))
        val previous =
            snapshot(
                prevWeek,
                days = listOf(day("2026-11-16", rhr = 55), day("2026-11-17", rhr = 57)),
            )
        val baseline = (1..20).map { day(week.start.minusDays(it.toLong()).toString(), rhr = 56) }
        val s = summarize(
            TrendsPeriod.Week,
            current,
            previous,
            baseline,
            afterWeek,
        )

        assertEquals(61.0, s.restingHr.mean!!, eps)
        assertEquals(5.0, s.restingHr.change!!.delta, eps)
        assertEquals(Tone.Attention, s.restingHr.change!!.tone)
        assertEquals(56.0, s.restingHr.baseline!!, eps)
        assertEquals(Direction.Up, s.restingHr.changeVsBaseline!!.direction)
    }

    @Test
    fun intensityMinutesCountVigorousDoubleAndWeekReachesGoal() {
        val current = snapshot(
            week,
            days = listOf(
                day("2026-11-23", moderate = 30, vigorous = 20),
                day("2026-11-25", moderate = 40, vigorous = 0),
            ),
        )
        val s = summarize(TrendsPeriod.Week, current, null, null, afterWeek)
        assertEquals(110.0, s.intensity.total!!, eps)
        assertEquals(150, s.intensity.weeklyGoal)
        assertTrue(s.insights.none { it is TrendInsight.IntensityGoalReached })

        val more = snapshot(week, days = listOf(day("2026-11-23", moderate = 100, vigorous = 30)))
        val s2 = summarize(TrendsPeriod.Week, more, null, null, afterWeek)
        assertTrue(s2.insights.any { it is TrendInsight.IntensityGoalReached })
    }

    @Test
    fun intensityToGoOnlyFromThursdayOfTheCurrentWeek() {
        val current = snapshot(week, days = listOf(day("2026-11-23", moderate = 20)))
        val thursday = summarize(
            TrendsPeriod.Week,
            current,
            null,
            null,
            d("2026-11-26"),
        )
        val toGo = thursday.insights.filterIsInstance<TrendInsight.IntensityToGo>().single()
        assertEquals(130, toGo.minutesToGo)
        assertFalse(thursday.isComplete)

        val tuesday = summarize(
            TrendsPeriod.Week,
            current,
            null,
            null,
            d("2026-11-24"),
        )
        assertTrue(tuesday.insights.none { it is TrendInsight.IntensityToGo })
    }

    @Test
    fun runningWeekDoesNotCompareIntensityTotal() {
        val current = snapshot(week, days = listOf(day("2026-11-23", moderate = 20)))
        val previous = snapshot(prevWeek, days = listOf(day("2026-11-16", moderate = 200)))
        val s = summarize(
            TrendsPeriod.Week,
            current,
            previous,
            null,
            d("2026-11-24"),
        )
        assertNull(s.intensity.change)
    }

    @Test
    fun emptyPeriodAndFailedParts() {
        val offline = GarminException.Network(java.io.IOException("offline"))
        val failed = snapshot(week).copy(days = Part.Failed(offline))
        val s = summarize(TrendsPeriod.Week, failed, null, null, afterWeek)
        assertTrue(s.isEmpty)
        assertEquals(listOf(TrendsInput.Days), s.failed.inputs)
        assertEquals(offline, s.failed.error)
        assertNotNull(s.steps)
    }

    // ------------------------------------------------------------ month

    @Test
    fun monthIntensityIsMeanPerWeekAndInsightsAtMostTwo() {
        val month = DateRange.month(d("2026-11-01")) // 30 days
        val days = month.days().map { day(it.toString(), steps = 9_000.0, moderate = 30) } // 900 min total
        val s = summarize(
            TrendsPeriod.Month,
            snapshot(month, days = days),
            null,
            null,
            afterWeek,
        )
        assertEquals(900.0, s.intensity.total!!, eps)
        assertEquals(900.0 / (30 / 7.0), s.intensity.perWeekAverage!!, eps)
        assertTrue(s.insights.any { it is TrendInsight.IntensityMonthAverageReached })
        assertTrue(s.insights.size <= 2)
        assertEquals(30, s.steps.validDays)
    }

    @Test
    fun runningMonthUsesElapsedWeeksOnly() {
        val month = DateRange.month(d("2026-12-01"))
        val days = listOf(day("2026-12-01", moderate = 70), day("2026-12-02", moderate = 80))
        val today = d("2026-12-07") // 7 elapsed days = 1 week
        val s = summarize(
            TrendsPeriod.Month,
            snapshot(month, days = days),
            null,
            null,
            today,
        )
        assertEquals(150.0, s.intensity.perWeekAverage!!, eps)
        assertEquals(31, s.days.size)
    }

    @Test
    fun previousPeriodRanges() {
        assertEquals(prevWeek, TrendsPeriod.Week.previous(week))
        val march = DateRange.month(d("2026-03-15"))
        assertEquals(
            DateRange(d("2026-02-01"), d("2026-02-28")),
            TrendsPeriod.Month.previous(march),
        )
    }

    // ------------------------------------------------------------ empty states (ux-empty-states.md 5)

    @Test
    fun aZeroStepDayIsATickNotADataDay() {
        val current = snapshot(
            week,
            days = listOf(
                day("2026-11-23", steps = 0.0),
                day("2026-11-24", steps = 9_000.0),
                day("2026-11-25"),
            ),
        )
        val s = summarize(TrendsPeriod.Week, current, null, null, afterWeek)
        assertEquals(listOf(true, false, false, false, false, false, false), s.steps.zeroDays)
        // Left out of the average and the "days with data".
        assertNull(s.steps.perDay[0])
        assertEquals(1, s.steps.validDays)
        assertEquals(PeriodCoverage(1, 7), s.coverage(s.steps.perDay))
    }

    @Test
    fun futureDaysStartAfterToday() {
        val current = snapshot(week)
        val wednesday = summarize(
            TrendsPeriod.Week,
            current,
            null,
            null,
            d("2026-11-25"),
        )
        assertEquals(3, wednesday.futureFrom)
        val sunday = summarize(
            TrendsPeriod.Week,
            current,
            null,
            null,
            d("2026-11-29"),
        )
        assertNull(sunday.futureFrom)
    }

    @Test
    fun theBaselineTellsWhetherTheWatchSentAnythingBefore() {
        val current = snapshot(week)
        val none = summarize(
            TrendsPeriod.Week,
            current,
            null,
            emptyList(),
            afterWeek,
        )
        assertEquals(false, none.baselineHasData)
        val flagOff = DailySummaryV2(
            calendarDate = "2026-11-20",
            movement = MovementV2(steps = GoalValueV2(value = 0.0)),
            includesWellnessData = false,
        )
        assertEquals(
            false,
            summarize(TrendsPeriod.Week, current, null, listOf(flagOff), afterWeek)
                .baselineHasData,
        )
        val worn = day("2026-11-20", steps = 4_000.0)
        assertEquals(
            true,
            summarize(TrendsPeriod.Week, current, null, listOf(worn), afterWeek)
                .baselineHasData,
        )
        // Not loaded: unknown, never a new user.
        assertNull(
            summarize(
                TrendsPeriod.Week,
                current,
                null,
                null,
                afterWeek,
            ).baselineHasData,
        )
    }
}
