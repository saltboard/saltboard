// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.vibe.SceneSetting
import io.github.saltboard.core.ui.vibe.SportMotif
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The local scene of the share image and its Surf mode switch (docs/ux-art.md §7, §4). */
class ShareLocalSceneTest {
    private fun walk(summary: ActivitySummary) = Activity(
        activityTypeDTO = ActivityType(typeKey = "walking"),
        summaryDTO = summary,
    )

    @Test
    fun aWinterWalkInOsloGetsTheSnowScene() {
        // Synthetic values near Oslo.
        val c = buildShareContent(
            walk(
                ActivitySummary(
                    startTimeLocal = "2027-01-15 10:00:00",
                    startLatitude = 59.9,
                    startLongitude = 10.7,
                    minElevation = 15.0,
                ),
            ),
            null,
            null,
        )
        assertEquals(SceneSetting.Winter, c.sceneSetting)
    }

    @Test
    fun unreliableElevationIsIgnored() {
        // -500 m is the watch's "no altitude"; it must not count as sea level evidence or mountains.
        val c = buildShareContent(
            walk(
                ActivitySummary(
                    startTimeLocal = "2026-08-01 10:00:00",
                    startLatitude = 45.9,
                    startLongitude = 6.9,
                    minElevation = -500.0,
                ),
            ),
            null,
            null,
        )
        assertEquals(SceneSetting.Countryside, c.sceneSetting)
    }

    @Test
    fun withoutGpsTheSceneStaysTropical() {
        val c = buildShareContent(
            walk(ActivitySummary(startTimeLocal = "2027-01-15 10:00:00")),
            null,
            null,
        )
        assertEquals(SceneSetting.Tropical, c.sceneSetting)
    }

    @Test
    fun surfModeSwitchOnlyWhenTheSceneWouldChange() {
        assertTrue(showSurfModeSwitch(SportMotif.Walk, SceneSetting.Winter))
        assertFalse(showSurfModeSwitch(SportMotif.Walk, SceneSetting.Tropical))
        assertFalse(showSurfModeSwitch(null, SceneSetting.Winter))
        assertFalse(showSurfModeSwitch(SportMotif.PoolSwim, SceneSetting.Winter))
        assertFalse(showSurfModeSwitch(SportMotif.Kitesurf, SceneSetting.Desert))
        assertTrue(showSurfModeSwitch(SportMotif.Kitesurf, SceneSetting.Coast))
    }
}
