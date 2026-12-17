// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** How far a pull past an end stretches a pager or row (android/docs/design.md §2.4). */
class EdgeStretchTest {
    private val width = 400f

    @Test
    fun aSmallPullStretchesAboutAFifthOfIt() {
        assertEquals(2f, EdgeStretch.stretchFor(10f, width), 0.01f)
        assertEquals(-2f, EdgeStretch.stretchFor(-10f, width), 0.01f)
        assertEquals(0f, EdgeStretch.stretchFor(0f, width), 0f)
    }

    @Test
    fun theStretchNeverPassesSixPercentOfTheWidth() {
        val limit = width * 0.06f
        for (pull in listOf(50f, 200f, 1_000f, 100_000f)) {
            val stretch = EdgeStretch.stretchFor(pull, width)
            assertTrue("$pull px: $stretch", stretch > 0f && stretch <= limit)
            assertEquals(-stretch, EdgeStretch.stretchFor(-pull, width), 0f)
        }
        // It keeps growing with the pull, ever slower.
        assertTrue(EdgeStretch.stretchFor(200f, width) > EdgeStretch.stretchFor(100f, width))
        assertTrue(EdgeStretch.stretchFor(100f, width) < 2 * EdgeStretch.stretchFor(50f, width))
    }

    @Test
    fun aNewDragContinuesFromTheStretchItFinds() {
        for (pull in listOf(-300f, -40f, 3f, 80f, 250f)) {
            val stretch = EdgeStretch.stretchFor(pull, width)
            assertEquals(pull, EdgeStretch.pullFor(stretch, width), 0.05f)
        }
        // At the limit the inverse stays finite.
        assertTrue(EdgeStretch.pullFor(width * 0.06f, width).isFinite())
        assertEquals(0f, EdgeStretch.pullFor(0f, width), 0f)
    }

    @Test
    fun anUnknownWidthNeverStretches() {
        assertEquals(0f, EdgeStretch.stretchFor(100f, 0f), 0f)
        assertEquals(0f, EdgeStretch.pullFor(5f, 0f), 0f)
        assertEquals(1f, EdgeStretch.scaleFor(5f, 0f), 0f)
    }

    @Test
    fun theStretchGrowsFromTheEndTheContentRanOutAt() {
        // Pulled to the right (past the left end): grows from the left, the content follows.
        assertEquals(0f, EdgeStretch.pivotFor(12f), 0f)
        assertEquals(1f, EdgeStretch.pivotFor(-12f), 0f)
        assertEquals(1.03f, EdgeStretch.scaleFor(12f, width), 0.0001f)
        assertEquals(1.03f, EdgeStretch.scaleFor(-12f, width), 0.0001f)
        assertEquals(1f, EdgeStretch.scaleFor(0f, width), 0f)
    }
}
