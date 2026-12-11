// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HrvStatusShareTest {
    private val start = LocalDate.parse("2026-11-01")
    private val days = (0L until 30L).map { start.plusDays(it) }

    @Test
    fun countsTheDaysWithTheStatus() {
        // Balanced on the first 24 days, unbalanced on 4, no reading on the last 2.
        val status = days.withIndex().associate { (i, d) ->
            d to when {
                i < 24 -> "BALANCED"
                i < 28 -> "UNBALANCED"
                else -> null
            }
        }
        val share = HrvStatusMath.share("BALANCED", days) { status[it] }
        assertEquals(HrvStatusShare("BALANCED", days = 24, of = 30), share)
    }

    @Test
    fun noShareWithoutAStatus() {
        assertNull(HrvStatusMath.share(null, days) { "BALANCED" })
        assertNull(HrvStatusMath.share("NONE", days) { "NONE" })
        assertNull(HrvStatusMath.share(" ", days) { " " })
    }

    @Test
    fun knownStatus() {
        assertEquals("LOW", HrvStatusMath.known("LOW"))
        assertNull(HrvStatusMath.known("NONE"))
        assertNull(HrvStatusMath.known(""))
        assertNull(HrvStatusMath.known(null))
    }
}
