// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * Clock times in the user's 12/24-hour format, written the locale's way ([Format.timeOfDay],
 * [Format.timeWindow], [Format.axisHour], [Format.hourOfDay], date-times), and signed minutes.
 *
 * The JDK (CLDR 42+) and recent Android put a narrow no-break space before "AM"; [plain] turns it
 * into a space so the expectations stay readable. German, Finnish and Korean are not shipped yet:
 * the tests count them as shipped ([AppLocale.shipped]) to check those languages' own patterns.
 */
class TimeFormatTest {
    private lateinit var saved: Locale

    @Before
    fun setUp() {
        saved = Locale.getDefault()
        Locale.setDefault(Locale.US)
        AppLocale.shipped = AppLocale.SHIPPED.toSet() + setOf("de", "fi", "ko")
    }

    @After
    fun tearDown() {
        Locale.setDefault(saved)
        AppLocale.shipped = AppLocale.SHIPPED.toSet()
    }

    private fun String.plain(): String = replace(' ', ' ').replace(' ', ' ')

    @Test
    fun timeOfDayFollowsThe24HourSetting() {
        assertEquals("01:00", Format.timeOfDay(LocalTime.of(1, 0), is24Hour = true))
        assertEquals("1:00 AM", Format.timeOfDay(LocalTime.of(1, 0), is24Hour = false).plain())
        assertEquals("9:20 PM", Format.timeOfDay(LocalTime.of(21, 20), is24Hour = false).plain())
        assertEquals("12:00 AM", Format.timeOfDay(LocalTime.MIDNIGHT, is24Hour = false).plain())
    }

    @Test
    fun dayMonthTimeFollowsThe24HourSetting() {
        val evening = LocalDateTime.of(2026, 12, 21, 18, 40)
        assertEquals("21 Dec, 18:40", Format.dayMonthTime(evening, is24Hour = true))
        assertEquals("21 Dec, 6:40 PM", Format.dayMonthTime(evening, is24Hour = false).plain())
    }

    @Test
    fun aTwentyFourHourLocaleCanStillShowTwelveHours() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("13:05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
        assertEquals("1:05 PM", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = false).plain())
    }

    @Test
    fun theLocaleKeepsItsSeparatorsAndMarker() {
        Locale.setDefault(Locale.forLanguageTag("fi-FI"))
        assertEquals("13.05", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = true))
        Locale.setDefault(Locale.UK)
        assertEquals("1:05 pm", Format.timeOfDay(LocalTime.of(13, 5), is24Hour = false).plain())
    }

    @Test
    fun windowSharesOneMarkerOnlyWithinTheSameHalfOfTheDay() {
        val one = LocalTime.of(1, 0)
        val oneTwenty = LocalTime.of(1, 20)
        assertEquals("01:00–01:20", Format.timeWindow(one, oneTwenty, is24Hour = true))
        assertEquals("1:00–1:20 AM", Format.timeWindow(one, oneTwenty, is24Hour = false).plain())
        assertEquals(
            "11:40 PM–12:20 AM",
            Format.timeWindow(LocalTime.of(23, 40), LocalTime.of(0, 20), is24Hour = false).plain(),
        )
        assertEquals(
            "23:40–00:20",
            Format.timeWindow(LocalTime.of(23, 40), LocalTime.of(0, 20), is24Hour = true),
        )
    }

    @Test
    fun aLeadingMarkerStaysInFrontOfTheWindow() {
        Locale.setDefault(Locale.KOREA)
        val window = Format.timeWindow(LocalTime.of(1, 0), LocalTime.of(1, 20), is24Hour = false)
        assertEquals("오전 1:00–1:20", window.plain())
    }

    @Test
    fun axisHoursAreCompact() {
        assertEquals("0", Format.axisHour(0, is24Hour = true))
        assertEquals("13", Format.axisHour(13, is24Hour = true))
        assertEquals("1 PM", Format.axisHour(13, is24Hour = false).plain())
        // Overnight charts run past midnight: 24 and 26 wrap onto the clock.
        assertEquals("12 AM", Format.axisHour(24, is24Hour = false).plain())
        assertEquals("2", Format.axisHour(26, is24Hour = true))
        assertEquals("11 PM", Format.axisHour(-1, is24Hour = false).plain())
    }

    @Test
    fun fractionalHoursWrapOntoTheClock() {
        assertEquals("23:40", Format.hourOfDay(-20 / 60.0, is24Hour = true))
        assertEquals("11:40 PM", Format.hourOfDay(-20 / 60.0, is24Hour = false).plain())
        assertEquals("01:30", Format.hourOfDay(25.5, is24Hour = true))
    }

    @Test
    fun dateTimesFollowTheSettingOrTheLocale() {
        val at = LocalDateTime.of(2026, 12, 4, 13, 5)
        assertEquals("Dec 4, 2026, 1:05 PM", Format.dateTime(at).plain())
        assertEquals("Dec 4, 2026, 13:05", Format.dateTime(at, is24Hour = true))
        assertEquals("Dec 4, 2026, 1:05 PM", Format.dateTime(at, is24Hour = false).plain())
        assertEquals("Fri 13:05", Format.weekdayTime(at, is24Hour = true))
        assertEquals("Fri 1:05 PM", Format.weekdayTime(at, is24Hour = false).plain())
    }

    @Test
    fun hourCycleRewriteLeavesQuotedTextAlone() {
        assertEquals("HH:mm 'h'", Format.withHourCycle("h:mm a 'h'", is24Hour = true))
        assertEquals("h 'Uhr' a", Format.withHourCycle("H 'Uhr'", is24Hour = false))
        assertEquals("HH:mm", Format.withHourCycle("HH:mm", is24Hour = true))
        assertEquals("a h:mm", Format.withHourCycle("a h:mm", is24Hour = false))
        assertEquals("HH:mm", Format.withHourCycle("a h:mm", is24Hour = true))
    }

    @Test
    fun signedMinutesUseATrueMinusSign() {
        assertEquals("−20m", Format.signedMinutes(-20))
        assertEquals("+1h 05m", Format.signedMinutes(65))
        assertEquals("0m", Format.signedMinutes(0))
    }
}
