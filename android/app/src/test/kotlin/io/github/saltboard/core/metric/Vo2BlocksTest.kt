// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The blocks of the VO2max history are the same whichever screen asks. */
class Vo2BlocksTest {
    private val today = LocalDate.parse("2026-12-21")

    @Test
    fun everyDayOfABlockHasTheSameStart() {
        val start = Vo2Blocks.startOf(today)
        assertEquals(setOf(start), (0L..27L).map { Vo2Blocks.startOf(start.plusDays(it)) }.toSet())
        assertEquals(start.minusDays(28), Vo2Blocks.startOf(start.minusDays(1)))
        assertEquals(0L, Math.floorMod(start.toEpochDay(), 28L))
    }

    @Test
    fun blocksGoBackWithoutAGap() {
        val start = Vo2Blocks.startOf(today)
        val blocks = Vo2Blocks.between(start.minusDays(56), start)
        assertEquals(
            listOf(
                DateRange(start.minusDays(28), start.minusDays(1)),
                DateRange(start.minusDays(56), start.minusDays(29)),
            ),
            blocks,
        )
        assertEquals(emptyList<DateRange>(), Vo2Blocks.between(start, start))
    }

    @Test
    fun theUsualHistoryIsThreeYears() {
        val days = today.toEpochDay() - Vo2Blocks.usualStart(today).toEpochDay()
        assertTrue("$days", days in 1_095L..1_160L)
    }
}
