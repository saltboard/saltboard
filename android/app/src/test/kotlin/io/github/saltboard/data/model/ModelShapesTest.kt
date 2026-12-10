// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Response shapes that the trimmed fixtures do not contain (stress and calories of the v2 daily
 * summary, hydration, SpO2, zones, settings, the polyline): parsed from small synthetic bodies,
 * with Garmin's habit of sending integers as `12.0`.
 */
class ModelShapesTest {
    private fun <T> parse(serializer: KSerializer<T>, body: String): T =
        requireNotNull(GarminJson.decodeGarmin(serializer, body))

    @Test
    fun dailySummaryV2WithStressAndCalories() {
        val day = parse(
            DailySummaryV2.serializer(),
            """
            {"calendarDate": "2026-11-02",
             "calories": {"burnedActive": 512.0, "burnedResting": 1702.0, "burnedTotal": 2214.0},
             "stress": {"avgLevel": 31.0, "maxLevel": 88, "qualifier": "BALANCED",
                        "restProportion": 0.4, "lowStressProportion": 0.3,
                        "mediumStressProportion": 0.1, "highStressProportion": 0.05,
                        "activityProportion": 0.1, "uncategorizedProportion": 0.05},
             "heartRate": {"maxValue": 151, "minValue": 48, "restingValue": 52},
             "intensityMinutes": {"goal": 150, "vigorous": 12},
             "pulseOx": {"avgValue": 96.0, "minValue": 89.0},
             "includesWellnessData": true}
            """,
        )
        assertEquals(2214.0, day.calories?.burnedTotal!!, 0.0)
        assertEquals(512.0, day.calories?.burnedActive!!, 0.0)
        assertEquals(31, day.stress?.avgLevel)
        assertEquals(88, day.stress?.maxLevel)
        assertEquals("BALANCED", day.stress?.qualifier)
        assertEquals(0.05, day.stress?.uncategorizedProportion!!, 0.0)
        // Vigorous minutes count double, a missing moderate value is zero.
        assertEquals(24, day.intensityMinutes?.total)
        assertTrue(day.hasWellnessData)
        assertNull(IntensityMinutesV2(goal = 150).total)
        assertFalse(DailySummaryV2(includesWellnessData = false).hasWellnessData)
        assertFalse(DailySummaryV2(calories = CaloriesV2(burnedTotal = 1.0)).hasWellnessData)
    }

    @Test
    fun stressAndHydrationRanges() {
        val stress = parse(
            ListSerializer(StressDay.serializer()),
            """
            [{"calendarDate": "2026-11-02",
              "values": {"overallStressLevel": 27, "restStressDuration": 12000.0,
                         "lowStressDuration": 9000, "mediumStressDuration": 2400,
                         "highStressDuration": 600}}]
            """,
        )
        assertEquals(27, stress.single().values?.overallStressLevel)
        assertEquals(12000, stress.single().values?.restStressDuration)
        assertEquals(600, stress.single().values?.highStressDuration)

        // Hydration arrives wrapped in an object; the first array inside is the list.
        val hydration = parse(
            ListSerializer(HydrationDay.serializer()),
            """{"data": [{"calendarDate": "2026-11-02", "values": {"valueInML": 1800.0, "goalInML": 2500.0}}]}""",
        )
        assertEquals(1800.0, hydration.single().values?.valueInML!!, 0.0)
        assertEquals(2500.0, hydration.single().values?.goalInML!!, 0.0)
        assertEquals(HydrationDay(), HydrationDay(calendarDate = null, values = null))
    }

    @Test
    fun spo2AndHeartRateDay() {
        val spo2 = parse(
            Spo2Day.serializer(),
            """{"calendarDate": "2026-11-02", "averageSpO2": 95.5, "lowestSpO2": 88.0,
                "latestSpO2": 97, "avgSleepSpO2": 94.0, "lastSevenDaysAvgSpO2": 95.0}""",
        )
        assertEquals(88, spo2.lowestSpO2)
        assertEquals(97, spo2.latestSpO2)
        assertEquals(94.0, spo2.avgSleepSpO2!!, 0.0)

        val hr = HeartRateDay(restingHeartRate = 50)
        assertTrue(hr.samples().isEmpty())
        assertEquals(50, hr.restingHeartRate)
    }

    @Test
    fun bodyBatteryUsesTheDescriptorIndexes() {
        val day = parse(
            BodyBatteryDay.serializer(),
            """
            {"date": "2026-11-02", "charged": 60, "drained": 55.0,
             "bodyBatteryValueDescriptorDTOList": [
               {"bodyBatteryValueDescriptorIndex": 1, "bodyBatteryValueDescriptorKey": "timestamp"},
               {"bodyBatteryValueDescriptorIndex": 0, "bodyBatteryValueDescriptorKey": "bodyBatteryLevel"}],
             "bodyBatteryValuesArray": [[25, 1793570400000], [80, 1793592000000], [41, 1793628000000]],
             "bodyBatteryActivityEvent": [{"eventType": "SLEEP", "eventStartTimeGmt": "2026-11-01T22:00:00.0",
                                          "durationInMilliseconds": 28800000, "bodyBatteryImpact": 55}]}
            """,
        )
        assertEquals(80, day.highest)
        assertEquals(25, day.lowest)
        assertEquals(55, day.drained)
        assertEquals("SLEEP", day.bodyBatteryActivityEvent?.single()?.eventType)
        assertEquals(55, day.bodyBatteryActivityEvent?.single()?.bodyBatteryImpact)

        val empty = BodyBatteryDay(date = "2026-11-03")
        assertNull(empty.highest)
        assertNull(empty.lowest)
    }

    @Test
    fun heartRateZonesAndUserSettings() {
        val zones = parse(
            ListSerializer(HeartRateZones.serializer()),
            """
            [{"sport": "DEFAULT", "trainingMethod": "HR_RESERVE", "maxHeartRateUsed": 190,
              "restingHeartRateUsed": 50, "lactateThresholdHeartRateUsed": 170.0,
              "zone1Floor": 120, "zone2Floor": 140, "zone3Floor": 155, "zone4Floor": 168, "zone5Floor": 180}]
            """,
        ).single()
        assertEquals(listOf(120, 140, 155, 168, 180), zones.floors)
        assertEquals(170, zones.lactateThresholdHeartRateUsed)
        assertEquals(listOf(120, 140), HeartRateZones(zone1Floor = 120, zone2Floor = 140).floors)

        val settings = parse(
            UserSettings.serializer(),
            """{"displayName": "synthetic", "measurementSystem": "statute_us", "timeZone": "Asia/Dubai",
                "preferredLocale": "en", "firstDayOfWeek": {"dayName": "monday"},
                "timeFormat": {"formatKey": "time_twenty_four_hr"}}""",
        )
        assertFalse(settings.isMetric)
        assertEquals("monday", settings.firstDayOfWeek?.dayName)
        assertEquals("time_twenty_four_hr", settings.timeFormat?.formatKey)
        assertTrue(UserSettings().isMetric)
    }

    @Test
    fun weightRangeEntriesAreSortedAndFallBackToTheLatest() {
        val range = WeightRange(
            dailyWeightSummaries = listOf(
                DailyWeightSummary(latestWeight = WeightEntry(date = 300L, weight = 80_000.0)),
                DailyWeightSummary(
                    allWeightMetrics = listOf(
                        WeightEntry(date = 200L, weight = 81_000.0),
                        WeightEntry(date = 100L, weight = 82_000.0),
                    ),
                ),
            ),
        )
        assertEquals(listOf(100L, 200L, 300L), range.entries().map { it.date })
        assertEquals(80.0, range.entries().last().weightKg!!, 1e-9)
        assertTrue(WeightRange().entries().isEmpty())
    }

    @Test
    fun polylineAndMetricDescriptors() {
        val polyline = GeoPolyline(
            minLat = -33.1,
            maxLat = -33.0,
            minLon = 68.0,
            maxLon = 68.1,
            startPoint = GeoPoint(lat = -33.0, lon = 68.0),
            endPoint = GeoPoint(lat = -33.1, lon = 68.1),
            polyline = listOf(GeoPoint(lat = -33.0, lon = 68.0, valid = true)),
        )
        assertEquals(-33.1, polyline.endPoint?.lat!!, 0.0)
        val descriptor = MetricDescriptor(
            key = "directSpeed",
            metricsIndex = 2,
            unit = MetricUnit(key = "mps", factor = 1.0),
        )
        assertEquals("mps", descriptor.unit?.key)
        assertEquals(listOf(1.0, null), MetricRow(listOf(1.0, null)).metrics)
        assertEquals("Asia/Dubai", TimeZoneUnit("Asia/Dubai").timeZone)
    }
}
