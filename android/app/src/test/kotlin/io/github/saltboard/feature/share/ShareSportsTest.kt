// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.GeoPolyline
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Hero and default metrics of the sports ShareContentTest does not cover (3.2 table). */
class ShareSportsTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun content(type: String, summary: ActivitySummary, details: ActivityDetails? = null) =
        buildShareContent(
            Activity(activityTypeDTO = ActivityType(typeKey = type), summaryDTO = summary),
            details,
            null,
        )

    private val summary = ActivitySummary(
        distance = 25_400.0,
        duration = 3600.0,
        averageMovingSpeed = 7.1,
        maxSpeed = 12.0,
        averageHR = 132.0,
        elevationGain = 210.0,
    )

    @Test
    fun rideShowsSpeedAndClimb() {
        val c = content("road_biking", summary)
        assertEquals(ShareSport.Ride, c.sport)
        assertEquals(ShareMetricKind.Distance, c.hero?.kind)
        assertEquals(
            listOf(ShareMetricKind.Duration, ShareMetricKind.AvgSpeed, ShareMetricKind.ElevGain),
            c.metrics.take(3).map { it.kind },
        )
        assertTrue(c.metrics.none { it.kind == ShareMetricKind.AvgPace })
    }

    /** Rowing on the machine and on the water: distance, time and the split per 500 m (#260). */
    @Test
    fun rowingShowsTheSplitPer500m() {
        listOf("indoor_rowing", "rowing_v2").forEach { type ->
            val c = content(type, summary.copy(distance = 5_000.0, averageMovingSpeed = 4.0))
            assertEquals(ShareMetricKind.Distance, c.hero?.kind)
            assertEquals(
                listOf(ShareMetricKind.Duration, ShareMetricKind.Pace500, ShareMetricKind.AvgHr),
                c.metrics.take(3).map { it.kind },
            )
            assertEquals(
                ShareMetric(ShareMetricKind.Pace500, "2:05", "/500 m"),
                c.metrics.first { it.kind == ShareMetricKind.Pace500 },
            )
            // Never a pace per 100 m or per km for a rowing session.
            assertTrue(
                c.metrics.none {
                    it.kind == ShareMetricKind.Pace100 || it.kind == ShareMetricKind.AvgPace
                },
            )
        }
        // Other sports never offer the split.
        assertTrue(content("running", summary).metrics.none { it.kind == ShareMetricKind.Pace500 })
        assertTrue(
            content("strength_training", summary).metrics.none {
                it.kind == ShareMetricKind.Pace500
            },
        )
    }

    @Test
    fun openWaterSwimIsInMetersWithPacePer100() {
        val c =
            content(
                "open_water_swimming",
                summary.copy(distance = 1850.0, averageMovingSpeed = 0.8),
            )
        assertEquals(ShareSport.OpenWater, c.sport)
        assertEquals(ShareMetric(ShareMetricKind.Distance, "1,850", "m"), c.hero)
        assertEquals(
            listOf(ShareMetricKind.Duration, ShareMetricKind.Pace100, ShareMetricKind.AvgHr),
            c.metrics.take(3).map { it.kind },
        )
        assertTrue(c.metrics.none { it.kind == ShareMetricKind.MaxSpeed })
    }

    @Test
    fun poolSwimWithoutIntervalsSkipsThem() {
        val c = content("lap_swimming", summary.copy(distance = 1000.0, averageMovingSpeed = 0.9))
        assertEquals(ShareSport.PoolSwim, c.sport)
        assertTrue(c.metrics.none { it.kind == ShareMetricKind.Intervals })
    }

    @Test
    fun waterSportWithoutWavesLeadsWithTime() {
        val c = content("kitesurfing", summary)
        assertEquals(ShareSport.WaterSport, c.sport)
        assertEquals(ShareMetricKind.Duration, c.hero?.kind)
        assertEquals(ShareMetricKind.MaxSpeed, c.metrics.first().kind)
        // Elevation is never shared for water sports.
        assertTrue(c.metrics.none { it.kind == ShareMetricKind.ElevGain })
    }

    @Test
    fun shortDistancesUseMetersOrFeet() {
        val c = content("walking", summary.copy(distance = 420.0))
        assertEquals("m", c.hero?.unit)
        assertEquals("420", c.hero?.number)
    }

    @Test
    fun invalidAndIncompleteTrackPointsAreDropped() {
        val details = ActivityDetails(
            geoPolylineDTO = GeoPolyline(
                polyline = listOf(
                    GeoPoint(lat = -33.10, lon = 68.10),
                    GeoPoint(lat = null, lon = 68.11),
                    GeoPoint(lat = -33.12, lon = 68.12, valid = false),
                    GeoPoint(lat = -33.13, lon = 68.13, valid = true),
                ),
            ),
        )
        val c = content("running", summary, details)
        assertEquals(listOf(-33.10 to 68.10, -33.13 to 68.13), c.tracks.single())
        assertTrue(c.hasTrack)
        assertFalse(content("running", summary).hasTrack)
    }
}
