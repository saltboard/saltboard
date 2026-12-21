// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which types show a pace per meters, and the pace itself ([MetersPace]). */
class MetersPaceTest {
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
        assertEquals(SWIM_PACE_METERS, paceMeters("lap_swimming"))
        assertEquals(SWIM_PACE_METERS, paceMeters("open_water_swimming"))
        assertEquals(ROWING_SPLIT_METERS, paceMeters("indoor_rowing"))
        assertEquals(ROWING_SPLIT_METERS, paceMeters("rowing_v2"))
        assertNull(paceMeters("running"))
        assertNull(paceMeters(null))
    }

    @Test
    fun thePaceIsTheTimePerTheMeters() {
        assertEquals(MetersPace(125.0, 500), MetersPace.of(4.0, 500))
        assertEquals(MetersPace(200.0, 100), MetersPace.of(0.5, 100))
        assertNull(MetersPace.of(0.0, 500))
        assertNull(MetersPace.of(null, 100))
    }
}
