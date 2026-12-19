// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.ui.unit.dp
import io.github.saltboard.data.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The map's pure calculations around [TrackMap] (#29): what the camera fits ([cameraBounds]), the
 * camera padding on small maps ([fitPadding]), the fallback style ([fallbackStyleJson]) and the
 * edges of [TrackGeometry] (out-of-range points, bounds at the poles and the antimeridian).
 */
class TrackCameraTest {
    private val track = TrackGeometry.of(
        listOf(
            GeoPoint(lat = -33.040, lon = 68.240),
            GeoPoint(lat = -33.060, lon = 68.270),
        ),
    )
    private val wave = TrackRun(number = 2, points = listOf(-33.050 to 68.250, -33.052 to 68.256))
    private val oneFix = TrackRun(number = 3, points = listOf(-33.045 to 68.245))

    @Test
    fun theCameraFitsTheWholeTrackInSessionScope() {
        assertEquals(track.bounds, cameraBounds(track, listOf(wave), selected = null))
    }

    @Test
    fun theCameraFitsTheSelectedRun() {
        assertEquals(wave.bounds, cameraBounds(track, listOf(wave, oneFix), selected = 2))
    }

    @Test
    fun aRunWithoutALineOrAnUnknownRunFallsBackToTheTrack() {
        assertEquals(track.bounds, cameraBounds(track, listOf(wave, oneFix), selected = 3))
        assertEquals(track.bounds, cameraBounds(track, listOf(wave), selected = 9))
    }

    @Test
    fun nothingToFitWithoutATrackOrRun() {
        assertNull(cameraBounds(TrackGeometry.of(emptyList()), emptyList(), selected = null))
    }

    @Test
    fun thePaddingStaysWhenTheMapIsLarge() {
        val padding = intArrayOf(144, 144, 144, 168)
        assertEquals(
            FitPadding(left = 144, top = 144, right = 144, bottom = 168),
            fitPadding(padding, width = 1080, height = 1200),
        )
    }

    @Test
    fun thePaddingNeverEatsASmallMap() {
        val padding = intArrayOf(144, 300, 144, 168)
        // Sides at most a third of the width, top half and bottom a quarter of the height.
        assertEquals(
            FitPadding(left = 100, top = 200, right = 100, bottom = 100),
            fitPadding(padding, width = 300, height = 400),
        )
    }

    @Test
    fun theFallbackStyleIsABackgroundInTheGivenColour() {
        val json = fallbackStyleJson(0xFF0A1B2C.toInt())
        assertTrue(json, json.startsWith("""{"version":8,"""))
        assertTrue(json, json.contains(""""background-color":"#0A1B2C""""))
        // Alpha is dropped: a style colour is opaque.
        assertTrue(fallbackStyleJson(0x800A1B2C.toInt()).contains("#0A1B2C"))
    }

    @Test
    fun pointsOutsideTheEarthAreDropped() {
        val geometry = TrackGeometry.of(
            listOf(
                GeoPoint(lat = 91.0, lon = 10.0),
                GeoPoint(lat = 10.0, lon = -181.0),
                GeoPoint(lat = Double.NaN, lon = 10.0),
                GeoPoint(lat = 10.0, lon = Double.NaN),
                GeoPoint(lat = 10.0, lon = 20.0),
            ),
        )
        assertEquals(listOf(10.0 to 20.0), geometry.points)
    }

    @Test
    fun boundsWidenedAtThePoleAndTheAntimeridianStayOnTheEarth() {
        val b = TrackGeometry.boundsOf(listOf(90.0 to 180.0))!!
        assertEquals(90.0, b.north, 0.0)
        assertEquals(180.0, b.east, 0.0)
        assertEquals(90.0 - TrackGeometry.MIN_SPAN_DEGREES / 2, b.south, 1e-12)
        assertEquals(180.0 - TrackGeometry.MIN_SPAN_DEGREES / 2, b.west, 1e-12)
    }

    @Test
    fun aLongTrackIsNotWidened() {
        val b = TrackGeometry.boundsOf(listOf(10.0 to 20.0, 11.0 to 22.0))!!
        assertEquals(TrackBounds(north = 11.0, east = 22.0, south = 10.0, west = 20.0), b)
        assertEquals(1.0, b.latSpan, 0.0)
        assertEquals(2.0, b.lonSpan, 0.0)
    }

    @Test
    fun theHeaderCameraPaddingAddsTheStatusBarOnTop() {
        val padding = TrackMapDefaults.cameraPadding(extraTop = 24.dp)
        assertEquals(72.dp, padding.calculateTopPadding())
        assertEquals(56.dp, padding.calculateBottomPadding())
    }
}
