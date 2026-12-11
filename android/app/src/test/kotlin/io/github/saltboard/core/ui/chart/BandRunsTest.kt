// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

/** The band runs of [TrendLineChart] and the line segments of [SaltboardLineChart]. */
class BandRunsTest {
    @Test
    fun runsSplitWhereABoundIsMissing() {
        val low = listOf(1.0, 1.0, null, 1.0, 1.0, 1.0, 1.0)
        val high = listOf(2.0, 2.0, 2.0, 2.0, null, 2.0, 2.0)
        assertEquals(listOf(listOf(0, 1), listOf(3), listOf(5, 6)), bandRuns(low, high, 7))
    }

    @Test
    fun aConstantBandIsOneRun() {
        val low = List(7) { 49.0 }
        val high = List(7) { 55.0 }
        assertEquals(listOf((0..6).toList()), bandRuns(low, high, 7))
    }

    @Test
    fun noBoundsNoRuns() {
        assertEquals(emptyList<List<Int>>(), bandRuns(listOf(null), listOf(null), 1))
    }

    @Test
    fun lineSegmentsBreakAtGapsAndHoldStepsUntilTheNextPoint() {
        val points = listOf(Offset(0f, 10f), Offset(1f, 20f), Offset(2f, 30f))
        assertEquals(
            listOf(listOf(points[0]), listOf(points[1], Offset(2f, 20f), points[2])),
            lineSegments(points, listOf(true, true, false), stepped = true),
        )
        assertEquals(
            listOf(points),
            lineSegments(points, listOf(true, false, false), stepped = false),
        )
    }
}
