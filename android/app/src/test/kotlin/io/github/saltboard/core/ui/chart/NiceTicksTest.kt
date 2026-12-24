// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NiceTicksTest {
    @Test
    fun heartRateRangeGetsCleanTicks() {
        assertEquals(listOf(40.0, 90.0, 140.0), niceTicks(44.0, 139.0))
    }

    @Test
    fun barsStartAtZero() {
        assertEquals(listOf(0.0, 6000.0, 12000.0), niceTicks(0.0, 10075.0, includeZero = true))
    }

    @Test
    fun bodyBatteryScale() {
        assertEquals(listOf(0.0, 50.0, 100.0), niceTicks(0.0, 100.0, includeZero = true))
    }

    @Test
    fun flatDataStillHasTwoDistinctTicks() {
        val ticks = niceTicks(55.0, 55.0)
        assertEquals(3, ticks.size)
        assertTrue(ticks.first() <= 55.0 && ticks.last() >= 55.0 && ticks.last() > ticks.first())
        assertEquals(listOf(0.0, 0.5, 1.0), niceTicks(0.0, 0.0, includeZero = true))
    }

    @Test
    fun ticksAlwaysCoverData() {
        val cases = listOf(0.0 to 7.3, 12.0 to 98.0, 3.2 to 3.9, 0.0 to 152.0, 1200.0 to 1999.0)
        for ((lo, hi) in cases) {
            val t = niceTicks(lo, hi)
            assertTrue("$lo..$hi -> $t", t.first() <= lo + 1e-9 && t.last() >= hi - 1e-9)
        }
    }

    /** A level that moves by less than 1 is no storm: whole numbers, at least the smallest span. */
    @Test
    fun aLevelHasASmallestSpanAroundItsMiddle() {
        assertEquals(listOf(46.0, 48.0, 50.0), levelTicks(listOf(47.1, 47.9, 47.6), 4))
        assertEquals(listOf(45.0, 47.0, 49.0), levelTicks(listOf(47.0), 4))
        assertEquals(listOf(42.0, 46.0, 50.0), levelTicks(listOf(42.6, 48.7), 4))
        assertEquals(null, levelTicks(emptyList(), 4))
        for (tenths in 0..40) {
            val values = listOf(47.0 + tenths / 10.0, 47.0)
            val ticks = levelTicks(values, 4)!!
            assertTrue("$values: $ticks", ticks.first() <= values.min())
            assertTrue("$values: $ticks", ticks.last() >= values.max())
            assertTrue("$values: $ticks", ticks.last() - ticks.first() >= 4)
        }
    }

    /** A calm curve looks calm: at least the smallest span of its kind, around its middle. */
    @Test
    fun aCurveHasTheSmallestSpanOfItsKind() {
        assertEquals(
            listOf(130.0, 140.0, 150.0, 160.0),
            curveTicks(145.0, 152.0, CurveSpan.HeartRate),
        )
        assertEquals(
            listOf(90.0, 100.0, 110.0),
            curveTicks(100.0, 100.0, CurveSpan.HeartRate),
        )
        assertEquals(listOf(0.0, 2.0, 4.0), curveTicks(0.2, 0.9, CurveSpan.Speed))
        // A wide one keeps its own range, and one below sea level goes below 0.
        assertEquals(roundTicks(48.0, 150.0), curveTicks(48.0, 150.0, CurveSpan.HeartRate))
        assertEquals(
            listOf(50.0, 100.0, 150.0, 200.0),
            curveTicks(50.0, 171.0, CurveSpan.HeartRate),
        )
        assertTrue(curveTicks(-3.0, 1.0, CurveSpan.Elevation).first() < -10)
        CurveSpan.entries.filter { it != CurveSpan.Pace }.forEach { kind ->
            for (tenths in 0..500 step 7) {
                val ticks = curveTicks(60.0, 60 + tenths / 10.0, kind)
                val name = "$kind $tenths: $ticks"
                assertTrue(name, ticks.last() - ticks.first() >= kind.smallest)
                assertTrue(name, ticks.first() <= 60 && ticks.last() >= 60 + tenths / 10.0)
            }
        }
    }

    /** The heart rate axis: steps a reader counts in, never 50, 130, 210. */
    @Test
    fun roundTicksAreMultiplesOfTheirStep() {
        assertEquals(listOf(40.0, 80.0, 120.0, 160.0), roundTicks(48.0, 150.0))
        assertEquals(listOf(50.0, 100.0, 150.0, 200.0, 250.0), roundTicks(50.0, 205.0))
        assertEquals(listOf(50.0, 52.0, 54.0, 56.0), roundTicks(50.0, 56.0))
        assertEquals(listOf(52.0, 53.0, 54.0), roundTicks(52.0, 52.0))
        assertEquals(listOf(0.0, 50.0, 100.0), roundTicks(0.0, 100.0))
        for (low in 0..120 step 7) {
            for (high in low..260 step 11) {
                val ticks = roundTicks(low.toDouble(), high.toDouble())
                val step = ticks[1] - ticks[0]
                val name = "$low..$high -> $ticks"
                assertTrue(name, ticks.size in 3..5)
                assertTrue(name, ticks.first() <= low && ticks.last() >= high)
                assertTrue(name, ticks.all { it % step == 0.0 })
            }
        }
        assertEquals(3, roundTicks(Double.NaN, 5.0).size)
        assertEquals(5_000.0, roundTicks(300.0, 4_800.0).last(), 0.0)
    }

    @Test
    fun axisNumbers() {
        assertEquals("6k", chartAxisNumber(6000.0))
        assertEquals("12.5k", chartAxisNumber(12500.0))
        assertEquals("90", chartAxisNumber(90.0))
        assertEquals("2.5", chartAxisNumber(2.5))
    }
}
