// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.units

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Time format" resolution against the phone's setting (docs/ux-units.md 6). */
class ClockFormatTest {
    @Test
    fun systemFollowsThePhone() {
        assertTrue(ClockFormat.System.is24Hour(systemIs24Hour = true))
        assertFalse(ClockFormat.System.is24Hour(systemIs24Hour = false))
    }

    @Test
    fun anExplicitChoiceOverridesThePhone() {
        for (system in listOf(true, false)) {
            assertFalse(ClockFormat.TwelveHour.is24Hour(system))
            assertTrue(ClockFormat.TwentyFourHour.is24Hour(system))
        }
    }

    @Test
    fun storedKeysRoundTrip() {
        ClockFormat.entries.forEach { assertEquals(it, ClockFormat.fromKey(it.key)) }
        assertEquals(listOf("system", "12h", "24h"), ClockFormat.entries.map { it.key })
        assertNull(ClockFormat.fromKey(null))
        assertNull(ClockFormat.fromKey("13h"))
    }
}
