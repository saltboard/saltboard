// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.metric.SessionSport
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Privacy trimming, camera fit, options and file naming of the share image
 * (docs/ux-activity-extras.md 3).
 */
class ShareModelTest {
    /** A straight made-up track due north in the open sea: one point every ~11.1 m. */
    private fun line(meters: Int): List<LatLon> = (0..meters / 10).map {
        (-31.5 + it * 0.0001) to
            62.5
    }

    private fun length(points: List<LatLon>) = points.zipWithNext().sumOf { (a, b) ->
        haversineMeters(a, b)
    }

    @Test
    fun trimsTwoHundredMetersFromEachEnd() {
        val track = line(5000)
        val total = length(track)
        val trimmed = trimTrack(track)
        assertEquals(total - 400.0, length(trimmed), 0.5)
        assertEquals(200.0, haversineMeters(track.first(), trimmed.first()), 0.5)
        assertEquals(200.0, haversineMeters(track.last(), trimmed.last()), 0.5)
    }

    @Test
    fun shortTracksLoseTenPercentAtEachEnd() {
        val track = line(600)
        val total = length(track)
        val trimmed = trimTrack(track)
        assertEquals(total * 0.8, length(trimmed), 0.5)
        assertEquals(total * 0.1, haversineMeters(track.first(), trimmed.first()), 0.5)
    }

    @Test
    fun trimmingOffKeepsTheTrack() {
        val track = line(600)
        assertEquals(track, trimTrack(track, enabled = false))
        assertTrue(trimTrack(listOf(-31.5 to 62.5)).size == 1)
    }

    @Test
    fun markersNearTheEndsAreDropped() {
        val track = line(5000)
        val markers = listOf(track[5], track[200], track.last())
        assertEquals(listOf(1), markersOutsideTrim(markers, track, enabled = true))
        assertEquals(listOf(0, 1, 2), markersOutsideTrim(markers, track, enabled = false))
    }

    @Test
    fun cameraFitsTheTrackIntoTheVisiblePart() {
        val track = line(5000)
        val camera = MapCamera.fit(
            track,
            widthPx = 940,
            heightPx = 700,
            visibleHeightPx = 560,
            pixelRatio = 2.0,
        )!!
        val projected = track.map { camera.project(it) }
        assertTrue(projected.all { (x, y) -> x in 0f..940f && y in 0f..560f })
        // Centred in the visible part.
        val ys = projected.map { it.second }
        assertEquals(280f, (ys.max() + ys.min()) / 2, 1f)
        val (lat, lon) = camera.center
        assertTrue(lat < -31.0 && lon in 62.49..62.51)
    }

    @Test
    fun optionsRoundTripAndFallBack() {
        val options =
            ShareOptions(
                ShareFormat.Post,
                ShareStyle.Night,
                ShareMapMode.RouteOnly,
                hideEnds = false,
                showPlace = true,
                showName = true,
            )
        assertEquals(options, ShareOptions.decode(options.encode()))
        assertEquals(ShareOptions(), ShareOptions.decode(null))
        assertEquals(ShareOptions(), ShareOptions.decode("Banner|Neon|3D"))
    }

    /** A phone may still have the style that Day has taken the place of. */
    @Test
    fun aSavedLagoonReadsAsDay() {
        val saved = ShareOptions.decode("Post|Lagoon|None|0|1|1")
        assertEquals(ShareStyle.Day, saved.style)
        assertEquals("Post|Day|None|0|1|1", saved.encode())
    }

    /** Choices stored without the name switch keep everything else; the name stays hidden. */
    @Test
    fun choicesWithoutTheNameSwitchHideTheName() {
        assertFalse(ShareOptions().showName)
        val saved = ShareOptions.decode("Post|Night|None|0|1")
        assertEquals(ShareFormat.Post, saved.format)
        assertTrue(saved.showPlace)
        assertFalse(saved.showName)
    }

    @Test
    fun fileNameHasSportAndDateOnly() {
        assertEquals(
            "saltboard-running-2026-11-22.png",
            shareFileName("running", LocalDate.of(2026, 11, 22)),
        )
        assertEquals(
            "saltboard-kiteboarding-2026-11-29.png",
            shareFileName("kiteboarding_v2", LocalDate.of(2026, 11, 29)),
        )
        assertEquals("saltboard-activity.png", shareFileName(null, null))
    }

    @Test
    fun sportFamilies() {
        assertEquals(SessionSport.WaterSport, SessionSport.of("wakesurfing"))
        assertEquals(SessionSport.PoolSwim, SessionSport.of("lap_swimming"))
        assertEquals(SessionSport.OpenWater, SessionSport.of("open_water_swimming"))
        assertEquals(SessionSport.Hike, SessionSport.of("hiking"))
        assertEquals(SessionSport.Ride, SessionSport.of("road_biking"))
        assertEquals(SessionSport.Other, SessionSport.of("strength_training"))
    }
}
