// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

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
    fun weekHeaderShortensTheStartDate() {
        val sameMonth = periodLabel(
            TrendsPeriod.Week,
            LocalDate.of(2026, 12, 7),
            LocalDate.of(2026, 12, 13),
        )
        assertEquals("7 – 13 Dec 2026", sameMonth)
        val twoMonths = periodLabel(
            TrendsPeriod.Week,
            LocalDate.of(2026, 11, 30),
            LocalDate.of(2026, 12, 6),
        )
        assertEquals("30 Nov – 6 Dec 2026", twoMonths)
        val twoYears = periodLabel(
            TrendsPeriod.Week,
            LocalDate.of(2026, 12, 28),
            LocalDate.of(2027, 1, 3),
        )
        assertEquals("28 Dec 2026 – 3 Jan 2027", twoYears)
        val month = periodLabel(
            TrendsPeriod.Month,
            LocalDate.of(2026, 12, 1),
            LocalDate.of(2026, 12, 31),
        )
        assertEquals("December 2026", month)
    }

    @Test
    fun dayLabels() {
        val day = LocalDate.of(2026, 12, 3)
        assertEquals("Thu 3", dayLabel(day))
        assertEquals("Thursday 3 December", dayLabelLong(day))
    }

    @Test
    fun weekAxisShowsInitialsAndMonthAxisEveryWeek() {
        val week = (0L..6L).map { LocalDate.of(2026, 11, 30).plusDays(it) }
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), xLabels(TrendsPeriod.Week, week))
        val month = (0L..30L).map { LocalDate.of(2026, 12, 1).plusDays(it) }
        val labels = xLabels(TrendsPeriod.Month, month)
        assertEquals(listOf("1", "8", "15", "22", "29"), labels.filterNotNull())
        assertNull(labels[1])
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), weekdayInitials())
    }

    @Test
    fun ticksAreCompactFromAThousand() {
        assertEquals("12k", compactTick(12000.0))
        assertEquals("1.5k", compactTick(1500.0))
        assertEquals("999", compactTick(999.0))
        assertEquals("−2k", compactTick(-2000.0).replace("-", "−"))
    }
}
