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
    )

    @Test
    fun theListAndTheDetailsComeToTheSameNumber() {
        assertEquals(5_000.0 / 1_500, item.averageSpeedMps!!, 0.0)
        assertEquals(item.averageSpeedMps, summary.averageSpeedMps)
    }

    /** Both fall back to the same field, so they agree there, too. */
    @Test
    fun withoutAUsableMovingTimeOrADistanceTheGivenSpeedStands() {
        listOf(null, 0.0, 1_801.5, 9_000.0).forEach { moving ->
            val listed = item.copy(movingDuration = moving)
            assertEquals("$moving", 2.778, listed.averageSpeedMps!!, 0.0)
            val details = summary.copy(movingDuration = moving)
            assertEquals("$moving", listed.averageSpeedMps, details.averageSpeedMps)
        }
        listOf(null, 0.0).forEach { none ->
            assertEquals(2.778, item.copy(distance = none).averageSpeedMps!!, 0.0)
            assertEquals(2.778, summary.copy(distance = none).averageSpeedMps!!, 0.0)
        }
    }

    @Test
    fun theMovingTimeIsNeverLongerThanTheDuration() {
        val expected = mapOf(
            null to null,
            0.0 to null,
            1_500.0 to 1_500.0,
            1_800.0 to 1_800.0,
            // Rounded to a whole second.
            1_801.0 to 1_800.0,
            1_801.5 to null,
        )
        expected.forEach { (given, moving) ->
            assertEquals("$given", moving, item.copy(movingDuration = given).movingSeconds)
            assertEquals("$given", moving, summary.copy(movingDuration = given).movingSeconds)
        }
        assertEquals(1_500.0, item.copy(duration = null).movingSeconds!!, 0.0)
        assertNull(item.copy(duration = 0.0, movingDuration = 0.5).movingSeconds)
    }

    /** An activity without movement: every value is there, and zero. */
    @Test
    fun aSpeedOfZeroIsNone() {
        val still = ActivityListItem(distance = 0.0, movingDuration = 0.0, averageSpeed = 0.0)
        assertNull(still.averageSpeedMps)
        assertNull(ActivityListItem().averageSpeedMps)
        assertNull(ActivitySummary(averageSpeed = 0.0).averageSpeedMps)
    }
}
