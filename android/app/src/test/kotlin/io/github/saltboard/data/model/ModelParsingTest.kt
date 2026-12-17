// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Parses trimmed Personal API responses (src/test/resources/fixtures, from fixtures/personal-api).
 * Real response shapes with synthetic values from `tools/generate_fixtures.py` (`android/docs/architecture.md` §6):
 * an invented person in March 2031, fake ids, made-up GPS loops.
 */
class ModelParsingTest {

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing fixture $name"
        }.readText()

    private fun <T> parse(name: String, deserializer: DeserializationStrategy<T>): T =
        requireNotNull(GarminJson.decodeGarmin(deserializer, fixture(name))) {
            "$name decoded to null"
        }

    @Test
    fun dailySummary() {
        val s = parse("usersummary_daily.json", DailySummary.serializer())
        assertEquals("2031-03-11", s.calendarDate)
        assertEquals(5078, s.totalSteps)
        assertEquals(10000, s.dailyStepGoal)
        assertEquals(50, s.restingHeartRate)
        assertEquals(80, s.bodyBatteryHighestValue)
        assertEquals(32 + 2 * 2, s.intensityMinutes)
        assertEquals("STRESSFUL", s.stressQualifier)
    }

    @Test
    fun dailySummariesV2AreUnwrappedFromData() {
        val days = parse("dailysummaries_v2.json", ListSerializer(DailySummaryV2.serializer()))
        assertEquals(2, days.size)
        val first = days.first()
        assertNotNull(first.calendarDate)
        assertNotNull(first.movement?.steps?.value)
        assertNotNull(first.heartRate?.restingValue)
        assertNotNull(first.bodyBattery?.maxValue)
        // The overnight charge (#48): the SLEEP event's impact; recovery and activity are not it.
        assertEquals(listOf(66, 57), days.map { it.bodyBattery?.overnightCharge })
    }

    @Test
    fun stepsAndStressRanges() {
        val steps = parse("steps_daily.json", ListSerializer(StepsDay.serializer()))
        assertEquals(3, steps.size)
        assertNotNull(steps.first().totalSteps)
        assertNotNull(steps.first().stepGoal)
        val stress = parse("stress_daily.json", ListSerializer(StressDay.serializer()))
        assertNotNull(stress.first().values?.overallStressLevel)
    }

    @Test
    fun sleepDayIsFlat() {
        val sleep = parse("sleep_day.json", DailySleep.serializer())
        assertEquals("2031-03-11", sleep.calendarDate)
        assertEquals(78, sleep.score)
        assertEquals("FAIR", sleep.scoreQualifier)
        assertEquals(26160, sleep.sleepTimeSeconds)
        assertEquals(6240, sleep.deepSleepSeconds)
        assertTrue(sleep.hasData)
        assertNotNull(sleep.sleepStartTimestampGMT)
        assertEquals(455, sleep.sleepNeed?.actual)
        assertEquals("NO_CHANGE", sleep.sleepNeed?.sleepHistoryAdjustment)
        assertEquals("2031-03-12", sleep.nextSleepNeed?.calendarDate)
        assertEquals(475, sleep.nextSleepNeed?.actual)
        assertEquals(15, sleep.nextSleepNeed?.recommendedBedtimeStartMins)
        assertEquals(-125, sleep.sleepAlignment?.optimalSleepWindowStartMins)
    }

    @Test
    fun sleepSummaries() {
        val nights = parse("sleep_summaries.json", ListSerializer(DailySleep.serializer()))
        assertEquals(2, nights.size)
        assertTrue(nights.all { it.score != null && it.sleepTimeSeconds != null })
    }

    @Test
    fun hrvDayAndRange() {
        val day = parse("hrv_day.json", HrvDay.serializer())
        assertEquals(55, day.hrvSummary?.lastNightAvg)
        assertEquals("BALANCED", day.hrvSummary?.status)
        assertEquals(42, day.hrvSummary?.baseline?.balancedLow)
        assertEquals(3, day.hrvReadings?.size)
        val range = parse("hrv_daily.json", HrvRange.serializer())
        assertEquals(7, range.hrvSummaries?.size)
    }

    @Test
    fun heartRateSamplesSkipNulls() {
        val hr = parse("heart_rate_day.json", HeartRateDay.serializer())
        assertEquals(50, hr.restingHeartRate)
        assertEquals(5, hr.samples().size)
        assertTrue(hr.samples().all { it.timestampMs > 1_700_000_000_000L && it.value > 20 })
    }

    @Test
    fun bodyBattery() {
        val days = parse("body_battery.json", ListSerializer(BodyBatteryDay.serializer()))
        assertEquals(2, days.size)
        val day = days.first()
        assertNotNull(day.charged)
        assertTrue(day.samples().isNotEmpty())
        assertNotNull(day.highest)
    }

    @Test
    fun maxMetAndFitnessAgeAndSpo2() {
        val maxMet = parse("maxmet.json", ListSerializer(MaxMetDay.serializer()))
        assertEquals(3, maxMet.size)
        assertNotNull(maxMet.first().generic?.vo2MaxPreciseValue)
        assertNull(maxMet.first().cycling)
        val age = parse("fitness_age_day.json", FitnessAge.serializer())
        assertNotNull(age.fitnessAge)
        assertEquals(42, age.chronologicalAge)
        assertEquals(35.25, age.achievableFitnessAge!!, 1e-9)
        val components = age.components.orEmpty()
        assertEquals(
            setOf("bodyFat", "rhr", "vigorousDaysAvg", "vigorousMinutesAvg"),
            components.keys,
        )
        assertEquals(75.0, components.getValue("vigorousMinutesAvg").targetValue!!, 1e-9)
        assertEquals(5, components.getValue("vigorousMinutesAvg").numOfWeeksForIm)
        assertEquals("2031-03-11", components.getValue("bodyFat").lastMeasurementDate)
        assertNull(components.getValue("rhr").priority)
        val spo2 = parse("spo2_acclimation_day.json", Spo2Day.serializer())
        assertNotNull(spo2.averageSpO2)
    }

    @Test
    fun weight() {
        val range = parse("weight_range.json", WeightRange.serializer())
        val entries = range.entries()
        assertTrue(entries.isNotEmpty())
        assertTrue(entries.all { (it.weightKg ?: 0.0) in 30.0..300.0 })
        // Body water (#136) comes with the same weigh-ins, in percent.
        val water = entries.mapNotNull { it.bodyWater }
        assertTrue(water.isNotEmpty() && water.all { it in 30.0..80.0 })
        assertEquals(entries.sortedBy { it.date }, entries)
        // previousDateWeight: the weigh-in before the range, for "vs ‹date›".
        val previous = range.previousDateWeight!!
        assertEquals(78.1, previous.weightKg!!, 1e-9)
        assertEquals(LocalDate.parse("2030-03-04"), previous.localDate)
        assertNull(range.nextDateWeight)
        val all = parse("weight_all.json", ListSerializer(WeightEntry.serializer()))
        assertEquals(3, all.size)
    }

    @Test
    fun anEmptyWeightRange() {
        // A range without weigh-ins: 200 with an empty list and, more than ~31 days before the
        // next earlier weigh-in, no previousDateWeight (#46).
        val range = parse("weight_range_empty.json", WeightRange.serializer())
        assertTrue(range.entries().isEmpty())
        assertNull(range.previousDateWeight)
        assertNull(range.nextDateWeight)
    }

    @Test
    fun profile() {
        val zones = parse("hr_zones.json", ListSerializer(HeartRateZones.serializer()))
        assertEquals(5, zones.first().floors.size)
        val settings = parse("user_settings.json", UserSettings.serializer())
        assertTrue(settings.isMetric)
        assertEquals("Indian/Mauritius", settings.timeZone)
    }

    @Test
    fun activitySearch() {
        val items = parse("activity_search.json", ListSerializer(ActivityListItem.serializer()))
        assertEquals(2, items.size)
        val first = items.first()
        assertTrue(first.activityId > 0)
        assertNotNull(first.activityType?.typeKey)
        assertNotNull(first.startLocalDateTime)
        assertNotNull(first.duration)
    }

    @Test
    fun activitySummaries() {
        val surf = parse("activity_summary_wakesurfing.json", Activity.serializer())
        assertEquals("wakesurfing", surf.typeKey)
        assertNotNull(surf.summaryDTO?.maxSpeed)
        assertNotNull(surf.summaryDTO?.startLocalDateTime)
        val swim = parse("activity_summary_swimming.json", Activity.serializer())
        assertEquals("open_water_swimming", swim.typeKey)
        assertNotNull(swim.summaryDTO?.averageSWOLF)
        assertNotNull(swim.summaryDTO?.totalNumberOfStrokes)
    }

    @Test
    fun activityDetailsWithTrack() {
        val details = parse("activity_details_wakesurfing.json", ActivityDetails.serializer())
        assertTrue(ActivityDetails.KEY_HEART_RATE in details.metricKeys)
        val hr = details.series(ActivityDetails.KEY_HEART_RATE)
        assertEquals(4, hr?.size)
        // In this activity the HR is column 7: resolved by key, not by position.
        assertEquals(88.0, hr?.first())
        assertEquals(
            4,
            details.xy(ActivityDetails.KEY_ELAPSED, ActivityDetails.KEY_HEART_RATE).size,
        )
        // 5 polyline points, the last one is invalid.
        assertEquals(4, details.track().size)
        assertTrue(details.hasTrack)
        assertNull(details.series("doesNotExist"))
    }

    @Test
    fun activityDetailsWithoutTrack() {
        val details = parse("activity_details_indoor.json", ActivityDetails.serializer())
        assertFalse(details.hasTrack)
        assertTrue(details.track().isEmpty())
    }

    @Test
    fun emptyBodiesMeanNoData() {
        assertNull(GarminJson.decodeGarmin(DailySummary.serializer(), ""))
        assertNull(GarminJson.decodeGarmin(DailySummary.serializer(), "null"))
        assertEquals(
            emptyList<StepsDay>(),
            GarminJson.decodeGarmin(ListSerializer(StepsDay.serializer()), "[]"),
        )
    }

    @Test
    fun lenientNumbers() {
        val s = GarminJson.decodeGarmin(
            DailySummary.serializer(),
            """{"totalSteps": 10432.0, "restingHeartRate": "57", "unknown": {"x": 1}}""",
        )
        assertEquals(10432, s?.totalSteps)
        assertEquals(57, s?.restingHeartRate)
    }

    @Test
    fun garminLocalDateTimeFormats() {
        assertEquals(
            LocalDateTime.of(2031, 3, 9, 16, 41, 27),
            parseGarminLocalDateTime("2031-03-09 16:41:27"),
        )
        assertEquals(
            LocalDateTime.of(2031, 2, 27, 21, 14, 5),
            parseGarminLocalDateTime("2031-02-27T21:14:05.0"),
        )
        assertNull(parseGarminLocalDateTime("garbage"))
    }
}
