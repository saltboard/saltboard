// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the map and its stand-in draw of a session with waves (docs/ux-activity-extras.md §7.2). */
class RunMapLookTest {
    private val first = TrackRun(1, listOf(-33.05 to 68.25, -33.05 to 68.26))
    private val longest = TrackRun(2, listOf(-33.06 to 68.27, -33.06 to 68.25), highlight = true)
    private val noGps = TrackRun(3, emptyList())
    private val last = TrackRun(4, listOf(-33.07 to 68.25, -33.07 to 68.26))
    private val runs = listOf(first, longest, noGps, last)

    @Test
    fun theSessionHasEveryWaveWithTheLongestOnTopAndNoEnds() {
        val look = runMapLook(runs, selected = null)!!
        assertTrue(look.session)
        assertEquals(listOf(first, last, longest), look.waves)
        assertEquals(listOf(false, false, true), look.waves.map(look::accents))
        assertNull(look.ends)
    }

    @Test
    fun aChosenWaveIsAloneInTheActivitysColourWithItsOwnEnds() {
        for (wave in listOf(first, longest, last)) {
            val look = runMapLook(runs, selected = wave.number)!!
            assertFalse(look.session)
            assertEquals(listOf(wave), look.waves)
            assertFalse("wave ${wave.number}", look.accents(wave))
            assertEquals(wave.points.first() to wave.points.last(), look.ends)
        }
    }

    @Test
    fun aWaveWithoutGpsKeepsTheSession() {
        assertEquals(runMapLook(runs, selected = null), runMapLook(runs, selected = 3))
    }

    @Test
    fun withoutAWaveWithGpsTheTrackIsPlain() {
        assertNull(runMapLook(emptyList(), selected = null))
        assertNull(runMapLook(listOf(noGps), selected = 3))
    }
}
