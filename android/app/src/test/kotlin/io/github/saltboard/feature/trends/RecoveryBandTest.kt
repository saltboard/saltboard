// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecoveryBandTest {
    @Test
    fun latestBandIsTheLastDayWithBothBounds() {
        val low = listOf(40.0, 41.0, 42.0, null)
        val high = listOf(60.0, 61.0, null, 63.0)
        assertEquals(41.0..61.0, latestBand(low, high))
    }

    @Test
    fun noLatestBandWithoutAValidDay() {
        assertNull(latestBand(listOf(null, 50.0), listOf(60.0, 50.0)))
    }
}
