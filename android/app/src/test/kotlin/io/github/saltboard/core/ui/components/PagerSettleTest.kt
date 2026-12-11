// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** Where a Saltboard pager settles and how far it may overshoot (android/docs/design.md §2.4). */
class PagerSettleTest {
    private val threshold = 400f

    @Test
    fun aSlowReleaseSettlesOnTheNearestPage() {
        assertEquals(2, PagerSettle.targetPage(2.3f, 100f, threshold, 10))
        assertEquals(3, PagerSettle.targetPage(2.6f, -100f, threshold, 10))
        assertEquals(2, PagerSettle.targetPage(2f, 0f, threshold, 10))
    }

    @Test
    fun aFlingMovesOnePageInItsDirection() {
        assertEquals(3, PagerSettle.targetPage(2.1f, 2000f, threshold, 10))
        assertEquals(3, PagerSettle.targetPage(2f, 400f, threshold, 10))
        assertEquals(1, PagerSettle.targetPage(2f, -2000f, threshold, 10))
        assertEquals(2, PagerSettle.targetPage(2.9f, -2000f, threshold, 10))
        // Dragged back, then flung forward: back to the page it started on, never two pages.
        assertEquals(2, PagerSettle.targetPage(1.7f, 2000f, threshold, 10))
        // On page 3 but for float rounding: the fling goes on to page 4.
        assertEquals(4, PagerSettle.targetPage(2.9996f, 2000f, threshold, 10))
    }

    @Test
    fun theTargetStaysWithinThePages() {
        assertEquals(0, PagerSettle.targetPage(0.1f, -3000f, threshold, 10))
        assertEquals(9, PagerSettle.targetPage(9f, 3000f, threshold, 10))
        assertEquals(0, PagerSettle.targetPage(4f, 3000f, threshold, 0))
    }

    @Test
    fun overshootIsThreePercentOfThePageCappedAtTheDpLimit() {
        // A 300 px page: 3 % = 9 px, below a 12 px cap.
        assertEquals(9f, PagerSettle.overshootLimit(300f, 12f), 0.001f)
        // A 1080 px page (412 dp at 2.625x): 3 % = 32.4 px, capped at 12 dp = 31.5 px.
        assertEquals(31.5f, PagerSettle.overshootLimit(1080f, 31.5f), 0.001f)
    }
}
