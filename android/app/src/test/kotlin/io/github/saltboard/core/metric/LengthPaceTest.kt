// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which types show a pace per a fixed length, and the pace itself ([LengthPace]). */
class LengthPaceTest {
    @Test
    fun rowingOnTheWaterAndOnTheMachine() {
        listOf("rowing", "rowing_v2", "indoor_rowing", "INDOOR_ROWING").forEach {
            assertTrue(it, isRowing(it))
        }
        listOf("running", "lap_swimming", "kayaking_v2", "", null).forEach {
            assertFalse("$it", isRowing(it))
        }
    }

    @Test
    fun swimsPer100mAndRowingPer500m() {
        assertEquals(PaceLength.Swim100m, PaceLength.of("lap_swimming", UnitSystem.Metric))
        assertEquals(PaceLength.Swim100m, PaceLength.of("open_water_swimming", UnitSystem.Metric))
        assertEquals(PaceLength.Rowing500m, PaceLength.of("indoor_rowing", UnitSystem.Metric))
        assertEquals(PaceLength.Rowing500m, PaceLength.of("rowing_v2", UnitSystem.Metric))
        assertNull(PaceLength.of("running", UnitSystem.Metric))
        // Of the four only open water, which has no pool, follows a person who uses miles.
        val imperial = listOf("lap_swimming", "open_water_swimming", "indoor_rowing", "running")
            .map { PaceLength.of(it, UnitSystem.Imperial) }
        assertEquals(
            listOf(PaceLength.Swim100m, PaceLength.Swim100yd, PaceLength.Rowing500m, null),
            imperial,
        )
        assertNull(PaceLength.of(null, UnitSystem.Metric))
    }

    @Test
    fun thePaceIsTheTimePerTheLength() {
        assertEquals(
            LengthPace(125.0, PaceLength.Rowing500m),
            LengthPace.of(4.0, PaceLength.Rowing500m),
        )
        assertEquals(
            LengthPace(200.0, PaceLength.Swim100m),
            LengthPace.of(0.5, PaceLength.Swim100m),
        )
        assertNull(LengthPace.of(0.0, PaceLength.Rowing500m))
        assertNull(LengthPace.of(null, PaceLength.Swim100m))
    }

    /** 100 yd = 91.44 m: 0.9144 m/s is 1:40 per 100 yd and 1:49 per 100 m. */
    @Test
    fun thePacePer100YardsIsConverted() {
        assertEquals(PaceLength.Swim100yd, PaceLength.swim(LengthUnit.Yards))
        assertEquals(PaceLength.Swim100m, PaceLength.swim(LengthUnit.Meters))
        assertEquals(91.44, PaceLength.Swim100yd.meters, 1e-9)
        assertEquals(100.0, LengthPace.of(0.9144, PaceLength.Swim100yd)!!.seconds, 1e-9)
        assertEquals(109.36, LengthPace.of(0.9144, PaceLength.Swim100m)!!.seconds, 0.01)
    }
}
