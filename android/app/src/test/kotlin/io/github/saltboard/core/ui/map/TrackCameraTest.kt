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
 * camera inset on small maps and above the credit ([fitInset]), the fallback style
 * ([fallbackStyleJson]) and the edges of [TrackGeometry] (out-of-range points, bounds at the poles
 * and the antimeridian).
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
    fun theCameraFitsASingleFixOfTheSelectedRun() {
        // Some GPS, however little, is the run's own (#274): never the whole track.
        assertEquals(oneFix.bounds, cameraBounds(track, listOf(wave, oneFix), selected = 3))
    }

    @Test
    fun aRunWithoutGpsOrAnUnknownRunIsFramedAsTheWholeTrack() {
        val noGps = TrackRun(number = 4, points = emptyList())
        assertEquals(track.bounds, cameraBounds(track, listOf(wave, noGps), selected = 4))
        assertEquals(track.bounds, cameraBounds(track, listOf(wave), selected = 9))
    }

    @Test
    fun theSelectionTellsAWholeActivityARouteAndNoGpsApart() {
        val noGps = TrackRun(number = 4, points = emptyList())
        val runs = listOf(wave, oneFix, noGps)
        assertEquals(TrackSelection.Whole, trackSelection(runs, selected = null))
        assertEquals(TrackSelection.Segment(oneFix), trackSelection(runs, selected = 3))
        assertEquals(TrackSelection.NoGps(4), trackSelection(runs, selected = 4))
        assertEquals(TrackSelection.NoGps(9), trackSelection(runs, selected = 9))
    }

    @Test
    fun onlyValidPointsCountAsGps() {
        // (0, 0) is what some devices write before the first fix; NaN and out-of-range are noise.
        assertEquals(
            listOf(-33.05 to 68.25),
            TrackGeometry.validPoints(
                lats = listOf(0.0, Double.NaN, 95.0, -33.05),
                lons = listOf(0.0, 1.0, 1.0, 68.25),
            ),
        )
    }

    @Test
    fun nothingToFitWithoutATrackOrRun() {
        assertNull(cameraBounds(TrackGeometry.of(emptyList()), emptyList(), selected = null))
    }

    @Test
    fun thePaddingStaysWhenTheMapIsLarge() {
        val padding = MapInset(left = 144f, top = 144f, right = 144f, bottom = 168f)
        assertEquals(padding, fitInset(padding, creditRoom = 0f, width = 1080f, height = 1200f))
        // Padding that already covers the credit does not grow.
        assertEquals(padding, fitInset(padding, creditRoom = 168f, width = 1080f, height = 1200f))
    }

    @Test
    fun aHigherCreditTakesTheBottomInsteadOfThePadding() {
        val padding = MapInset(left = 144f, top = 144f, right = 144f, bottom = 168f)
        // More than a quarter of the height, which is the most the padding alone may take.
        assertEquals(
            padding.copy(bottom = 258f),
            fitInset(padding, creditRoom = 258f, width = 1080f, height = 780f),
        )
    }

    @Test
    fun thePaddingNeverEatsASmallMap() {
        val padding = MapInset(left = 144f, top = 300f, right = 144f, bottom = 168f)
        // Sides at most a third of the width, top half and bottom a quarter of the height.
        assertEquals(
            MapInset(left = 100f, top = 200f, right = 100f, bottom = 100f),
            fitInset(padding, creditRoom = 0f, width = 300f, height = 400f),
        )
    }

    @Test
    fun aVeryLowMapKeepsAQuarterOfItsHeightForTheTrack() {
        val padding = MapInset(left = 48f, top = 48f, right = 48f, bottom = 56f)
        for (height in listOf(120f, 80f, 40f)) {
            val inset = fitInset(padding, creditRoom = 90f, width = 300f, height = height)
            assertEquals("$height", height / 2, inset.bottom, 0.01f)
            assertTrue("$height: $inset", height - inset.top - inset.bottom >= height / 4 - 0.01f)
        }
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
    }

    @Test
    fun theHeaderCameraPaddingAddsTheStatusBarOnTop() {
        val padding = TrackMapDefaults.cameraPadding(extraTop = 24.dp)
        assertEquals(72.dp, padding.calculateTopPadding())
        assertEquals(56.dp, padding.calculateBottomPadding())
    }
}
