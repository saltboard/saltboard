// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.units

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Conversions and region defaults of [UnitSystem] (docs/ux-units.md 2). */
class UnitSystemTest {
    @Test
    fun imperialRegionsDefaultToImperial() {
        for (region in listOf("US", "LR", "MM", "us")) {
            assertEquals(region, UnitSystem.Imperial, UnitSystem.defaultFor(region))
        }
    }

    @Test
    fun everythingElseDefaultsToMetric() {
        // The UK mixes miles and stones with metric; metric is the documented default.
        for (region in listOf("GB", "DE", "PL", "AE", "CA", "AU", "", null)) {
            assertEquals(region, UnitSystem.Metric, UnitSystem.defaultFor(region))
        }
    }

    @Test
    fun storedKeysRoundTrip() {
        for (units in UnitSystem.entries) assertEquals(units, UnitSystem.fromKey(units.key))
        assertEquals("metric", UnitSystem.Metric.key)
        assertEquals("imperial", UnitSystem.Imperial.key)
        assertNull(UnitSystem.fromKey(null))
        assertNull(UnitSystem.fromKey("stone"))
    }

    @Test
    fun conversionsUseTheExactFactors() {
        val imperial = UnitSystem.Imperial
        assertEquals(1.0, imperial.distance(1609.344), 1e-12)
        assertEquals(5.0, UnitSystem.Metric.distance(5000.0), 1e-12)
        assertEquals(1.0, imperial.short(0.3048), 1e-12)
        assertEquals(82.02, imperial.short(25.0), 0.01)
        assertEquals(2.20462, imperial.weight(1.0), 1e-5)
        assertEquals(11.16, imperial.volume(330.0), 0.01)
        assertEquals(212.0, imperial.temperature(100.0), 1e-9)
        assertEquals(-40.0, imperial.temperature(-40.0), 1e-9)
        // 10 km/h and its mile equivalent; pace 6:00 per km = 9:39 per mile.
        assertEquals(36.0, UnitSystem.Metric.speed(10.0), 1e-9)
        assertEquals(22.369, imperial.speed(10.0), 1e-3)
        assertEquals(360.0, UnitSystem.Metric.paceSeconds(1000.0 / 360.0), 1e-9)
        assertEquals(579.4, imperial.paceSeconds(1000.0 / 360.0), 0.1)
    }

    @Test
    fun metricIsTheIdentity() {
        val metric = UnitSystem.Metric
        assertEquals(72.4, metric.weight(72.4), 0.0)
        assertEquals(330.0, metric.volume(330.0), 0.0)
        assertEquals(28.0, metric.temperature(28.0), 0.0)
        assertEquals(25.0, metric.short(25.0), 0.0)
    }

    @Test
    fun unitsOfEachSystem() {
        val imperial = UnitSystem.Imperial
        assertEquals(MeasureUnit.Mile, imperial.distanceUnit)
        assertEquals(MeasureUnit.Foot, imperial.shortUnit)
        assertEquals(MeasureUnit.MilePerHour, imperial.speedUnit)
        assertEquals(MeasureUnit.PerMile, imperial.paceUnit)
        assertEquals(MeasureUnit.Pound, imperial.weightUnit)
        assertEquals(MeasureUnit.FluidOunce, imperial.volumeUnit)
        assertEquals(MeasureUnit.Fahrenheit, imperial.temperatureUnit)
        assertEquals(MeasureUnit.Kilometer, UnitSystem.Metric.distanceUnit)
        assertEquals(MeasureUnit.Celsius, UnitSystem.Metric.temperatureUnit)
        assertEquals(MeasureUnit.Mile, MeasureUnit.fromSymbol("mi"))
        assertNull(MeasureUnit.fromSymbol("bpm"))
    }
}
