// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import org.junit.Assert.assertEquals
import org.junit.Test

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
}
