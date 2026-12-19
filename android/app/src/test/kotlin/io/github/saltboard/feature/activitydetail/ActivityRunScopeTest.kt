// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The run scope of the activity detail (a run's stats, charts and local times, the run bands) and
 * the imperial units of its stats.
 */
class ActivityRunScopeTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    @Test
    fun runScopeHasRunStatsChartsAndLocalTimes() {
        val start = 1_930_228_277L // 2031-03-02T14:31:17Z
        val run = ActivityRun(
            number = 1, startEpochSeconds = start, endEpochSeconds = start + 105, timerSeconds = 115.0,
            distanceMeters = 512.34, avgSpeed = 4.412, maxSpeed = 6.183, calories = 9, avgHr = 97.62, maxHr = 104,
            lats = listOf(-33.04, -33.05), lons = listOf(68.26, 68.25),
        )
        val other = run.copy(
            number = 2,
            distanceMeters = 900.0,
            startEpochSeconds = start + 200,
            endEpochSeconds =
                start + 300,
        )
        val details = io.github.saltboard.data.model.ActivityDetails(
            metricDescriptors = listOf(
                io.github.saltboard.data.model.MetricDescriptor(
                    key = "directTimestamp",
                    metricsIndex = 0,
                ),
                io.github.saltboard.data.model.MetricDescriptor(
                    key = "directHeartRate",
                    metricsIndex = 1,
                ),
                io.github.saltboard.data.model.MetricDescriptor(
                    key = "directSpeed",
                    metricsIndex = 2,
                ),
            ),
            activityDetailMetrics = listOf(
                (start - 10) to 80.0,
                start to 90.0,
                (start + 60) to 100.0,
                (start + 105) to 95.0,
                (start + 106) to 70.0,
            ).map { (t, hr) ->
                io.github.saltboard.data.model.MetricRow(listOf(t * 1000.0, hr, 5.0))
            },
        )
        val ui = requireNotNull(
            buildRunsUi(
                ActivityRuns(listOf(run, other), 11, 220.0, 6.0),
                850.0,
                details,
                water = true,
                utcOffsetSeconds =
                    4 * 3600,
            ),
        )
        val scope = requireNotNull(ui.scope(1))
        assertFalse(scope.isLongest)
        assertTrue(requireNotNull(ui.scope(2)).isLongest)
        assertNull(ui.scope(null))
        assertEquals(
            listOf(
                R.string.act_stat_distance to "512",
                R.string.act_stat_duration to "1:55",
                R.string.act_stat_avg_speed to "15.9",
                R.string.act_stat_max_speed to "22.3",
                R.string.act_stat_avg_hr to "98",
                R.string.act_stat_max_hr to "104",
                R.string.act_stat_calories to "9",
            ),
            scope.stats.map { it.label to it.value.number },
        )
        assertTrue(scope.stats.first { it.label == R.string.act_stat_avg_hr }.dimmed)
        // Only rows inside [start, end], x in minutes from the run start.
        assertEquals(listOf(0.0, 1.0, 1.75), scope.heartRate!!.x)
        assertEquals(listOf(90.0, 100.0, 95.0), scope.heartRate!!.y)
        assertEquals(18.0, scope.speed!!.y.first(), 1e-9)
        assertEquals(java.time.LocalTime.of(18, 31, 17), scope.startLocal)
        assertEquals(java.time.LocalTime.of(18, 33, 2), scope.endLocal)
        assertTrue(scope.hasGps)
    }

    @Test
    fun runBandsMapEpochWindowsToElapsedMinutes() {
        val start = 1_930_228_277L
        // Rows every 60 s from the activity start; elapsed time in seconds.
        val details = io.github.saltboard.data.model.ActivityDetails(
            metricDescriptors = listOf(
                io.github.saltboard.data.model.MetricDescriptor(
                    key = "directTimestamp",
                    metricsIndex = 0,
                ),
                io.github.saltboard.data.model.MetricDescriptor(
                    key = "sumElapsedDuration",
                    metricsIndex = 1,
                ),
            ),
            activityDetailMetrics = (0..10).map { i ->
                io.github.saltboard.data.model.MetricRow(
                    listOf((start + 60L * i) * 1000.0, 60.0 * i),
                )
            },
        )
        val runs = ActivityRuns(
            listOf(
                ActivityRun(
                    number = 1,
                    startEpochSeconds = start + 90,
                    endEpochSeconds =
                        start + 180,
                ),
                ActivityRun(number = 2, startEpochSeconds = start + 300, elapsedSeconds = 60.0),
                ActivityRun(number = 3, endEpochSeconds = start + 400),
            ),
        )
        val bands = runChartBands(runs, details)
        assertEquals(2, bands.size)
        assertEquals(1.5, bands[0].start, 1e-9)
        assertEquals(3.0, bands[0].endInclusive, 1e-9)
        assertEquals(5.0, bands[1].start, 1e-9)
        assertEquals(6.0, bands[1].endInclusive, 1e-9)
        assertEquals(bands, requireNotNull(buildRunsUi(runs, 600.0, details)).chartBands)
        assertTrue(runChartBands(runs, null).isEmpty())
    }

    @Test
    fun utcOffsetFromLocalAndGmtStart() {
        val s =
            ActivitySummary(
                startTimeLocal = "2031-03-02T16:27:09.0",
                startTimeGMT = "2031-03-02T12:27:09.0",
            )
        assertEquals(4 * 3600L, utcOffsetSeconds(s))
        assertNull(utcOffsetSeconds(ActivitySummary(startTimeLocal = "2031-03-02T16:27:09.0")))
    }

    @Test
    fun runStatsInImperialUnits() {
        val summary = ActivitySummary(
            distance = 8046.72,
            duration = 2400.0,
            averageMovingSpeed = 3.0,
            elevationGain = 25.0,
            strideLength = 112.0,
        )
        val stats = statsFor(DetailKind.Run, summary, units = UnitSystem.Imperial)
        val byLabel = stats.associate { it.label to it.value }
        assertEquals(StatValue("5.00", "mi"), byLabel[R.string.act_stat_distance])
        assertEquals(StatValue("8:56", "/mi"), byLabel[R.string.act_stat_avg_pace])
        assertEquals(StatValue("82", "ft"), byLabel[R.string.act_stat_elevation_gain])
        assertEquals(StatValue("3.67", "ft"), byLabel[R.string.act_stat_stride])
        // The comparison counts palms, not feet: 25 m is one palm in both systems.
        val gain = stats.first { it.label == R.string.act_stat_elevation_gain }
        assertEquals(4, gain.comparison!!.quarters)
    }

    @Test
    fun imperialSpeedAndWaterTemperatureButSwimsInMeters() {
        val imperial = UnitSystem.Imperial
        assertEquals(StatValue("13.3", "mph"), ActivityFormat.speed(5.957, imperial))
        assertEquals(StatValue("21.4", "km/h"), ActivityFormat.speed(5.957))
        assertEquals(StatValue("328", "ft"), ActivityFormat.distance(100.0, imperial))
        val swim = statsFor(
            DetailKind.Swim,
            ActivitySummary(distance = 1200.0, averageTemperature = 28.0),
            units = imperial,
        ).associate { it.label to it.value }
        assertEquals(StatValue("1,200", "m"), swim[R.string.act_stat_distance_approx])
        assertEquals(StatValue("82", "°F"), swim[R.string.act_stat_water_temp])
    }
}
