// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Rule R4: several short nights within the last seven (docs/health.md section 4). */
class ShortNightsTest {
    private fun hours(vararg hours: Double) = hours.map { (it * 3_600).toInt() }

    @Test
    fun threeOfTheLastSevenNightsAreNamed() {
        assertEquals(3, ShortNights.ofLastNights(hours(6.0, 8.0, 6.9, 8.0, 8.0, 8.0, 5.0)))
        assertNull(ShortNights.ofLastNights(hours(6.0, 8.0, 7.0, 8.0, 8.0, 8.0, 5.0)))
    }

    /** 6:59:40 is shown as "7h 00m", 6:59:20 as "6h 59m". */
    @Test
    fun aNightCountsInTheMinutesItIsShownIn() {
        val (sevenHours, less) = 25_180 to 25_160
        assertNull(ShortNights.ofLastNights(listOf(less, less, sevenHours)))
        assertEquals(3, ShortNights.ofLastNights(listOf(less, less, less)))
    }

    @Test
    fun olderNightsAndNightsWithoutDataDoNotCount() {
        assertNull(ShortNights.ofLastNights(hours(6.0, 6.0, 8.0, 8.0, 8.0, 8.0, 8.0, 8.0, 6.0)))
        assertNull(ShortNights.ofLastNights(hours(0.0, 0.0, 0.0, 6.0, 6.0)))
    }
}
