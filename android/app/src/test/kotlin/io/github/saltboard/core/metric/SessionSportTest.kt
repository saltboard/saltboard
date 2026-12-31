// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Which numbers a sport leads with, on its detail and on the shared image
 * (docs/ux-activity-extras.md 3.2).
 */
class SessionSportTest {
    private fun assertSport(expected: SessionSport, vararg types: String) =
        types.forEach { assertEquals(it, expected, SessionSport.of(it)) }

    @Test
    fun everySportOnTheWaterLeadsWithItsWavesOrItsDistance() = assertSport(
        SessionSport.WaterSport,
        "wakesurfing",
        "kitesurfing",
        "windsurfing",
        "stand_up_paddleboarding_v2",
        "kayaking_v2",
    )

    @Test
    fun aRacketIsNoPaddleOnTheWater() =
        assertSport(SessionSport.Other, "paddle_tennis", "paddelball", "padel", "strength_training")

    @Test
    fun rowersReadDistanceTimeAndSplit() =
        assertSport(SessionSport.Other, "rowing_v2", "indoor_rowing")

    @Test
    fun theRest() {
        assertSport(SessionSport.OpenWater, "open_water_swimming")
        assertSport(SessionSport.PoolSwim, "lap_swimming")
        assertSport(SessionSport.Run, "running", "trail_running", "treadmill_running")
        assertSport(SessionSport.Hike, "hiking")
        assertSport(SessionSport.Walk, "walking")
        assertSport(SessionSport.Ride, "road_biking", "indoor_cycling")
        assertSport(SessionSport.Other, "", "chess")
    }
}
