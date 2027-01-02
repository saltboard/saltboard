// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The heights of the two parts of a bar: they always fill it, so its top stays at the value. */
class ColumnPartsTest {
    private fun heights(height: Float, share: Float) =
        partHeights(height, share, gap = 2f, least = 2f)

    @Test
    fun thePartsAndTheGapFillTheBar() {
        for (height in listOf(0.5f, 3f, 5.9f, 6f, 40f, 180f)) {
            for (share in listOf(0f, 0.001f, 0.3f, 0.5f, 0.999f, 1f)) {
                val parts = heights(height, share)
                val sum = parts.first + parts.gap + parts.second
                assertEquals("$height $share", height, sum, 1e-3f)
                assertTrue("$height $share", parts.first >= 0f && parts.second >= 0f)
            }
        }
    }

    @Test
    fun aTinyPartIsVisibleAndAZeroIsNotThere() {
        assertEquals(PartHeights(2f, 2f, 96f), heights(100f, 0.001f))
        assertEquals(PartHeights(96f, 2f, 2f), heights(100f, 0.999f))
        assertEquals(PartHeights(0f, 0f, 100f), heights(100f, 0f))
        assertEquals(PartHeights(100f, 0f, 0f), heights(100f, 1f))
    }

    @Test
    fun aLowBarHasNoGap() {
        assertEquals(PartHeights(2f, 0f, 3f), heights(5f, 0.1f))
        assertEquals(PartHeights(1.5f, 0f, 1.5f), heights(3f, 0.9f))
    }

    @Test
    fun theGapIsThinnerInThinBarsAndGoneInTheThinnest() {
        fun gap(width: Float) = partGap(width, full = 2f, thinnest = 0.75f)
        assertEquals(2f, gap(26f), 0f)
        assertEquals(1.5f, gap(6f), 0f)
        assertEquals(0f, gap(2f), 0f)
    }
}
