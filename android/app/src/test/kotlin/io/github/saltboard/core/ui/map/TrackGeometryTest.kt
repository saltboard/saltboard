// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import io.github.saltboard.data.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackGeometryTest {
    @Test
    fun boundsCoverAllValidPoints() {
        val geometry = TrackGeometry.of(
            listOf(
                GeoPoint(lat = -33.0485, lon = 68.2635, valid = true),
                GeoPoint(lat = -33.0505, lon = 68.2588, valid = true),
                GeoPoint(lat = 30.0, lon = 60.0, valid = false),
                GeoPoint(lat = null, lon = 68.0),
                GeoPoint(lat = 0.0, lon = 0.0),
                GeoPoint(lat = -33.0499, lon = 68.2598),
            ),
        )
        assertEquals(3, geometry.points.size)
        val b = geometry.bounds!!
        assertEquals(-33.0485, b.north, 1e-9)
        assertEquals(-33.0505, b.south, 1e-9)
        assertEquals(68.2635, b.east, 1e-9)
        assertEquals(68.2588, b.west, 1e-9)
        assertEquals(-33.0485 to 68.2635, geometry.start)
        assertEquals(-33.0499 to 68.2598, geometry.end)
        assertTrue(geometry.hasLine)
    }

    @Test
    fun tinyTracksAreWidenedToMinimumSpan() {
        val b = TrackGeometry.boundsOf(listOf(25.0 to 55.0))!!
        assertEquals(TrackGeometry.MIN_SPAN_DEGREES, b.north - b.south, 1e-12)
        assertEquals(TrackGeometry.MIN_SPAN_DEGREES, b.east - b.west, 1e-12)
        assertEquals(25.0, (b.north + b.south) / 2, 1e-12)
    }

    @Test
    fun emptyTrackHasNoBounds() {
        val geometry = TrackGeometry.of(emptyList())
        assertNull(geometry.bounds)
        assertFalse(geometry.hasLine)
    }
}
