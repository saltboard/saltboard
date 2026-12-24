// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.signedDecimal
import io.github.saltboard.core.ui.signedDuration
import io.github.saltboard.core.ui.signedInt
import io.github.saltboard.core.ui.signedPercent
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Trends labels: signed deltas, the period header, day labels and compact axis ticks. */
class TrendsLabelsTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.UK)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    @Test
    fun deltasUseARealMinusSign() {
        assertEquals("+3", signedInt(3.0))
        assertEquals("−3 bpm", signedInt(-3.2, " bpm"))
        assertEquals("0", signedInt(0.0))
        assertEquals("+1.5 kg", signedDecimal(1.46, " kg"))
        assertEquals("−12%", signedPercent(-12.0))
        assertEquals("+1h 05m", signedDuration(3900.0))
        assertEquals("−42m", signedDuration(-2520.0))
    }

    @Test
    fun dayLabels() {
        assertEquals("Thursday 3 December", dayLabelLong(LocalDate.of(2026, 12, 3)))
    }

    /** The days a comparison counts, held together on one line. */
    @Test
    fun comparedDaysAreNamedByWeekdayOrDate() {
        val monday = LocalDate.of(2026, 12, 21)
        assertEquals("Mon", daysText(DateRange.day(monday), TrendsPeriod.Week))
        assertEquals(
            "Mon\u00A0–\u00A0Tue",
            daysText(DateRange(monday, monday.plusDays(1)), TrendsPeriod.Week),
        )
        assertEquals(
            "1\u00A0–\u00A022\u00A0Dec",
            daysText(DateRange(LocalDate.of(2026, 12, 1), monday.plusDays(1)), TrendsPeriod.Month),
        )
    }

    @Test
    fun weekAxisShowsInitialsAndMonthAxisEveryWeek() {
        val week = (0L..6L).map { LocalDate.of(2026, 11, 30).plusDays(it) }
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), xLabels(TrendsPeriod.Week, week))
        val month = (0L..30L).map { LocalDate.of(2026, 12, 1).plusDays(it) }
        val labels = xLabels(TrendsPeriod.Month, month)
        assertEquals(listOf("1", "8", "15", "22", "29"), labels.filterNotNull())
        assertNull(labels[1])
    }
}
