// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.afterWeek
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.d
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.day
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.prevWeek
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.snapshot
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.summarize
import io.github.saltboard.feature.trends.TrendsAggregationFixtures.week
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The per-card statistics of [TrendsAggregator.summarize]: sleep, HRV, Body Battery, activities,
 * VO2 max and weight.
 */
class TrendsMetricStatsTest {
    private val eps = 1e-9

    @Test
    fun sleepShortNightsAndInsight() {
        fun night(date: String, hours: Double, score: Int?) = DailySleep(
            calendarDate = date,
            sleepTimeSeconds = (hours * 3600).toInt(),
            sleepScores = score?.let {
                io.github.saltboard.data.model.SleepScores(
                    overall = io.github.saltboard.data.model.SleepScore(value = it),
                )
            },
        )
        val nights = listOf(
            night("2026-11-23", 6.0, 60),
            night("2026-11-24", 6.5, 70),
            night("2026-11-25", 5.5, null),
            night("2026-11-26", 8.0, 85),
            DailySleep(calendarDate = "2026-11-27", sleepTimeSeconds = 0), // no data
        )
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, sleep = nights),
            null,
            null,
            afterWeek,
        )
        assertEquals(4, s.sleep.nights)
        assertEquals(3, s.sleep.shortNights)
        assertEquals(6.5 * 3600, s.sleep.meanDurationSeconds!!, eps)
        assertEquals(215.0 / 3, s.sleep.meanScore!!, eps)
        assertNull(s.sleep.durationPerNight[4])
        assertTrue(s.insights.any { it is TrendInsight.ShortNights })
    }

    @Test
    fun hrvUsesLatestStatusAndBand() {
        val hrv = listOf(
            HrvSummary(
                calendarDate = "2026-11-23",
                lastNightAvg = 40,
                weeklyAvg = 44,
                status = "BALANCED",
                baseline = HrvBaseline(balancedLow = 40, balancedUpper = 56),
            ),
            HrvSummary(
                calendarDate = "2026-11-25",
                lastNightAvg = 50,
                weeklyAvg = 46,
                status = "UNBALANCED",
                baseline = HrvBaseline(balancedLow = 41, balancedUpper = 57),
            ),
        )
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, hrv = hrv),
            null,
            null,
            afterWeek,
        )
        assertEquals(45.0, s.hrv.mean!!, eps)
        assertEquals(46, s.hrv.latestWeeklyAverage)
        assertEquals("UNBALANCED", s.hrv.latestStatus)
        assertEquals(41.0, s.hrv.bandLow[2]!!, eps)
        assertNull(s.hrv.bandLow[1])
    }

    @Test
    fun bodyBatteryMeans() {
        val days =
            listOf(
                day("2026-11-23", bbHigh = 80, bbLow = 10),
                day("2026-11-24", bbHigh = 90, bbLow = 20),
            )
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, days = days),
            null,
            null,
            afterWeek,
        )
        assertEquals(85.0, s.bodyBattery.meanHigh!!, eps)
        assertEquals(15.0, s.bodyBattery.meanLow!!, eps)
    }

    @Test
    fun activitiesGroupedByTypeSortedByTime() {
        fun act(id: Long, type: String, seconds: Double, start: String) = ActivityListItem(
            activityId = id,
            activityType = ActivityType(typeKey = type),
            duration = seconds,
            startTimeLocal = start,
        )
        val acts = listOf(
            act(1, "wakesurfing", 300.0, "2026-11-23 17:00:00"),
            act(2, "wakesurfing", 300.0, "2026-11-23 17:10:00"),
            act(3, "running", 2400.0, "2026-11-25 06:00:00"),
        )
        val prev = listOf(act(4, "running", 1500.0, "2026-11-17 06:00:00"))
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, activities = acts),
            snapshot(prevWeek, activities = prev),
            null,
            afterWeek,
        )
        assertEquals(3, s.activities.count)
        assertEquals(3000.0, s.activities.totalSeconds, eps)
        assertEquals(
            listOf(ActivityGroup.Run, ActivityGroup.WaterSports),
            s.activities.byType.map {
                it.group
            },
        )
        assertEquals(2, s.activities.byType[1].count)
        assertEquals(setOf(d("2026-11-23"), d("2026-11-25")), s.activities.activeDays)
        assertEquals(100.0, s.activities.timeChange!!.delta, eps)
    }

    @Test
    fun vo2MaxLatestAndChangeVsPreviousPeriod() {
        fun vo2(date: String, v: Double) =
            MaxMetDay(generic = MaxMetValue(calendarDate = date, vo2MaxPreciseValue = v))
        val s = summarize(
            TrendsPeriod.Week,
            snapshot(week, maxMet = listOf(vo2("2026-11-24", 42.3))),
            snapshot(prevWeek, maxMet = listOf(vo2("2026-11-17", 41.0))),
            null,
            afterWeek,
        )
        val v = s.vo2max!!
        assertEquals(42.3, v.latest, eps)
        assertEquals(1.3, v.change!!.delta, 1e-6)
        assertEquals(Tone.Good, v.change!!.tone)
        assertTrue(s.insights.any { it is TrendInsight.Vo2MaxUp })
    }

    @Test
    fun weightIsNeutralAndUsesKg() {
        val weights = listOf(
            WeightEntry(date = 1L, weight = 80_000.0),
            WeightEntry(date = 2L, weight = 79_000.0),
        )
        val previous = listOf(WeightEntry(calendarDate = "2026-11-10", weight = 80_000.0))
        val w = TrendsAggregator.weightStats(weights, previous)!!
        assertEquals(79.0, w.latestKg, eps)
        assertEquals(79.5, w.meanKg, eps)
        assertEquals(-1.0, w.change!!.delta, eps)
        assertEquals(Tone.Neutral, w.change!!.tone)
        assertEquals(d("2026-11-10"), w.referenceDate)
        assertNull(TrendsAggregator.weightStats(emptyList(), emptyList()))
    }

    @Test
    fun weightBodyFatZeroIsNoValue() {
        // Regression (weigh-ins): a scale without body fat sends 0, which showed "0%".
        val noFat = listOf(WeightEntry(date = 1L, weight = 80_000.0, bodyFat = 0.0))
        assertNull(TrendsAggregator.weightStats(noFat, emptyList())!!.latestBodyFat)
        val fat = listOf(WeightEntry(date = 1L, weight = 80_000.0, bodyFat = 21.5))
        assertEquals(21.5, TrendsAggregator.weightStats(fat, emptyList())!!.latestBodyFat!!, eps)
    }

    @Test
    fun weightChangeNeverFallsBackToThePeriodsFirstWeighIn() {
        // Regression (weigh-ins): without a previous weigh-in the line silently compared with the
        // period's own first weigh-in.
        val weights = listOf(
            WeightEntry(date = 1L, weight = 80_000.0),
            WeightEntry(date = 2L, weight = 79_000.0),
        )
        val none = TrendsAggregator.weightStats(weights, emptyList())!!
        assertNull(none.change)
        assertNull(none.referenceDate)

        // The previous period is empty: compare with Garmin's previousDateWeight and name its day.
        val before = WeightEntry(calendarDate = "2026-09-01", date = 0L, weight = 81_000.0)
        val vsBefore = TrendsAggregator.weightStats(weights, emptyList(), before)!!
        assertEquals(-2.0, vsBefore.change!!.delta, eps)
        assertEquals(d("2026-09-01"), vsBefore.referenceDate)

        // The previous period's last weigh-in wins over the older one.
        val previous = listOf(WeightEntry(calendarDate = "2026-11-20", weight = 79_500.0))
        val vsPrevious = TrendsAggregator.weightStats(weights, previous, before)!!
        assertEquals(-0.5, vsPrevious.change!!.delta, eps)
        assertEquals(d("2026-11-20"), vsPrevious.referenceDate)
    }

    @Test
    fun weekUsesTheWeighInBeforeThePeriod() {
        val weighIn = WeightEntry(calendarDate = "2026-11-25", date = 2L, weight = 79_000.0)
        val before = WeightEntry(calendarDate = "2026-10-02", date = 1L, weight = 80_000.0)
        val current = snapshot(week, weights = listOf(weighIn), before = before)
        val previous = snapshot(prevWeek)
        val summary = summarize(
            TrendsPeriod.Week,
            current,
            previous,
            null,
            afterWeek,
        )
        val w = summary.weight!!
        assertEquals(-1.0, w.change!!.delta, eps)
        assertEquals(d("2026-10-02"), w.referenceDate)
    }
}
