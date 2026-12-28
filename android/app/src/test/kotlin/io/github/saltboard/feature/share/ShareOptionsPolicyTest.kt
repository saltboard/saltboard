// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Hide start and end" per sport (docs/ux-activity-extras.md 3.1). */
class ShareOptionsPolicyTest {
    @Test
    fun towedWaterSportsStartWithTheTrimOff() {
        listOf(
            "wakesurfing",
            "wakeboarding",
            "waterskiing",
            "water_tubing",
            "towed_sports",
        ).forEach {
            assertFalse(it, ShareOptionsPolicy.defaultHideEnds(it))
        }
        listOf(
            "kiteboarding",
            "windsurfing",
            "wing_foiling",
            "stand_up_paddleboarding",
            "surfing",
            "open_water_swimming",
            "rowing",
            "kayaking",
            "sailing",
            "running",
            "road_biking",
            null,
        ).forEach { assertTrue("$it", ShareOptionsPolicy.defaultHideEnds(it)) }
    }

    @Test
    fun theSavedChoiceAlwaysWins() {
        val savedOn = ShareOptions(hideEnds = true).encode()
        assertTrue(ShareOptionsPolicy.initial("wakesurfing", savedOn).hideEnds)
        val savedOff = ShareOptions(hideEnds = false).encode()
        assertFalse(ShareOptionsPolicy.initial("running", savedOff).hideEnds)
    }

    @Test
    fun aSavedStyleStaysAndTimeOfDayIsTheStyleWithoutOne() {
        // As saved before the style "Time of day" existed.
        val saved = ShareOptionsPolicy.initial("running", "Post|Sunset|Map|1|0|0")
        assertEquals(ShareStyle.Sunset, saved.style)
        assertEquals(ShareStyle.TimeOfDay, ShareOptionsPolicy.initial("running", null).style)
        assertEquals(ShareStyle.TimeOfDay, ShareStyle.entries.first())
    }

    @Test
    fun withoutASavedChoiceTheDefaultsUseTheSportsTrim() {
        val options = ShareOptionsPolicy.initial("wakeboarding", null)
        assertEquals(ShareOptions().format, options.format)
        assertFalse(options.hideEnds)
        assertTrue(ShareOptionsPolicy.initial("kiteboarding", null).hideEnds)
    }

    @Test
    fun choicesAreKeyedByTheShareArtMotif() {
        assertEquals("Wakesurf", ShareOptionsPolicy.storeKey("wakesurfing"))
        assertEquals(
            ShareOptionsPolicy.storeKey("kiteboarding"),
            ShareOptionsPolicy.storeKey("kitesurfing"),
        )
        assertEquals("other", ShareOptionsPolicy.storeKey(""))
    }
}
