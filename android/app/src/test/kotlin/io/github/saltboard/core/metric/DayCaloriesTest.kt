// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The calories of a day, as Today and the metric detail read them from their own answers. */
class DayCaloriesTest {
    @Test
    fun thePartsAddUpToTheShownTotal() {
        // 283 active + 1,749 resting = 2,032, whatever the total of the answer says.
        val calories = DayCalories.of(283.4, 1748.8, 2031.0)!!
        assertEquals(DayCalories(2032, 283, 1749), calories)
        assertTrue(calories.hasParts)
    }

    @Test
    fun withoutASensiblePairThereIsOnlyTheTotal() {
        assertFalse(DayCalories.of(283.0, 0.0, 2031.0)!!.hasParts) // resting 0
        assertFalse(DayCalories.of(null, null, 2031.0)!!.hasParts) // only the total
        assertEquals(2031, DayCalories.of(null, null, 2031.0)!!.total)
        assertFalse(DayCalories.of(-5.0, 2000.0, null)!!.hasParts) // negative active
        assertNull(DayCalories.of(null, null, null))
    }

    /** The history has no resting part: what the active one leaves of the total. */
    @Test
    fun theRestingPartFollowsFromTheTotal() {
        assertEquals(DayCalories(2032, 283, 1749), DayCalories.of(283.4, 2032.2))
        assertEquals(DayCalories(1707, 0, 1707), DayCalories.of(0.0, 1707.0))
        assertEquals(DayCalories(1707, null, null), DayCalories.of(null, 1707.0))
        // More than the total, or all of it: no sensible pair.
        assertEquals(DayCalories(1707, null, null), DayCalories.of(1800.0, 1707.0))
        assertEquals(DayCalories(1707, null, null), DayCalories.of(1707.0, 1707.0))
        assertNull(DayCalories.of(500.0, null))
        assertNull(DayCalories.of(0.0, 0.0))
    }

    /** The number of the tapped card is the number of the page, in every fraction. */
    @Test
    fun todayAndTheHistoryAgree() {
        for (active in listOf(0.0, 0.25, 210.5, 211.49, 433.75)) {
            for (resting in listOf(0.75, 1126.0, 1126.5, 1690.49)) {
                val today = DayCalories.of(active, resting, null)
                assertEquals("$active + $resting", today, DayCalories.of(active, active + resting))
            }
        }
    }
}
