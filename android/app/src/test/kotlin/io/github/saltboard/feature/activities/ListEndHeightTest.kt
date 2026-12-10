// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The end-of-list item fills a short list's viewport, so the beach never stops
 * mid-screen.
 */
class ListEndHeightTest {
    private fun height(
        total: Int,
        first: Int = 0,
        visible: List<Pair<Boolean, Int>>,
        viewport: Int = 2000,
    ) = listEndMinHeightPx(viewport, 0, 200, total, first, visible)

    @Test
    fun aShortListGivesTheEndItemTheRestOfTheViewport() {
        // source 60 + header 50 + one row 150 = 260; 2000 - 200 padding - 260 = 1540.
        val visible = listOf(false to 60, false to 50, false to 150, true to 300)
        assertEquals(1540, height(total = 4, visible = visible))
    }

    @Test
    fun theEndItemsOwnHeightIsIgnoredSoTheResultIsStable() {
        val small = listOf(false to 60, false to 50, false to 150, true to 300)
        val grown = listOf(false to 60, false to 50, false to 150, true to 1540)
        assertEquals(height(4, visible = small), height(4, visible = grown))
    }

    @Test
    fun aLongListKeepsTheNaturalHeight() {
        // Not every item is laid out, or the list is scrolled.
        assertEquals(0, height(total = 40, visible = List(12) { false to 150 }))
        val scrolled = listOf(false to 150, true to 300, false to 1)
        assertEquals(0, height(total = 4, first = 1, visible = scrolled))
    }

    @Test
    fun contentTallerThanTheViewportNeverGoesNegative() {
        val visible = listOf(false to 1500, false to 600, true to 300)
        assertEquals(0, height(total = 3, visible = visible))
    }

    @Test
    fun withoutTheEndItemOrAViewportThereIsNothingToFill() {
        assertEquals(0, height(total = 2, visible = listOf(false to 60, false to 50)))
        assertEquals(0, height(total = 2, visible = listOf(false to 60, true to 50), viewport = 0))
    }
}
