// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.SleepNeed
import io.github.saltboard.data.repository.Part
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayModelTest {
    private val date = LocalDate.parse("2026-12-03") // Thursday

    private fun snapshot(
        summary: Part<DailySummary?> = Part.Loaded(null),
        sleep: Part<DailySleep?> = Part.Loaded(null),
        activities: Part<List<ActivityListItem>> = Part.Loaded(emptyList()),
        vo2Max: Part<List<MaxMetDay>> = Part.Loaded(emptyList()),
    ) = TodayParts(
        date = date,
        summary = summary,
        sleep = sleep,
        hrv = Part.Loaded(null),
        heartRate = Part.Loaded(null),
        bodyBattery = Part.Loaded(null),
        activities = activities,
        vo2Max = vo2Max,
    )

    @Test
    fun emptyDayKeepsZeroCounters() {
        // docs/ux-empty-states.md section 2: Garmin answered, so counters are 0; measurements stay
        // unknown.
        val model = TodayModelBuilder.build(snapshot(), null, ZoneOffset.UTC)
        assertEquals(0, model.steps.count)
        assertEquals(0, model.intensity.minutes)
        assertEquals(0.0, model.steps.distanceMeters!!, 0.0)
        assertEquals(CaloriesModel(0, null, null), model.calories)
        assertNull(model.bodyBattery.level)
        assertNull(model.vitals.restingHr)
        assertFalse(model.vitals.failed)
        assertFalse(model.hasWellness)
        assertFalse(model.hasSleep)
        assertNull(model.contextHasWellness)
    }

    @Test
    fun failedSummaryLeavesTheCountersUnknown() {
        val error = GarminException.Network(IOException("offline"))
        val model = TodayModelBuilder.build(
            snapshot(summary = Part.Failed(error)),
            null,
            ZoneOffset.UTC,
        )
        assertNull(model.steps.count)
        assertNull(model.intensity.minutes)
        assertNull(model.steps.distanceMeters)
        assertNull(model.calories)
        assertTrue(model.vitals.failed)
        assertEquals(error, model.summaryError)
    }

    @Test
    fun stepGoalFallsBackToTheLatestKnownGoalAndIntensityToTheWeekSoFar() {
        val days = listOf(
            DailySummaryV2(
                calendarDate = date.minusDays(1).toString(),
                movement = MovementV2(
                    steps = GoalValueV2(value = 8000.0, goal = 9000.0),
                ),
                intensityMinutes = IntensityMinutesV2(moderate = 40),
            ),
        )
        val model = TodayModelBuilder.build(
            snapshot(summary = Part.Loaded(null)),
            TodayContext(days, emptyList()),
            ZoneOffset.UTC,
        )
        assertEquals(9000, model.steps.goal)
        // Thursday: Wednesday's 40 minutes plus today's 0.
        assertEquals(40, model.intensity.minutes)
        assertTrue(model.intensity.isWeekly)
        assertEquals(true, model.contextHasWellness)
    }

    @Test
    fun failedPartsAreReportedPerSection() {
        val failed = Part.Failed(GarminException.Http(500, "/x"))
        val model = TodayModelBuilder.build(
            snapshot(sleep = failed),
            null,
            ZoneOffset.UTC,
        )
        assertTrue(model.sleep is Section.Failed)
        assertEquals(Section.Hidden, model.activities)
    }

    /** Garmin's whole number, only on the day it was made; a run before a ride of the same day. */
    @Test
    fun aNewVo2MaxEstimateBelongsToItsDay() {
        fun value(day: LocalDate, precise: Double) =
            MaxMetValue("$day", vo2MaxPreciseValue = precise, vo2MaxValue = precise.toInt() + 0.0)
        fun newVo2(vararg days: MaxMetDay) = TodayModelBuilder.build(
            snapshot(vo2Max = Part.Loaded(days.toList())),
            null,
            ZoneOffset.UTC,
        ).newVo2
        val before = date.minusDays(1)
        assertNull(newVo2())
        assertNull(newVo2(MaxMetDay(generic = value(before, 47.2))))
        assertEquals(
            NewVo2Model(48, Vo2Sport.Running),
            newVo2(
                MaxMetDay(generic = value(before, 47.2)),
                MaxMetDay(generic = value(date, 48.4), cycling = value(date, 51.0)),
            ),
        )
        assertEquals(
            NewVo2Model(51, Vo2Sport.Cycling),
            newVo2(MaxMetDay(cycling = value(date, 51.0))),
        )
        val failed = snapshot(vo2Max = Part.Failed(GarminException.Http(500, "/maxmet")))
        assertNull(TodayModelBuilder.build(failed, null, ZoneOffset.UTC).newVo2)
        assertEquals("nothing on screen names it", emptyList<GarminException>(), failed.errors)
    }

    @Test
    fun intensityIsTheWeekFromTheContext() {
        val summary =
            DailySummary(
                totalSteps = 9000,
                dailyStepGoal = 10000,
                moderateIntensityMinutes = 10,
                vigorousIntensityMinutes = 5,
                intensityMinutesGoal = 150,
            )
        val days = (1..28).map { back ->
            val d = date.minusDays(back.toLong())
            DailySummaryV2(
                calendarDate = d.toString(),
                heartRate = HeartRateV2(restingValue = 55),
                intensityMinutes = IntensityMinutesV2(moderate = 20, vigorous = 0),
            )
        }
        val model = TodayModelBuilder.build(
            snapshot(summary = Part.Loaded(summary)),
            TodayContext(days, emptyList()),
            ZoneOffset.UTC,
        )
        val intensity = model.intensity
        // Mon, Tue, Wed = 3 x 20, plus today's 10 + 2 x 5.
        assertEquals(80, intensity.minutes)
        assertTrue(intensity.isWeekly)
        assertEquals(150, intensity.goal)
    }

    @Test
    fun withoutContextIntensityIsTheDay() {
        val summary =
            DailySummary(
                totalSteps = 9000,
                moderateIntensityMinutes = 10,
                vigorousIntensityMinutes = 5,
            )
        val intensity = TodayModelBuilder.build(
            snapshot(summary = Part.Loaded(summary)),
            null,
            ZoneOffset.UTC,
        ).intensity
        assertEquals(20, intensity.minutes)
        assertFalse(intensity.isWeekly)
    }

    @Test
    fun restingHrComparedWithBaseline() {
        val summary = DailySummary(restingHeartRate = 61)
        val days = (1..28).map {
            DailySummaryV2(
                calendarDate = date.minusDays(it.toLong()).toString(),
                heartRate = HeartRateV2(restingValue = 55),
            )
        }
        val vitals = TodayModelBuilder.build(
            snapshot(summary = Part.Loaded(summary)),
            TodayContext(days, emptyList()),
            ZoneOffset.UTC,
        )
            .vitals
        assertEquals(TrendDirection.Up, vitals.restingHrTrend!!.direction)
    }

    @Test
    fun sleepWithoutTimeIsHiddenAndActivitiesAreNewestFirst() {
        val activities = listOf(
            ActivityListItem(
                activityId = 2,
                activityType = ActivityType("running"),
                beginTimestamp = 2_000L,
            ),
            ActivityListItem(
                activityId = 1,
                activityType = ActivityType("wakesurfing"),
                beginTimestamp = 1_000L,
                distance = 0.0,
            ),
        )
        val model = TodayModelBuilder.build(
            snapshot(
                sleep = Part.Loaded(DailySleep(sleepTimeSeconds = 0)),
                activities = Part.Loaded(activities),
            ),
            null,
            ZoneOffset.UTC,
        )
        assertTrue(model.sleep is Section.Hidden)
        val rows = model.activities.valueOrNull!!
        assertEquals(listOf(2L, 1L), rows.map { it.id })
        assertNull(rows.last().distanceMeters)
        assertNotNull(rows.first().group)
    }

    @Test
    fun stressBands() {
        assertEquals(StressBand.Rest, TodayModelBuilder.stressBand(25))
        assertEquals(StressBand.Low, TodayModelBuilder.stressBand(26))
        assertEquals(StressBand.Medium, TodayModelBuilder.stressBand(75))
        assertEquals(StressBand.High, TodayModelBuilder.stressBand(76))
    }

    @Test
    fun caloriesPartsAddUpToTheShownTotal() {
        // 283 active + 1,749 resting (BMR) = 2,032 (Garmin's total says 2,031: rounding).
        val c = TodayModelBuilder.calories(283.4, 1748.8, 2031.0)!!
        assertEquals(2032, c.total)
        assertEquals(283, c.active)
        assertEquals(1749, c.resting)
        assertEquals(c.total, c.active!! + c.resting!!)
        assertTrue(c.hasBar)
    }

    @Test
    fun caloriesEdgeCasesShowNoBar() {
        assertFalse(TodayModelBuilder.calories(283.0, 0.0, 2031.0)!!.hasBar) // resting 0
        assertFalse(TodayModelBuilder.calories(null, null, 2031.0)!!.hasBar) // only the total
        assertEquals(2031, TodayModelBuilder.calories(null, null, 2031.0)!!.total)
        assertFalse(TodayModelBuilder.calories(-5.0, 2000.0, null)!!.hasBar) // negative active
        assertNull(TodayModelBuilder.calories(null, null, null))
    }

    @Test
    fun theDayCarriesCaloriesAndBodyBatteryHighLow() {
        val summary = DailySummary(
            totalSteps = 10412,
            activeKilocalories = 283.0,
            bmrKilocalories = 1749.0,
            totalKilocalories = 2032.0,
            bodyBatteryMostRecentValue = 62,
            bodyBatteryHighestValue = 94,
            bodyBatteryLowestValue = 21,
        )
        val model = TodayModelBuilder.build(
            snapshot(summary = Part.Loaded(summary)),
            null,
            ZoneOffset.UTC,
        )
        assertEquals(CaloriesModel(2032, 283, 1749), model.calories)
        assertEquals(94, model.bodyBattery.high)
        assertEquals(21, model.bodyBattery.low)
    }

    @Test
    fun bedWakeTimesAndTonightsNeed() {
        val night = DailySleep(
            sleepTimeSeconds = 26_160, // 7h 16m
            sleepStartTimestampLocal = java.time.LocalDateTime.parse(
                "2031-03-11T23:38:00",
            ).toInstant(ZoneOffset.UTC).toEpochMilli(),
            sleepEndTimestampLocal = java.time.LocalDateTime.parse(
                "2031-03-12T07:19:00",
            ).toInstant(ZoneOffset.UTC).toEpochMilli(),
            nextSleepNeed = SleepNeed(
                actual = 445,
                recommendedBedtimeStartMins = 35,
                recommendedBedtimeEndMins = 55,
            ),
        )
        val sleep = TodayModelBuilder.build(
            snapshot(sleep = Part.Loaded(night)),
            null,
            ZoneOffset.UTC,
        ).sleep.valueOrNull!!
        assertEquals(java.time.LocalTime.of(23, 38), sleep.bedtime)
        assertEquals(java.time.LocalTime.of(7, 19), sleep.wake)
        assertEquals(445, sleep.tonightNeedMinutes)
        assertEquals(java.time.LocalTime.of(0, 35), sleep.tonightBedtime?.start)
        assertEquals(java.time.LocalTime.of(0, 55), sleep.tonightBedtime?.end)
    }

    @Test
    fun tonightLineAndMorningCardFollowTheClock() {
        assertTrue(
            TodayModelBuilder.showTonightLine(isToday = true, now = java.time.LocalTime.of(18, 0)),
        )
        assertFalse(
            TodayModelBuilder.showTonightLine(isToday = true, now = java.time.LocalTime.of(17, 59)),
        )
        assertFalse(
            TodayModelBuilder.showTonightLine(isToday = false, now = java.time.LocalTime.of(21, 0)),
        )
        val noNight = TodayModelBuilder.build(
            snapshot(sleep = Part.Loaded(null)),
            null,
            ZoneOffset.UTC,
        )
        assertTrue(noNight.sleepMissing)
        val failed = TodayModelBuilder.build(
            snapshot(sleep = Part.Failed(GarminException.Http(500, "/x"))),
            null,
            ZoneOffset.UTC,
        )
        assertFalse(failed.sleepMissing)
    }

    @Test
    fun vitalsAndBelowTheFoldSections() {
        val summary = DailySummary(
            restingHeartRate = 52,
            averageStressLevel = 28,
            restStressPercentage = 46.0,
            lowStressPercentage = 32.0,
            bodyBatteryHighestValue = 94,
            bodyBatteryLowestValue = 21,
            averageSpo2 = 95.6,
            lowestSpo2 = 89,
        )
        val model = TodayModelBuilder.build(
            snapshot(summary = Part.Loaded(summary)),
            null,
            ZoneOffset.UTC,
        )
        assertEquals(52, model.vitals.restingHr)
        assertEquals(StressBand.Low, model.vitals.stress!!.band)
        assertEquals(94, model.bodyBatteryStress.valueOrNull!!.bodyBattery!!.high)
        assertEquals(Spo2Model(96, 89), model.spo2.valueOrNull)
    }
}
