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
        assertEquals(Headline(10_000.0, days = 2, soFar = false), s.steps.headline)
        assertEquals(20_000.0, s.steps.total!!, eps)
        assertEquals(2, s.steps.goalDays)
        assertEquals(1, s.steps.daysAtGoal)
        assertNull(s.steps.perDay[1])
        // One day worn in both weeks does not speak for seven.
        assertNull(s.steps.change)
        assertTrue(s.isComplete)
    }

    /** Garmin's automatic goal changes from day to day: each day counts against its own. */
    @Test
    fun everyDayCountsAgainstItsOwnGoal() {
        val current = snapshot(
            week,
            days = listOf(
                day("2026-11-23", steps = 7_600.0, goal = 7_500.0),
                day("2026-11-24", steps = 7_900.0, goal = 8_000.0),
                day("2026-11-25", steps = 8_100.0, goal = 8_000.0),
                day("2026-11-26", steps = 8_100.0, goal = 9_000.0),
            ),
        )
        val s = summarize(TrendsPeriod.Week, current, null, null, afterWeek).steps
        assertEquals(2, s.daysAtGoal)
        assertEquals(4, s.goalDays)
        val met = (0..3).map { s.shareOfGoal(it)!! >= 1 }
        assertEquals(listOf(true, false, true, false), met)
        assertNull("no one number for the legend", s.sharedGoal)
        assertTrue(s.hasGoal)
    }

    /** A day without a goal takes the latest earlier one; days to come the latest of all. */
    @Test
    fun aGoalHoldsUntilTheNextOne() {
        val days = listOf(
            day("2026-11-23", steps = 7_000.0, goal = null),
            day("2026-11-24", steps = 7_000.0, goal = 0.0),
            day("2026-11-25", steps = 7_000.0, goal = 8_000.0),
            day("2026-11-26", steps = 7_000.0, goal = null),
        )
        val before = listOf(
            day("2026-11-20", goal = 6_000.0),
            day("2026-11-10", goal = 9_000.0),
        )
        val thursday = d("2026-11-26")
        val current = snapshot(week, days = days)
        val known = summarize(TrendsPeriod.Week, current, null, before, thursday).steps
        val goals = listOf(6_000.0, 6_000.0) + List(5) { 8_000.0 }
        assertEquals(goals, known.goals)
        assertEquals(2, known.daysAtGoal)
        assertEquals("today is not missed yet", 3, known.goalDays)

        // Nothing is known of the first two days: they have no share and are not counted.
        val unknown = summarize(TrendsPeriod.Week, current, null, null, thursday).steps
        assertEquals(listOf<Double?>(null, null) + List(5) { 8_000.0 }, unknown.goals)
        assertNull(unknown.shareOfGoal(0))
        assertEquals(0, unknown.daysAtGoal)
        assertEquals(1, unknown.goalDays)
        assertEquals(8_000.0, unknown.sharedGoal!!, eps)
    }

    @Test
    fun weekRestingHrMeanChangeAndBaseline() {
        fun four(range: DateRange, first: Int, second: Int) = range.days().take(4)
            .mapIndexed { i, date -> day("$date", rhr = if (i % 2 == 0) first else second) }
        val current = snapshot(week, days = four(week, 60, 62))
        val previous = snapshot(prevWeek, days = four(prevWeek, 55, 57))
        val baseline = (1..20).map { day(week.start.minusDays(it.toLong()).toString(), rhr = 56) }
        val s = summarize(
            TrendsPeriod.Week,
            current,
            previous,
            baseline,
            afterWeek,
        )

        assertEquals(61.0, s.restingHr.headline!!.value, eps)
        assertEquals(56.0, s.restingHr.usual!!, eps)
        assertEquals(Direction.Up, s.restingHr.againstUsual)
        val row = s.changes!!.rows.single { it.kind == ComparedKind.RestingHr }
        assertEquals(5.0, row.change.delta, eps)
        assertEquals(ComparedDays(week, worn = 4), row.days)
    }

    @Test
    fun intensityMinutesCountVigorousDouble() {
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
        // A week has no average week.
        assertNull(s.intensity.perWeek)
    }

    /** The days of the total and no others: today is in both, a day without minutes in neither. */
    @Test
    fun vigorousMinutesAreThoseOfTheDaysInTheTotal() {
        val days = listOf(
            day("2026-11-23", moderate = 30, vigorous = 20),
            day("2026-11-24", steps = 5_000.0),
            day("2026-11-25", moderate = 40, vigorous = 0),
            day("2026-11-26", vigorous = 14),
        )
        val current = snapshot(week, days = days)
        for (today in listOf(d("2026-11-26"), afterWeek)) {
            val s = summarize(TrendsPeriod.Week, current, null, null, today)
            assertEquals(138.0, s.intensity.total!!, eps)
            assertEquals(34, s.intensity.vigorous)
        }
    }

    @Test
    fun aWeekWithoutVigorousMinutesHasAKnownZero() {
        val current = snapshot(week, days = listOf(day("2026-11-23", moderate = 30, vigorous = 0)))
        val s = summarize(TrendsPeriod.Week, current, null, null, afterWeek)
        assertEquals(0, s.intensity.vigorous)
    }

    /** One day that does not say how many it had: the sum of the others would be too low. */
    @Test
    fun vigorousMinutesMissingOnACountedDayAreUnknown() {
        val current = snapshot(
            week,
            days = listOf(
                day("2026-11-23", moderate = 30, vigorous = 20),
                day("2026-11-24", moderate = 10),
            ),
        )
        val s = summarize(TrendsPeriod.Week, current, null, null, afterWeek)
        assertEquals(80.0, s.intensity.total!!, eps)
        assertNull(s.intensity.vigorous)
        val none = summarize(TrendsPeriod.Week, snapshot(week), null, null, afterWeek)
        assertNull(none.intensity.vigorous)
    }

    @Test
    fun aMonthHasNoVigorousMinutes() {
        val month = DateRange.month(d("2026-11-01"))
        val days = month.days().map { day(it.toString(), moderate = 30, vigorous = 5) }
        val s = summarize(TrendsPeriod.Month, snapshot(month, days), null, null, afterWeek)
        assertNull(s.intensity.vigorous)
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
    fun monthIntensityIsMeanPerWeek() {
        val month = DateRange.month(d("2026-11-01")) // 30 days
        // 900 minutes in all.
        val days = month.days().map { day(it.toString(), steps = 9_000.0, moderate = 30) }
        val s = summarize(
            TrendsPeriod.Month,
            snapshot(month, days = days),
            null,
            null,
            afterWeek,
        )
        assertEquals(900.0, s.intensity.total!!, eps)
        assertEquals(900.0 / (30 / 7.0), s.intensity.perWeek!!.value, eps)
        assertFalse(s.intensity.perWeek.soFar)
        assertEquals(30, s.steps.headline!!.days)
    }

    /** An average week needs one: the first seven days show the minutes so far. */
    @Test
    fun runningMonthUsesItsCompletedDaysFromTheFirstWeekOn() {
        val month = DateRange.month(d("2026-12-01"))
        val days = (1..8).map { day("2026-12-0$it", moderate = 20) }
        fun on(today: String) = summarize(
            TrendsPeriod.Month,
            snapshot(month, days = days.take(d(today).dayOfMonth)),
            null,
            null,
            d(today),
        )
        assertEquals(Headline(140.0, days = 6, soFar = true), on("2026-12-07").intensity.perWeek)
        val eighth = on("2026-12-08")
        assertEquals(140.0, eighth.intensity.perWeek!!.value, eps)
        assertFalse(eighth.intensity.perWeek.soFar)
        assertEquals(160.0, eighth.intensity.total!!, eps)
        assertEquals(31, eighth.days.size)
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

    // ------------------------------------------------------- empty states (ux-empty-states.md 5)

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
        assertEquals(1, s.steps.headline!!.days)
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
