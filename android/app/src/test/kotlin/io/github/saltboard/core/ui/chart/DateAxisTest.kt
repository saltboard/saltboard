// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The X axis over days: months and years at their places, the typical values over their years. */
class DateAxisTest {
    private fun range(start: String, end: String) =
        DateRange(LocalDate.parse(start), LocalDate.parse(end))

    @Test
    fun aMonthIsNamedAtItsFirstDay() {
        val window = range("2026-09-15", "2026-12-21")
        val labels = monthStartLabels(window, Locale.US)
        assertEquals(listOf("Oct", "Nov", "Dec"), labels.map { it.text })
        assertEquals(listOf(16.0, 47.0, 77.0), labels.map { it.x })
    }

    @Test
    fun aYearIsNamedInTheMiddleOfItsDays() {
        val window = range("2024-12-01", "2026-12-21")
        val labels = yearLabels(window)
        assertEquals(3, labels.size)
        assertEquals(15.0, labels[0].x, 0.5)
        // One month of 2024: only where the text fits it.
        assertNotNull(labels[0].room)
        assertNull(labels[1].room)
        assertEquals(31 + 182.0, labels[1].x, 0.5)
    }

    @Test
    fun aTypicalValueRunsFromTheFirstToTheLastEstimateOfItsYear() {
        val window = range("2025-01-01", "2026-12-21")
        fun day(text: String) = LocalDate.parse(text)
        val years = listOf(
            Vo2Year(45.9, day("2025-11-02"), day("2025-11-20"), months = 1),
            Vo2Year(47.6, day("2026-01-03"), day("2026-12-19"), months = 12),
        )
        val levels = yearLevels(years, window)
        assertEquals(listOf(45.9, 47.6), levels.map { it.value })
        assertEquals(305.0..323.0, levels[0].xRange)
        assertEquals(367.0..717.0, levels[1].xRange)
    }
}
