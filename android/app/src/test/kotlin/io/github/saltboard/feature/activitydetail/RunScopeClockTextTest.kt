// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import java.time.LocalTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The lap/run span in the scope stepper, in both time formats ([RunScope.clockText]). */
class RunScopeClockTextTest {
    private lateinit var saved: Locale

    @Before
    fun setUp() {
        saved = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(saved)
    }

    private fun scope(start: LocalTime?, end: LocalTime?) = RunScope(
        number = 1,
        isLongest = false,
        stats = emptyList(),
        heartRate = null,
        speed = null,
        hasGps = false,
        startLocal = start,
        endLocal = end,
    )

    private fun String?.plain(): String? = this?.replace(' ', ' ')

    @Test
    fun aLapShowsItsSpanInTheUsersFormat() {
        val lap = scope(LocalTime.of(17, 2), LocalTime.of(17, 9))
        assertEquals("17:02–17:09", lap.clockText(is24Hour = true))
        assertEquals("5:02–5:09 PM", lap.clockText(is24Hour = false).plain())
    }

    @Test
    fun aLapAcrossNoonNamesBothHalves() {
        val lap = scope(LocalTime.of(11, 58), LocalTime.of(12, 4))
        assertEquals("11:58 AM–12:04 PM", lap.clockText(is24Hour = false).plain())
    }

    @Test
    fun missingTimes() {
        assertEquals("07:00", scope(LocalTime.of(7, 0), null).clockText(is24Hour = true))
        assertNull(scope(null, LocalTime.of(7, 0)).clockText(is24Hour = true))
    }
}
