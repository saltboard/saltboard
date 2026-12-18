// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.model.ActivityLap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A lap's speed: the recorded average, else distance over moving (timer, else elapsed) time. */
class ActivityLapSpeedTest {
    @Test
    fun recordedSpeedWins() {
        assertEquals(
            3.2,
            ActivityLap(1, avgSpeed = 3.2, distanceMeters = 1000.0, timerSeconds = 100.0).speed!!,
            0.0,
        )
    }

    @Test
    fun otherwiseDistanceOverTime() {
        assertEquals(
            2.5,
            ActivityLap(1, avgSpeed = 0.0, distanceMeters = 1000.0, timerSeconds = 400.0).speed!!,
            1e-9,
        )
        assertEquals(
            2.0,
            ActivityLap(1, distanceMeters = 1000.0, elapsedSeconds = 500.0).speed!!,
            1e-9,
        )
        assertEquals(
            500.0,
            ActivityLap(1, timerSeconds = 500.0, elapsedSeconds = 600.0).durationSeconds!!,
            0.0,
        )
    }

    @Test
    fun missingOrZeroValuesGiveNoSpeed() {
        assertNull(ActivityLap(1, timerSeconds = 100.0).speed)
        assertNull(ActivityLap(1, distanceMeters = 100.0).speed)
        assertNull(ActivityLap(1, distanceMeters = 0.0, timerSeconds = 100.0).speed)
        assertNull(ActivityLap(1, distanceMeters = 100.0, timerSeconds = 0.0).speed)
    }
}
