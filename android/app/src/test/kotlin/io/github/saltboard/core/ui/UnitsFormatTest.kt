// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Every measured value through [Format] in both unit systems (docs/ux-units.md 4). */
class UnitsFormatTest {
    private lateinit var saved: Locale
    private val metric = UnitSystem.Metric
    private val imperial = UnitSystem.Imperial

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
    fun distanceInMilesAndFeet() {
        // 10 km = 6.21 mi; a half marathon is 13.1 mi.
        assertEquals("6.2 mi", Format.distance(10_000.0, imperial))
        assertEquals("13.1 mi", Format.distance(21_097.5, imperial))
        // From 0.1 mi (161 m) up: miles; below: whole feet.
        assertEquals("0.5 mi", Format.distance(850.0, imperial))
        assertEquals(Measure("328", MeasureUnit.Foot), Format.distanceMeasure(100.0, imperial))
        assertEquals("161 km", Format.distance(160_934.4, metric))
        assertEquals("100 mi", Format.distance(160_934.4, imperial))
    }

    @Test
    fun longDistanceNeverSwitchesToShortUnits() {
        assertEquals(
            Measure("0.3", MeasureUnit.Kilometer),
            Format.longDistanceMeasure(300.0, metric),
        )
        assertEquals(Measure("0.2", MeasureUnit.Mile), Format.longDistanceMeasure(300.0, imperial))
    }

    @Test
    fun paceAndSpeed() {
        // 3 m/s: 5:33 per km, 8:56 per mile; 10.8 km/h = 6.7 mph.
        assertEquals("5:33 /km", Format.pace(3.0, metric))
        assertEquals("8:56 /mi", Format.pace(3.0, imperial))
        assertEquals("10.8 km/h", Format.speed(3.0, metric))
        assertEquals("6.7 mph", Format.speed(3.0, imperial))
        assertNull(Format.paceMeasure(0.0, imperial))
        assertEquals("–", Format.pace(null, imperial))
    }

    /** Swims and rowing: whole meters, or yards in a yard pool (1 yd = 0.9144 m). */
    @Test
    fun lengthInMetersOrYards() {
        assertEquals("1,500 m", Format.lengthMeasure(1_500.0).text)
        assertEquals("25 yd", Format.lengthMeasure(22.86, LengthUnit.Yards).text)
        assertEquals("1,500 yd", Format.lengthMeasure(1_371.6, LengthUnit.Yards).text)
    }

    @Test
    fun weightInPounds() {
        assertEquals("72.4 kg", Format.weight(72.4, metric))
        // 72.4 kg x 2.20462 = 159.6 lb
        assertEquals("159.6 lb", Format.weight(72.4, imperial))
        assertEquals("–", Format.weight(null, imperial))
    }

    @Test
    fun volumeInFluidOunces() {
        // One coconut: 330 ml = 11.2 US fl oz.
        assertEquals("330 ml", Format.volumeMeasure(330.0, metric).text)
        assertEquals("11.2 fl oz", Format.volumeMeasure(330.0, imperial).text)
        assertEquals("2,283 ml", Format.volumeMeasure(2_283.0, metric).text)
        assertEquals("77.2 fl oz", Format.volumeMeasure(2_283.0, imperial).text)
        // Whole ounces from 100 up.
        assertEquals("135 fl oz", Format.volumeMeasure(4_000.0, imperial).text)
    }

    @Test
    fun temperatureInFahrenheit() {
        assertEquals("28 °C", Format.temperatureMeasure(28.0, metric).text)
        assertEquals("82 °F", Format.temperatureMeasure(28.0, imperial).text)
        assertEquals("32 °F", Format.temperatureMeasure(0.0, imperial).text)
    }

    @Test
    fun elevationAndStrideInFeet() {
        // A 25 m palm is 82 ft.
        assertEquals("25 m", Format.elevationMeasure(25.0, metric).text)
        assertEquals("82 ft", Format.elevationMeasure(25.0, imperial).text)
        assertEquals("3.67 ft", Format.shortLengthMeasure(1.12, imperial).text)
        assertEquals("1.12 m", Format.shortLengthMeasure(1.12, metric).text)
    }
}
