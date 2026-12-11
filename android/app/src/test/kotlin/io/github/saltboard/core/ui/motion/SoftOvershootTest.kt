// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The soft overshoot limit shared by springy motion (android/docs/design.md §2.4). */
class SoftOvershootTest {
    private val cap = 12f

    @Test
    fun beforeTheTargetTheValueIsUnchanged() {
        assertEquals(90f, softOvershoot(90f, 100f, 1, cap), 0f)
        assertEquals(110f, softOvershoot(110f, 100f, -1, cap), 0f)
    }

    @Test
    fun pastTheTargetItFollowsTheSpringButNeverExceedsTheCap() {
        assertEquals(100.5f, softOvershoot(100.5f, 100f, 1, cap), 0.01f)
        for (excess in listOf(1f, 6f, 20f, 200f, 2000f)) {
            val ahead = softOvershoot(100f + excess, 100f, 1, cap) - 100f
            val back = 100f - softOvershoot(100f - excess, 100f, -1, cap)
            assertTrue("$excess -> $ahead", ahead > 0f && ahead <= cap && ahead <= excess)
            assertEquals(ahead, back, 0.0001f)
        }
        val drawn = (1..100).map { softOvershoot(100f + it, 100f, 1, cap) }
        assertEquals(drawn.sorted(), drawn)
    }

    @Test
    fun withoutADirectionBothSidesAreLimited() {
        assertEquals(112f, softOvershoot(900f, 100f, 0, cap), 0.01f)
        assertEquals(88f, softOvershoot(-900f, 100f, 0, cap), 0.01f)
    }

    @Test
    fun aZeroCapStopsAtTheTarget() {
        assertEquals(100f, softOvershoot(103f, 100f, 1, 0f), 0f)
        assertEquals(97f, softOvershoot(97f, 100f, 1, 0f), 0f)
    }
}
