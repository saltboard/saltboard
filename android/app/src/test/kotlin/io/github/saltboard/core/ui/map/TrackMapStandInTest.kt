// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import io.github.saltboard.data.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stand-in map's projection ([standInPoints]): north up, west left, fitted and centred. */
class TrackMapStandInTest {
    private val inset = StandInInset(left = 10f, top = 20f, right = 10f, bottom = 30f)

    /** A made-up L-shaped track at sea: north, then east. */
    private val geometry = TrackGeometry.of(
        listOf(
            GeoPoint(lat = -33.060, lon = 68.250),
            GeoPoint(lat = -33.050, lon = 68.250),
            GeoPoint(lat = -33.050, lon = 68.270),
        ),
    )

    @Test
    fun northIsUpAndWestIsLeft() {
        val (south, north, east) = standInPoints(geometry, 400f, 300f, inset)
        assertEquals(south.x, north.x, 0.01f)
        assertTrue("north is above south", north.y < south.y)
        assertEquals(north.y, east.y, 0.01f)
        assertTrue("east is right of west", east.x > north.x)
    }

    @Test
    fun theTrackFitsInsideTheInsetAndIsCentred() {
        val points = standInPoints(geometry, 400f, 300f, inset)
        val minX = points.minOf { it.x }
        val maxX = points.maxOf { it.x }
        val minY = points.minOf { it.y }
        val maxY = points.maxOf { it.y }
        assertTrue(minX >= 10f - 0.01f && maxX <= 390f + 0.01f)
        assertTrue(minY >= 20f - 0.01f && maxY <= 270f + 0.01f)
        // One axis fills its side of the box; the other is centred in it.
        val fillsWidth = maxX - minX > 379f
        val fillsHeight = maxY - minY > 249f
        assertTrue(fillsWidth || fillsHeight)
        assertEquals(200f, (minX + maxX) / 2, 0.5f)
        assertEquals(145f, (minY + maxY) / 2, 0.5f)
    }

    @Test
    fun noPointsOrNoSpaceDrawNothing() {
        val empty = TrackGeometry.of(emptyList())
        assertEquals(emptyList<Any>(), standInPoints(empty, 400f, 300f, inset))
        assertEquals(emptyList<Any>(), standInPoints(geometry, 0f, 300f, inset))
    }

    @Test
    fun aLapIsProjectedWithTheCameraOnTheLap() {
        // The camera fits the lap's bounds: the lap fills the box, the rest of the track lies
        // outside it, as on the map.
        val lap = listOf(-33.050 to 68.250, -33.050 to 68.270)
        val bounds = TrackGeometry.boundsOf(lap)
        val (west, east) = standInPoints(lap, bounds, 400f, 300f, inset)
        assertEquals(10f, west.x, 0.5f)
        assertEquals(390f, east.x, 0.5f)
        val (south) = standInPoints(geometry.points, bounds, 400f, 300f, inset)
        assertTrue("the track's south end is below the box", south.y > 270f)
    }

    @Test
    fun aSinglePointSitsInTheMiddle() {
        val one = TrackGeometry.of(listOf(GeoPoint(lat = -33.05, lon = 68.25)))
        val (point) = standInPoints(one, 400f, 300f, inset)
        assertEquals(200f, point.x, 0.5f)
        assertEquals(145f, point.y, 0.5f)
    }
}
