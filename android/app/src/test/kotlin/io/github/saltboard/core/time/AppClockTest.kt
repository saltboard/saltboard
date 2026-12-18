// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.time

import io.github.saltboard.testing.FakeClock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app's one clock (#13): the system clock reads the phone, a fake one what a test says. */
class AppClockTest {
    @Test
    fun theSystemClockReadsThePhonesDateTimeAndZone() {
        val zone = ZoneId.systemDefault()
        val before = System.currentTimeMillis()
        val dayBefore = LocalDate.now(zone)
        val millis = SystemAppClock.nowMillis()
        val today = SystemAppClock.today()
        val dayAfter = LocalDate.now(zone)
        val after = System.currentTimeMillis()
        assertEquals(zone, SystemAppClock.zone)
        assertTrue(millis in before..after)
        assertTrue(today == dayBefore || today == dayAfter)
    }

    @Test
    fun localTimeIsNowInTheClocksZone() {
        // 2026-12-02T20:30:00Z is 00:30 the next day in Dubai (UTC+4).
        val millis = 1_796_243_400_000L
        assertEquals(LocalTime.of(20, 30), FakeClock(LocalDate.of(2026, 12, 2), millis).localTime())
        val dubai = FakeClock(LocalDate.of(2026, 12, 3), millis, ZoneId.of("Asia/Dubai"))
        assertEquals(LocalTime.of(0, 30), dubai.localTime())
    }

    @Test
    fun aFakeClockMovesWithTheTest() {
        var day = LocalDate.of(2026, 12, 2)
        var millis = 0L
        val clock = FakeClock({ day }, { millis })
        assertEquals(ZoneOffset.UTC, clock.zone)
        day = day.plusDays(1)
        millis = 60_000L
        assertEquals(LocalDate.of(2026, 12, 3), clock.today())
        assertEquals(60_000L, clock.nowMillis())
    }
}
