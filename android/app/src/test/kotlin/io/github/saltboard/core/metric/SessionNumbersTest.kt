// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The totals of joined sessions (docs/ux-activity-extras.md 3.5). Made-up numbers. */
class SessionNumbersTest {
    private val first = SessionNumbers(
        durationSeconds = 3_000.0,
        distanceMeters = 6_000.0,
        averageSpeedMps = 3.0,
        maxSpeedMps = 6.0,
        averageHr = 120.0,
        maxHr = 150.0,
        elevationGainMeters = 0.0,
        calories = 300.0,
        waves = 9,
        longestWaveMeters = 410.0,
        activeSeconds = 900.0,
    )
    private val second = first.copy(
        durationSeconds = 1_000.0,
        distanceMeters = 4_000.0,
        averageSpeedMps = 1.0,
        maxSpeedMps = 6.4,
        averageHr = 140.0,
        maxHr = 148.0,
        elevationGainMeters = 12.0,
        waves = 8,
        longestWaveMeters = 380.0,
        activeSeconds = 700.0,
    )

    @Test
    fun sumsAndBestValues() {
        val total = outingTotals(listOf(first, second))
        assertEquals(4_000.0, total.durationSeconds!!, 0.0)
        assertEquals(10_000.0, total.distanceMeters!!, 0.0)
        assertEquals(600.0, total.calories!!, 0.0)
        assertEquals(12.0, total.elevationGainMeters!!, 0.0)
        assertEquals(17, total.waves)
        assertEquals(1_600.0, total.activeSeconds!!, 0.0)
        assertEquals(6.4, total.maxSpeedMps!!, 0.0)
        assertEquals(150.0, total.maxHr!!, 0.0)
        assertEquals(410.0, total.longestWaveMeters!!, 0.0)
    }

    @Test
    fun averagesAreWeighted() {
        val total = outingTotals(listOf(first, second))
        // 3000 s at 120 and 1000 s at 140, not the plain mean of 130.
        assertEquals(125.0, total.averageHr!!, 1e-9)
        // 6 km at 3 m/s take 2000 s and 4 km at 1 m/s 4000 s.
        assertEquals(10_000.0 / 6_000.0, total.averageSpeedMps!!, 1e-9)
        // A part without heart rate (strap lost) neither counts nor hides the others.
        val noHr = second.copy(averageHr = null, maxHr = null)
        assertEquals(120.0, outingTotals(listOf(first, noHr)).averageHr!!, 1e-9)
    }

    @Test
    fun aMissingValueNeverMakesASmallerTotal() {
        val bare = SessionNumbers(durationSeconds = 600.0, maxSpeedMps = 5.0)
        val total = outingTotals(listOf(first, bare))
        assertEquals(3_600.0, total.durationSeconds!!, 0.0)
        assertNull(total.distanceMeters)
        assertNull(total.averageSpeedMps)
        assertNull(total.calories)
        // Without its file nobody knows the waves of the second part.
        assertNull(total.waves)
        assertEquals(SessionNumbers(), outingTotals(emptyList()))
    }

    @Test
    fun aPartWithoutWavesAddsNoneAndNotTheBoatsSpeed() {
        val none = SessionNumbers(durationSeconds = 900.0, maxSpeedMps = 11.0, waves = 0)
        val total = outingTotals(listOf(first, none, second))
        assertEquals(17, total.waves)
        assertEquals(6.4, total.maxSpeedMps!!, 0.0)
        assertEquals(1_600.0, total.activeSeconds!!, 0.0)
        // A sport without waves keeps the best speed of all parts.
        val run = first.copy(waves = 0)
        assertEquals(11.0, outingTotals(listOf(run, none)).maxSpeedMps!!, 0.0)
    }

    /** A maximum names its part; the boat's speed of a part without waves never does. */
    @Test
    fun theBestsNameTheirPart() {
        val parts = listOf(
            SessionNumbers(waves = 2, maxSpeedMps = 5.0, maxHr = 160.0, longestWaveMeters = 300.0),
            SessionNumbers(waves = 0, maxSpeedMps = 12.0, maxHr = 160.0),
            SessionNumbers(
                waves = 3,
                maxSpeedMps = 6.0,
                longestWaveMeters = 400.0,
                longestWaveSeconds = 80.0,
            ),
        )
        assertEquals(OutingBests(maxSpeed = 2, maxHr = 0, longestWave = 2), outingBests(parts))
        assertEquals(80.0, outingTotals(parts).longestWaveSeconds!!, 0.0)
        assertEquals(OutingBests(null, null, null), outingBests(listOf(SessionNumbers())))
    }
}
