// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The numbers a period chart's TalkBack description reads (design.md 8). */
class SeriesSummaryTest {
    private val monday = LocalDate.parse("2026-11-30")
    private val week = (0L..6L).map { monday.plusDays(it) }

    @Test
    fun highestAndLowestSkipMissingDays() {
        val summary = SeriesSummary.of(
            week,
            listOf(8_000.0, null, 12_000.0, 4_000.0, null, null, null),
        )
        assertEquals(12_000.0 to monday.plusDays(2), summary!!.highest)
        assertEquals(4_000.0 to monday.plusDays(3), summary.lowest)
    }

    @Test
    fun aTieNamesTheFirstDay() {
        val summary = SeriesSummary.of(week, listOf(50.0, 50.0, null, null, null, null, null))
        assertEquals(monday, summary!!.highest.second)
        assertEquals(monday, summary.lowest.second)
    }

    @Test
    fun fewerThanTwoDaysGiveNoSummary() {
        assertNull(SeriesSummary.of(week, listOf(1.0) + List(6) { null }))
        assertNull(SeriesSummary.of(week, List(7) { null }))
        assertNull(SeriesSummary.of(emptyList(), listOf(1.0)))
    }
}
