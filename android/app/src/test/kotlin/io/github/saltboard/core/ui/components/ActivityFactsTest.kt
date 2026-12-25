// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Bidi
import java.time.LocalDateTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The start time and the duration of an activity on Today and in the list (#354): the duration is in
 * hours and minutes, so beside a 12-hour start time it never reads like a 24-hour time of day,
 * and neither breaks across lines. Synthetic values.
 */
class ActivityFactsTest {
    private lateinit var saved: Locale

    @Before
    fun setUp() {
        saved = Locale.getDefault()
        Locale.setDefault(Locale.US)
        AppLocale.shipped = AppLocale.SHIPPED.toSet()
    }

    @After
    fun tearDown() {
        Locale.setDefault(saved)
    }

    private val evening = LocalDateTime.of(2026, 12, 23, 20, 50)

    /** No-break and narrow no-break spaces as plain spaces, for readable expectations. */
    private fun String.plain(): String = replace('\u00A0', ' ').replace('\u202F', ' ')

    @Test
    fun theDurationIsHoursAndMinutesNotAClockTime() {
        assertEquals("22m", durationFact(22 * 60 + 26.0))
        assertEquals("1h 05m", durationFact(3_600 + 5 * 60 + 40.0).plain())
        assertEquals("<1m", durationFact(25.0))
        listOf(25.0, 1_346.0, 4_292.0).forEach {
            assertFalse(durationFact(it), ':' in durationFact(it))
        }
    }

    @Test
    fun aTwelveHourStartTimeAndTheDurationAreDistinct() {
        assertEquals(
            "8:50 PM",
            startFacts(evening, dated = false, is24Hour = false).single().plain(),
        )
        val latest = startFacts(evening, dated = true, is24Hour = false).map { it.plain() }
        assertEquals(2, latest.size)
        assertEquals("8:50 PM", latest.last())
        assertEquals("22m", durationFact(1_346.0))
    }

    @Test
    fun aTwentyFourHourStartTimeAndTheDurationAreDistinct() {
        assertEquals("20:50", startFacts(evening, dated = false, is24Hour = true).single())
        assertEquals("20:50", startFacts(evening, dated = true, is24Hour = true).last())
        assertEquals("22m", durationFact(1_346.0))
    }

    @Test
    fun theStartTimeAndTheDurationStayOnOneLine() {
        // The line may break after the date, never inside the date or the time.
        startFacts(evening, dated = true, is24Hour = false).forEach { assertFalse(it, ' ' in it) }
        assertFalse(' ' in durationFact(3_600 + 5 * 60.0))
    }

    @Test
    fun underAMinuteIsOneIsolateInRightToLeftLanguages() {
        Locale.setDefault(Locale.forLanguageTag("ar"))
        val text = durationFact(25.0)
        assertEquals(1, text.count { it == '\u2068' })
        assertTrue(text, Bidi.strip(text).startsWith("<"))
    }

    /** TalkBack gets the text without the marks and joiners that only the line breaking needs. */
    @Test
    fun theSpokenStartIsPlain() {
        for (tag in listOf("ja", "ko", "zh-Hans", "ar", "pl")) {
            Locale.setDefault(Locale.forLanguageTag(tag))
            val spoken = startFacts(evening, dated = true, is24Hour = false, spoken = true)
            assertFalse("$tag $spoken", spoken.any { text -> text.any { it in "\uFEFF\u00A0" } })
        }
    }
}
