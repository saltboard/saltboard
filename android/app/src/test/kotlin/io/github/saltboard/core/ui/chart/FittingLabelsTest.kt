// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import org.junit.Assert.assertEquals
import org.junit.Test

/** Axis labels are thinned out evenly by their measured width, the newest one always stays. */
class FittingLabelsTest {
    /** Labels [width] px wide, centred [distance] px apart. */
    private fun boxes(count: Int, distance: Float, width: Float) =
        (0 until count).map { it * distance - width / 2..it * distance + width / 2 }

    @Test
    fun labelsWithRoomAllStay() {
        assertEquals(listOf(0, 1, 2, 3), fittingLabels(boxes(4, 50f, 40f), gap = 4f))
        assertEquals(emptyList<Int>(), fittingLabels(emptyList(), gap = 4f))
    }

    @Test
    fun wideLabelsLeaveOutEverySecondOrMore() {
        assertEquals(listOf(1, 3, 5), fittingLabels(boxes(6, 45f, 60f), gap = 4f))
        assertEquals(listOf(0, 3, 6), fittingLabels(boxes(7, 45f, 100f), gap = 4f))
        assertEquals(listOf(1), fittingLabels(boxes(2, 10f, 100f), gap = 4f))
    }

    @Test
    fun rightToLeftWorksTheSame() {
        assertEquals(listOf(1, 3, 5), fittingLabels(boxes(6, -45f, 60f), gap = 4f))
    }
}
