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
    fun aTypicalValueRunsOverItsYearInTheWindow() {
        val window = range("2025-03-01", "2026-12-21")
        val years = listOf(Vo2Year(2025, 45.9), Vo2Year(2026, 47.6))
        val levels = yearLevels(years, window)
        assertEquals(0.0, levels[0].xRange.start, 0.0)
        assertEquals(levels[0].xRange.endInclusive, levels[1].xRange.start, 0.0)
        assertEquals(dayX(window, window.endInclusive), levels[1].xRange.endInclusive, 0.0)
        assertEquals(listOf(null, null), levels.map { it.label })
        assertEquals(2, yearLevels(years, window, labelled = true).mapNotNull { it.label }.size)
    }
}
