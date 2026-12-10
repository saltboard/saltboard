// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivitySummary
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The stats grid per sport (docs/ux-activity-extras.md §1.2.1): which tiles each kind shows and in what
 * order, with every optional tile filled from a synthetic summary.
 */
class StatsPerSportTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private val full = ActivitySummary(
        distance = 10_000.0,
        duration = 3000.0,
        movingDuration = 2900.0,
        averageMovingSpeed = 10_000.0 / 2900.0,
        maxSpeed = 5.0,
        averageHR = 150.0,
        maxHR = 178.0,
        averageRunCadence = 172.0,
        strideLength = 112.0,
        elevationGain = 85.0,
        averagePower = 240.0,
        trainingEffect = 3.4,
        moderateIntensityMinutes = 20,
        vigorousIntensityMinutes = 15,
        steps = 8800,
        averageSWOLF = 38.0,
        totalNumberOfStrokes = 640.0,
        averageSwimCadence = 28.0,
        averageStrokeDistance = 1.85,
        averageTemperature = 27.0,
    )

    private fun labels(items: List<StatItem>) = items.map { it.label }

    @Test
    fun runShowsCadenceStridePowerAndTrainingEffect() {
        val stats = statsFor(DetailKind.Run, full)
        assertEquals(
            listOf(
                R.string.act_stat_distance,
                R.string.act_stat_duration,
                R.string.act_stat_avg_pace,
                R.string.act_stat_avg_hr,
                R.string.act_stat_max_hr,
                R.string.act_stat_cadence,
                R.string.act_stat_stride,
                R.string.act_stat_elevation_gain,
                R.string.act_stat_power,
                R.string.act_stat_training_effect,
                R.string.act_stat_intensity_minutes,
            ),
            labels(stats),
        )
        assertEquals(StatValue("172", "spm"), stats[5].value)
        assertEquals(StatValue("240", "W"), stats[8].value)
        assertEquals(StatValue("3.4"), stats[9].value)
        assertEquals(StatValue("50", "min"), stats[10].value)
        // Elevation gain gets the playful comparison.
        assertNotNull(stats[7].comparison)
    }

    @Test
    fun poolSwimShowsStrokesAndDimmedHeartRate() {
        val stats = statsFor(DetailKind.Swim, full.copy(distance = 1500.0))
        assertEquals(
            listOf(
                R.string.act_stat_distance_approx,
                R.string.act_stat_duration,
                R.string.act_stat_avg_pace,
                R.string.act_stat_swolf,
                R.string.act_stat_strokes,
                R.string.act_stat_stroke_rate,
                R.string.act_stat_stroke_distance,
                R.string.act_stat_water_temp,
                R.string.act_stat_moving_time,
                R.string.act_stat_avg_hr,
                R.string.act_stat_max_hr,
            ),
            labels(stats),
        )
        assertEquals(StatValue("1,500", "m"), stats[0].value)
        assertEquals(StatValue("1.85", "m"), stats[6].value)
        assertTrue(stats.takeLast(2).all { it.dimmed })
        // Wrist HR in water is unreliable; elevation is never shown for swims.
        assertTrue(stats.none { it.label == R.string.act_stat_elevation_gain })
    }

    @Test
    fun cyclingShowsSpeedsAndPower() {
        val stats = statsFor(DetailKind.Cycling, full, units = UnitSystem.Imperial)
        assertEquals(
            listOf(
                R.string.act_stat_distance,
                R.string.act_stat_duration,
                R.string.act_stat_avg_speed,
                R.string.act_stat_max_speed,
                R.string.act_stat_elevation_gain,
                R.string.act_stat_avg_hr,
                R.string.act_stat_max_hr,
                R.string.act_stat_power,
                R.string.act_stat_intensity_minutes,
            ),
            labels(stats),
        )
        assertEquals("mi", stats[0].value.unit)
        assertEquals("mph", stats[3].value.unit)
        assertEquals("ft", stats[4].value.unit)
    }

    @Test
    fun waterSportsDimHeartRateAndSkipElevation() {
        val stats = statsFor(DetailKind.WaterSport, full)
        assertEquals(R.string.act_stat_session_time, stats.first().label)
        assertTrue(stats.none { it.label == R.string.act_stat_elevation_gain })
        assertTrue(stats.filter { it.label == R.string.act_stat_avg_hr }.all { it.dimmed })
    }

    @Test
    fun unreliableElevationIsDimmedWithoutAComparison() {
        val stats = statsFor(DetailKind.Walk, full, elevationUnreliable = true)
        val gain = stats.single { it.label == R.string.act_stat_elevation_gain }
        assertTrue(gain.dimmed)
        assertNull(gain.comparison)
    }

    @Test
    fun genericActivitiesShowStepsAndTrainingEffect() {
        val stats = statsFor(DetailKind.Generic, full)
        assertTrue(R.string.act_stat_training_effect in labels(stats))
        assertTrue(R.string.act_stat_steps in labels(stats))
    }

    @Test
    fun kindsFollowTheActivityGroup() {
        assertEquals(DetailKind.Run, DetailKind.of("trail_running"))
        assertEquals(DetailKind.Walk, DetailKind.of("hiking"))
        assertEquals(DetailKind.Cycling, DetailKind.of("road_biking"))
        assertEquals(DetailKind.Swim, DetailKind.of("lap_swimming"))
        assertEquals(DetailKind.Wakesurf, DetailKind.of("wakesurfing"))
        assertEquals(DetailKind.WaterSport, DetailKind.of("stand_up_paddleboarding"))
        assertEquals(DetailKind.Generic, DetailKind.of("strength_training"))
        assertEquals(DetailKind.Generic, DetailKind.of(null))
        assertTrue(DetailKind.Wakesurf.isWater)
        assertFalse(DetailKind.Run.isWater)
    }

    @Test
    fun chartSeriesStats() {
        val series = ChartSeries(listOf(0.0, 1.0, 2.0), listOf(100.0, 140.0, 120.0))
        assertEquals(120.0, series.average, 1e-9)
        assertEquals(140.0, series.max, 1e-9)
        val empty = ChartSeries(emptyList(), emptyList())
        assertEquals(0.0, empty.average, 0.0)
        assertEquals(0.0, empty.max, 0.0)
    }

    @Test
    fun speedSeriesNeedsAMovingTrack() {
        assertNull(speedSeries(null))
        val body = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/activity_details_wakesurfing.json"),
        )
            .readText()
        val details = GarminJson.decodeGarmin(ActivityDetails.serializer(), body)!!
        val hr = heartRateSeries(details)
        assertNotNull(hr)
        val speed = speedSeries(details, UnitSystem.Imperial)
        if (speed != null) {
            assertEquals(speed.x.size, speed.y.size)
            assertTrue(speed.y.all { it >= 0.0 })
        }
    }
}
