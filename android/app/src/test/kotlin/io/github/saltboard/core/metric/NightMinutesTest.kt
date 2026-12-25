// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import org.junit.Assert.assertEquals
import org.junit.Test

/** A night in whole minutes that can be summed (synthetic values). */
class NightMinutesTest {
    @Test
    fun theStagesAddUpToTheTimeAsleep() {
        // 8:27:55 asleep; 1:31:25 deep, 4:39:21 light, 2:17:09 REM.
        val night = NightMinutes.of(
            30_475,
            deep = 5_485,
            light = 16_761,
            rem = 8_229,
            awake = 1_530,
        )
        assertEquals(NightMinutes(508, deep = 92, light = 279, rem = 137, awake = 26), night)
        assertEquals(night.asleep, night.deep + night.light + night.rem)
    }

    @Test
    fun wholePartsAddUpWhenThePartsDo() {
        assertEquals(listOf(34, 33, 33), wholeParts(listOf(100 / 3.0, 100 / 3.0, 100 / 3.0), 100))
        assertEquals(listOf(45, 30, 15, 5, 5), wholeParts(listOf(45.0, 30.0, 15.0, 5.0, 5.0), 100))
        // Parts that never made the total are only rounded: nothing is invented.
        assertEquals(listOf(11, 20), wholeParts(listOf(10.6, 20.2), 60))
    }
}
