// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which number is the average speed of an activity (docs/health.md 5). Made-up numbers. */
class AverageSpeedTest {
    /** 5 km in 25 min of motion and 5 min of stops. */
    private val item = ActivityListItem(
        distance = 5_000.0,
        duration = 1_800.0,
        movingDuration = 1_500.0,
        averageSpeed = 2.778,
    )
    private val summary = ActivitySummary(
        distance = 5_000.0,
        duration = 1_800.0,
        movingDuration = 1_500.0,
        averageSpeed = 2.778,
        averageMovingSpeed = 3.333,
    )

    @Test
    fun theListAndTheDetailsComeToTheSameNumber() {
        assertEquals(5_000.0 / 1_500, item.averageSpeedMps!!, 0.0)
        assertEquals(item.averageSpeedMps, summary.averageSpeedMps)
    }

    @Test
    fun withoutAMovingTimeTheGivenSpeedStands() {
        listOf(null, 0.0).forEach { none ->
            assertEquals(2.778, item.copy(movingDuration = none).averageSpeedMps!!, 0.0)
            val details = summary.copy(movingDuration = none)
            assertEquals(3.333, details.averageSpeedMps!!, 0.0)
            assertEquals(2.778, details.copy(averageMovingSpeed = none).averageSpeedMps!!, 0.0)
        }
    }

    @Test
    fun withoutADistanceTheGivenSpeedStands() {
        listOf(null, 0.0).forEach { none ->
            assertEquals(2.778, item.copy(distance = none).averageSpeedMps!!, 0.0)
            assertEquals(3.333, summary.copy(distance = none).averageSpeedMps!!, 0.0)
        }
    }

    /** An activity without movement: every value is there, and zero. */
    @Test
    fun aSpeedOfZeroIsNone() {
        val still = ActivityListItem(distance = 0.0, movingDuration = 0.0, averageSpeed = 0.0)
        assertNull(still.averageSpeedMps)
        assertNull(ActivityListItem().averageSpeedMps)
        assertNull(ActivitySummary(averageMovingSpeed = 0.0, averageSpeed = 0.0).averageSpeedMps)
    }
}
