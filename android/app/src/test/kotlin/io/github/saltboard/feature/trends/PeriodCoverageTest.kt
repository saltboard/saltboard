// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** "3 of 7 days" on averages and charts of a partly empty period (ux-empty-states.md 5, 7). */
class PeriodCoverageTest {
    private val monday = LocalDate.parse("2026-11-30")
    private val week = (0L..6L).map { monday.plusDays(it) }

    @Test
    fun aPastWeekCountsAllSevenDays() {
        val values = listOf(1.0, null, 2.0, null, null, 3.0, null)
        val coverage = PeriodCoverage.of(values, week, LocalDate.parse("2026-12-10"))
        assertEquals(PeriodCoverage(3, 7), coverage)
        assertTrue(coverage.isPartial)
        assertFalse(coverage.isEmpty)
    }

    @Test
    fun futureDaysAreNotMissing() {
        // Wednesday: Monday to Wednesday have happened, all with data.
        val values = listOf(1.0, 2.0, 3.0, null, null, null, null)
        val coverage = PeriodCoverage.of(values, week, monday.plusDays(2))
        assertEquals(PeriodCoverage(3, 3), coverage)
        assertFalse(coverage.isPartial)
    }

    @Test
    fun aValueAfterTodayIsIgnored() {
        val values = listOf(null, 5.0, null, null, null, null, 9.0)
        assertEquals(PeriodCoverage(1, 2), PeriodCoverage.of(values, week, monday.plusDays(1)))
    }

    @Test
    fun anEmptyPeriodIsEmptyNotPartial() {
        val coverage = PeriodCoverage.of(List(7) { null }, week, LocalDate.parse("2026-12-10"))
        assertTrue(coverage.isEmpty)
        assertFalse(coverage.isPartial)
    }

    @Test
    fun aShortValueListCountsTheMissingTailAsNoData() {
        assertEquals(
            PeriodCoverage(1, 7),
            PeriodCoverage.of(listOf(4.0), week, LocalDate.parse("2026-12-10")),
        )
    }
}
