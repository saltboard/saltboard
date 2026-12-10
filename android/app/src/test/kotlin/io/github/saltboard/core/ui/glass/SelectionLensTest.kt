// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.glass

import org.junit.Assert.assertEquals
import org.junit.Test

/** Geometry of the tab bar's sliding selection lens (docs/floating-bar.md 2). */
class SelectionLensTest {
    private val item = 100f
    private val bar = 500f

    @Test
    fun restsOnItsTab() {
        assertEquals(LensSpan(0f, 100f), SelectionLens.resting(0, item))
        assertEquals(LensSpan(300f, 400f), SelectionLens.resting(3, item))
    }

    @Test
    fun nearestTabFollowsTheFingerAndClampsAtTheEnds() {
        assertEquals(0, SelectionLens.nearestTab(10f, item, 5))
        assertEquals(1, SelectionLens.nearestTab(150f, item, 5))
        assertEquals(2, SelectionLens.nearestTab(200f, item, 5))
        assertEquals(4, SelectionLens.nearestTab(499f, item, 5))
        assertEquals(0, SelectionLens.nearestTab(-40f, item, 5))
        assertEquals(4, SelectionLens.nearestTab(900f, item, 5))
        assertEquals(0, SelectionLens.nearestTab(50f, 0f, 5))
        assertEquals(0, SelectionLens.nearestTab(50f, item, 0))
    }

    @Test
    fun exactlyOneTabIsHighlightedAndItSwitchesHalfway() {
        // Sliding from tab 0 to tab 3: tab 0 until the lens is half over tab 1, and so on.
        assertEquals(0, SelectionLens.highlightedTab(0f, item, 5))
        assertEquals(0, SelectionLens.highlightedTab(49f, item, 5))
        assertEquals(1, SelectionLens.highlightedTab(50f, item, 5))
        assertEquals(1, SelectionLens.highlightedTab(149f, item, 5))
        assertEquals(3, SelectionLens.highlightedTab(300f, item, 5))
        // Resting on every tab highlights that tab.
        for (tab in 0 until 5) {
            val start = SelectionLens.resting(tab, item).start
            assertEquals(tab, SelectionLens.highlightedTab(start, item, 5))
        }
    }

    @Test
    fun draggedLensKeepsItsWidthUnderTheFingerAndStaysInside() {
        val mid = SelectionLens.dragging(250f, item, 5)
        assertEquals(250f, mid.center, 0.001f)
        assertEquals(item, mid.width, 0.001f)
        val left = SelectionLens.dragging(-50f, item, 5)
        assertEquals(LensSpan(0f, item), left)
        val right = SelectionLens.dragging(700f, item, 5)
        assertEquals(LensSpan(bar - item, bar), right)
    }

    @Test
    fun theSlideIsCalm() {
        // No overshoot, and quick enough to settle in about 250-350 ms.
        assertEquals(1f, SelectionLens.DAMPING_RATIO, 0f)
        // Critically damped spring: within 1 % after t = 6.64 / sqrt(stiffness).
        val settleMs = 6.64 / Math.sqrt(SelectionLens.STIFFNESS.toDouble()) * 1000
        assertEquals(300.0, settleMs, 50.0)
    }
}
