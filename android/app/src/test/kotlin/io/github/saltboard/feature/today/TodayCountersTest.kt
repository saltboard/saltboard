// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.ui.chart.DayPoint
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.repository.Part
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Body Battery's time and curve, and whole numbers that add up (synthetic values). */
class TodayCountersTest {
    private val date = LocalDate.parse("2026-12-03")

    private fun millis(hours: Double): Long =
        date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + (hours * 3_600_000).toLong()

    private fun samples(vararg points: Pair<Double, Int>) = BodyBatteryDay(
        bodyBatteryValuesArray = points.map { (hours, level) ->
            JsonArray(listOf(JsonPrimitive(millis(hours)), JsonPrimitive(level)))
        },
    )

    private fun summary(level: Int?, end: LocalDateTime?) = DailySummary(
        totalSteps = 100,
        bodyBatteryMostRecentValue = level,
        bodyBatteryHighestValue = 80,
        bodyBatteryLowestValue = 20,
        wellnessEndTimeGmt = end?.let { "$it:00.0" },
    )

    private fun build(summary: DailySummary, day: BodyBatteryDay?, now: Double) =
        TodayModelBuilder.bodyBattery(
            TodayParts(
                date = date,
                summary = Part.Loaded(summary),
                bodyBattery = Part.Loaded(day),
            ),
            ZoneOffset.UTC,
            millis(now),
        )

    @Test
    fun theLevelIsDatedByTheEndOfTheWatchsDataNotByTheLastPoint() {
        val day = samples(6.0 to 80, 11.5 to 20)
        val model = build(summary(55, date.atTime(14, 10)), day, now = 15.7)
        assertEquals(55, model.level)
        assertEquals(14 + 10 / 60.0, model.levelAt!!, 1e-9)
        // The curve runs on to the level it stands under.
        assertEquals(DayPoint(model.levelAt!!, 55.0), model.curve.last())
        assertEquals(3, model.curve.size)
        assertEquals(6.0, model.highAt!!, 1e-9)
        assertEquals(11.5, model.lowAt!!, 1e-9)
    }

    /** The points are an answer of their own: read later, they say nothing about an older level. */
    @Test
    fun aNewerPointDoesNotMakeAnOlderLevelThePresentOne() {
        val day = samples(6.0 to 80, 11.5 to 60, 15.5 to 40)
        val model = build(summary(55, date.atTime(14, 10)), day, now = 15.7)
        assertEquals(55, model.level)
        assertEquals(14 + 10 / 60.0, model.levelAt!!, 1e-9)
    }

    @Test
    fun anEndInTheFutureIsNoTimeOfAMeasurement() {
        val end = date.plusDays(1).atStartOfDay()
        val model = build(summary(55, end), samples(6.0 to 80, 11.5 to 54), now = 15.7)
        assertEquals(11.5, model.levelAt!!, 1e-9)
        // Without any point Garmin gives no time at all.
        val undated = build(summary(55, end), day = null, now = 15.7)
        assertEquals(55, undated.level)
        assertNull(undated.levelAt)
        assertTrue(undated.curve.isEmpty())
    }

    @Test
    fun aPastDayRunsToMidnight() {
        val end = date.plusDays(1).atStartOfDay()
        val model = build(summary(30, end), samples(6.0 to 80), now = 40.0)
        assertEquals(24.0, model.levelAt!!, 0.0)
        assertEquals(listOf(6.0, 24.0), model.curve.map { it.hours })
    }

    /** 79 on the way to 80 is not the highest value yet. */
    @Test
    fun anExtremeIsDatedByThePointThatReachesIt() {
        val day = samples(5.0 to 79, 6.0 to 80, 11.0 to 21, 11.5 to 20)
        val model = build(summary(55, date.atTime(14, 0)), day, now = 15.0)
        assertEquals(6.0, model.highAt!!, 1e-9)
        assertEquals(11.5, model.lowAt!!, 1e-9)
    }

    /** Garmin sends a few points a day: a highest value none of them reaches has no known time. */
    @Test
    fun anExtremeThatNoPointReachesHasNoTime() {
        val model = build(summary(55, date.atTime(14, 0)), samples(6.0 to 71, 11.0 to 21), 15.0)
        assertEquals(80, model.high)
        assertNull(model.highAt)
        assertEquals(11.0, model.lowAt!!, 1e-9)
    }

    @Test
    fun noReadingIsNoLevelNoTimeAndNoCurve() {
        val empty = build(DailySummary(totalSteps = 100), day = null, now = 15.0)
        assertNull(empty.level)
        assertNull(empty.levelAt)
        assertFalse(empty.hasChange)
        assertTrue(empty.curve.isEmpty())
    }

    @Test
    fun theStagesAddUpToTheTimeAsleep() {
        // 1:13:30, 3:41:30 and 1:48:30 would each round up and make 6:45 out of 6:43:30.
        val night = SleepModel(
            score = null,
            qualifier = null,
            sleepSeconds = 24_210,
            deepSeconds = 4_410,
            lightSeconds = 13_290,
            remSeconds = 6_510,
            awakeSeconds = 1_500,
        )
        val asleep = night.stages.filter { it.stage != SleepStage.Awake }
        assertEquals(night.sleepMinutes, asleep.sumOf { it.minutes })
        assertEquals(StageMinutes(SleepStage.Awake, 25), night.stages.last())
        // A stage the night did not have is left out.
        val noRem = night.copy(sleepSeconds = 17_700, remSeconds = 0)
        assertTrue(noRem.stages.none { it.stage == SleepStage.Rem })
    }

    @Test
    fun wholePartsAddUpWhenThePartsDo() {
        assertEquals(listOf(34, 33, 33), wholeParts(listOf(100 / 3.0, 100 / 3.0, 100 / 3.0), 100))
        assertEquals(listOf(45, 30, 15, 5, 5), wholeParts(listOf(45.0, 30.0, 15.0, 5.0, 5.0), 100))
        // Parts that never made the total are only rounded: nothing is invented.
        assertEquals(listOf(11, 20), wholeParts(listOf(10.6, 20.2), 60))
    }

    @Test
    fun theStressSplitNamesWhatWasNotMeasured() {
        val tile = StressTile(28, StressBand.Low, 39.58, 21.36, 12.41, 0.75)
        assertEquals(100, tile.split!!.sum())
        assertEquals(listOf(40, 21, 12, 1, 26), tile.split)
        assertNull(tile.copy(restPercent = null).split)
    }

    @Test
    fun aGoalIsMetFromItsValueOn() {
        assertTrue(StepsModel(8_000, 8_000, null).goalMet)
        assertFalse(StepsModel(7_999, 8_000, null).goalMet)
        assertFalse(StepsModel(12_000, null, null).goalMet)
        assertFalse(StepsModel(null, 8_000, null).goalMet)
        assertTrue(IntensityModel(150, 150, isWeekly = true).goalMet)
    }
}
