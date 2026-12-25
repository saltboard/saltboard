// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvSummary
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
import org.junit.Test

/**
 * The per-card statistics of [TrendsAggregator.summarize]: sleep, HRV, Body Battery, activities and
 * weight.
 */
class TrendsMetricStatsTest {
    private val eps = 1e-9

    @Test
    fun shortNightsOfAPastPeriodAreCountedWithoutTheRuleOfTheLastSeven() {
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
    }

    /** 6:59:40 is shown as "7h 00m", so it is not counted as under seven hours; 6:59:20 is. */
    @Test
    fun aShortNightIsShortInTheMinutesItIsShownIn() {
        val nights = listOf("2026-11-23" to 25_180, "2026-11-24" to 25_160)
            .map { (date, seconds) -> DailySleep(calendarDate = date, sleepTimeSeconds = seconds) }
        val s = summarize(TrendsPeriod.Week, snapshot(week, sleep = nights), null, null, afterWeek)
        assertEquals(1, s.sleep.shortNights)
    }

    @Test
    fun hrvUsesTheLatestStatusAndBalancedRange() {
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
        assertEquals(46, s.hrv.weeklyAverage)
        assertEquals("UNBALANCED", s.hrv.status)
        assertEquals(41.0..57.0, s.hrv.balanced)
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
        assertEquals(85.0, s.bodyBattery.high.headline!!.value, eps)
        assertEquals(15.0, s.bodyBattery.low!!.value, eps)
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
        assertEquals(600.0, s.activities.secondsPerDay[0]!!, eps)
        assertNull(s.activities.secondsPerDay[1])
        val time = s.changes!!.rows.single { it.kind == ComparedKind.ActivityTime }
        assertEquals(100.0, time.change.delta, eps)
    }

    /** The row shows a weigh-in of the period itself, never an older one. */
    @Test
    fun theWeightIsTheLatestWeighInOfThePeriod() {
        fun weighed(vararg entries: WeightEntry) = summarize(
            TrendsPeriod.Week,
            snapshot(week, weights = entries.toList(), before = older),
            snapshot(prevWeek),
            null,
            afterWeek,
        ).weight
        val tuesday = WeightEntry(calendarDate = "2026-11-24", date = 1L, weight = 80_000.0)
        val friday = WeightEntry(calendarDate = "2026-11-27", date = 2L, weight = 79_000.0)
        assertEquals(79.0, weighed(tuesday, friday)!!.kg, eps)
        assertEquals(d("2026-11-27"), weighed(tuesday, friday)!!.date)
        assertNull(weighed())
        // A scale without body fat sends 0, which is no value.
        assertNull(weighed(friday.copy(bodyFat = 0.0))!!.bodyFatPercent)
        assertEquals(21.5, weighed(friday.copy(bodyFat = 21.5))!!.bodyFatPercent!!, eps)
    }

    private val older = WeightEntry(calendarDate = "2026-10-02", date = 0L, weight = 81_000.0)
}
