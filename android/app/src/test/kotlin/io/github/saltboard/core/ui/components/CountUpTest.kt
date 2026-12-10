// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Today's numbers counting up when a refresh replaces the hint (docs/ux-empty-states.md 3). */
class CountUpTest {
    @Test
    fun countsFromZeroToTheTargetAndEndsOnIt() {
        assertEquals(0, CountUp.valueAt(8_412, 0f))
        assertEquals(4_206, CountUp.valueAt(8_412, 0.5f))
        assertEquals(8_412, CountUp.valueAt(8_412, 1f))
    }

    @Test
    fun neverShowsMoreThanTheValueOrLessThanZero() {
        assertEquals(8_412, CountUp.valueAt(8_412, 1.2f))
        assertEquals(0, CountUp.valueAt(8_412, -0.3f))
        assertEquals(0, CountUp.valueAt(0, 0.7f))
        // Rounding near the end never jumps past the target.
        assertEquals(3, CountUp.valueAt(3, 0.99f))
    }

    @Test
    fun onlyAHintGivingWayToDataCountsUp() {
        assertTrue(CountUp.replacesHint("NotSynced", null))
        assertFalse(CountUp.replacesHint(null, null))
        assertFalse(CountUp.replacesHint(null, "Offline"))
        assertFalse(CountUp.replacesHint("NotSynced", "Offline"))
    }
}
