// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** [Format.distance] and its parts for screen readers, and [Format.hoursMinutes]. */
class DistanceFormatTest {
    private lateinit var saved: Locale

    @Before
    fun setUp() {
        saved = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(saved)
    }

    @Test
    fun distancePicksTheSameUnitForTextAndSpeech() {
        val metric = UnitSystem.Metric
        assertEquals(Measure("850", MeasureUnit.Meter), Format.distanceMeasure(849.6, metric))
        val km = MeasureUnit.Kilometer
        assertEquals(Measure("24.6", km), Format.distanceMeasure(24_612.0, metric))
        assertEquals(Measure("1,235", km), Format.distanceMeasure(1_234_600.0, metric))
        assertEquals("850 m", Format.distance(849.6, metric))
        assertEquals("24.6 km", Format.distance(24_612.0, metric))
        assertEquals("–", Format.distance(null, metric))
    }

    @Test
    fun hoursMinutesMatchesTheShownDuration() {
        assertEquals(6L to 40L, Format.hoursMinutes(24_000.0))
        assertEquals("6h 40m", Format.duration(24_000.0))
        assertEquals(0L to 42L, Format.hoursMinutes(2_545.0))
        assertEquals(2L to 0L, Format.hoursMinutes(7_229.0))
    }
}
