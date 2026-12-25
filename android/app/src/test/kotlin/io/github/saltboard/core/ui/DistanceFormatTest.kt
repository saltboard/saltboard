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

/** [Format.distance] and its parts for screen readers, and the two rules for hours and minutes. */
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

    /** A night, a stage or an average goes to the nearest minute, also when it came in hours. */
    @Test
    fun aDurationIsRoundedToTheNearestMinute() {
        assertEquals("6h 47m", Format.duration(24_400))
        assertEquals(6L to 47L, Format.hoursMinutes(24_400.0))
        assertEquals("6h 46m", Format.duration(24_389))
        assertEquals("7h 00m", Format.duration(25_199))
        assertEquals("1m", Format.duration(30))
        assertEquals("0m", Format.duration(29))
        // Half a minute that does not come back whole from hours.
        (0 until 24 * 60).forEach { minute ->
            val seconds = minute * 60 + 30
            assertEquals(Format.duration(seconds), Format.duration(seconds / 3_600.0 * 3_600))
        }
        assertEquals("–", Format.duration(null))
    }

    /** The time of an activity drops its seconds, as its clock reads. */
    @Test
    fun theTimeOfAnActivityKeepsItsFullMinutes() {
        assertEquals("1:19:48", Format.clock(4_788.0))
        assertEquals("1h 19m", Format.activityDuration(4_788.0))
        assertEquals(1L to 19L, Format.activityHoursMinutes(4_788.0))
        assertEquals("0m", Format.activityDuration(59))
        assertEquals("–", Format.activityDuration(null))
    }
}
