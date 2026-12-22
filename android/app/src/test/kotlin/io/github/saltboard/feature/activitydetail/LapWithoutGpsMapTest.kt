// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.ui.map.TrackGeometry
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.ui.map.cameraBounds
import io.github.saltboard.core.ui.map.lapMapLook
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.data.model.ActivityRuns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The map of a walk that went indoors (#274): lap 2 has no GPS point, lap 3 only a few drifting
 * fixes (fixtures/fit/make_synthetic_fit.py, `walk_indoor`). The track comes from the FIT file, as
 * when Garmin answers the details with 404. A selected lap shows the points it has, however few;
 * a lap without any shows no segment, and the whole route is never drawn as the lap.
 */
class LapWithoutGpsMapTest {
    private val fit: ActivityRuns = javaClass.classLoader!!
        .getResource("fixtures/fit_walk_indoor_synthetic.zip")!!
        .readBytes()
        .let { FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(it.inputStream()))) }
    private val laps = buildLapsUi(
        requireNotNull(buildLapsModel("walking", fit)),
        ScopeSeriesSource(null, fit),
        water = false,
        withSpeed = false,
        utcOffsetSeconds = 0L,
    )!!
    private val geometry = TrackGeometry.of(ActivityRuns.trackOf(null, fit))
    private val whole = lapMapLook(geometry, laps.mapRuns, selected = null)

    @Test
    fun eachLapHasThePointsOfItsOwnTimeWindow() {
        assertEquals(listOf(1, 2, 3, 4), laps.scopes.map { it.number })
        assertEquals(listOf(600, 0, 3, 600), laps.mapRuns.map { it.points.size })
        assertEquals(listOf(true, false, true, true), laps.scopes.map { it.hasGps })
    }

    @Test
    fun aLapWithoutGpsDrawsNoSegmentAndDimsTheWholeRoute() {
        val look = lapMapLook(geometry, laps.mapRuns, selected = 2)
        assertNull(look.lap)
        assertTrue("the whole route is dimmed as context", look.trackDimmed)
        assertNull("no start dot or end flag for a lap without a route", look.ends)
        assertNotEquals(whole, look)
        // Framed as for the whole walk.
        assertEquals(geometry.bounds, cameraBounds(geometry, laps.mapRuns, selected = 2))
    }

    @Test
    fun aLapWithAFewDriftingFixesShowsAndFramesOnlyThem() {
        val drift = laps.mapRuns[2]
        val look = lapMapLook(geometry, laps.mapRuns, selected = 3)
        assertEquals(drift.points, look.lap?.points)
        assertTrue(look.trackDimmed)
        assertEquals(drift.points.first() to drift.points.last(), look.ends)
        assertEquals(drift.bounds, cameraBounds(geometry, laps.mapRuns, selected = 3))
        assertNotEquals(geometry.bounds, drift.bounds)
    }

    @Test
    fun aLapWithASingleFixShowsAndFramesThatFix() {
        val fix = -31.4951 to 62.5031
        val runs = laps.mapRuns + TrackRun(number = 5, points = listOf(fix))
        val look = lapMapLook(geometry, runs, selected = 5)
        assertEquals(listOf(fix), look.lap?.points)
        assertTrue(look.trackDimmed)
        assertEquals(fix to fix, look.ends)
        assertEquals(
            TrackGeometry.boundsOf(listOf(fix)),
            cameraBounds(geometry, runs, selected = 5),
        )
    }

    @Test
    fun theMapLabelSaysWhenNoRouteIsShownForTheLap() {
        assertEquals(R.string.act_map_of_whole_walk, WholeNoun.of("walking").mapOf)
        assertEquals(R.string.act_map_of_lap, ScopeNoun.Lap.mapLabel(laps.scopes[0]))
        assertEquals(R.string.act_map_no_route_lap, ScopeNoun.Lap.mapLabel(laps.scopes[1]))
        assertEquals(R.string.act_map_of_lap, ScopeNoun.Lap.mapLabel(laps.scopes[2]))
        assertEquals(R.string.act_map_no_route_split, ScopeNoun.Split.mapLabel(laps.scopes[1]))
    }

    @Test
    fun theWholeRouteIsNeverShownAsTheSelectedLap() {
        assertFalse(whole.trackDimmed)
        assertEquals(geometry.start!! to geometry.end!!, whole.ends)
        for (lap in laps.scopes.map { it.number }) {
            val look = lapMapLook(geometry, laps.mapRuns, lap)
            assertNotEquals("lap $lap", whole, look)
            assertTrue("lap $lap", look.trackDimmed)
            assertNotEquals("lap $lap", geometry.points, look.lap?.points)
        }
    }
}
