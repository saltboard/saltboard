// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.concentricRadius
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TranslucentPolicyTest {
    @Test
    fun blurOnlyWhenNothingAsksForLessTransparency() {
        assertEquals(
            TranslucentQuality.Blur,
            translucentQuality(
                powerSave = false,
                reduceTransparency = false,
                highContrastText = false,
            ),
        )
        assertEquals(
            TranslucentQuality.Frosted,
            translucentQuality(
                powerSave = true,
                reduceTransparency = false,
                highContrastText = false,
            ),
        )
        assertEquals(
            TranslucentQuality.Frosted,
            translucentQuality(
                powerSave = false,
                reduceTransparency = true,
                highContrastText = false,
            ),
        )
        assertEquals(
            TranslucentQuality.Frosted,
            translucentQuality(
                powerSave = false,
                reduceTransparency = false,
                highContrastText = true,
            ),
        )
    }

    @Test
    fun readingOnMinimisesAfterThreshold() {
        val minimizer = TabBarMinimizer(thresholdPx = 30f)
        assertNull(minimizer.onScroll(-10f))
        assertNull(minimizer.onScroll(-10f))
        assertEquals(true, minimizer.onScroll(-15f))
    }

    @Test
    fun scrollingBackExpands() {
        val minimizer = TabBarMinimizer(thresholdPx = 30f)
        assertEquals(true, minimizer.onScroll(-40f))
        assertNull(minimizer.onScroll(20f))
        assertEquals(false, minimizer.onScroll(20f))
    }

    @Test
    fun directionChangeRestartsTheCount() {
        val minimizer = TabBarMinimizer(thresholdPx = 30f)
        assertNull(minimizer.onScroll(-25f))
        assertNull(minimizer.onScroll(10f))
        // The 25 px read before the change no longer count.
        assertNull(minimizer.onScroll(-25f))
        assertEquals(true, minimizer.onScroll(-10f))
    }

    @Test
    fun noMovementChangesNothing() {
        assertNull(TabBarMinimizer(thresholdPx = 30f).onScroll(0f))
    }

    @Test
    fun concentricRadiusSubtractsInsetWithFallback() {
        assertEquals(24.dp, concentricRadius(outer = 40.dp, inset = 16.dp, min = 20.dp))
        assertEquals(20.dp, concentricRadius(outer = 30.dp, inset = 16.dp, min = 20.dp))
    }
}
