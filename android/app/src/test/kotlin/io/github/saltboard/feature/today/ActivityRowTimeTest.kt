// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import java.time.LocalDateTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Start times of Today's activity rows in both time formats ([activityRowTime]). */
class ActivityRowTimeTest {
    private lateinit var saved: Locale
    private val start = LocalDateTime.of(2026, 12, 6, 7, 12)

    @Before
    fun setUp() {
        saved = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(saved)
    }

    private fun String.plain(): String = replace(' ', ' ')

    @Test
    fun aDayShowsOnlyTheTime() {
        assertEquals("07:12", activityRowTime(start, showDay = false, is24Hour = true))
        assertEquals("7:12 AM", activityRowTime(start, showDay = false, is24Hour = false).plain())
    }

    @Test
    fun aWeekAddsTheWeekday() {
        assertEquals("Sun 07:12", activityRowTime(start, showDay = true, is24Hour = true))
        assertEquals(
            "Sun 7:12 AM",
            activityRowTime(start, showDay = true, is24Hour = false).plain(),
        )
    }

    @Test
    fun theWeekdayIsLocalized() {
        Locale.setDefault(Locale.forLanguageTag("pl-PL"))
        assertEquals("niedz. 07:12", activityRowTime(start, showDay = true, is24Hour = true))
    }
}
