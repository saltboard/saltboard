// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** [Format.monthYearInText] with Android's own date data: the month as it stands behind "Since". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MonthYearInTextTest {
    private val day = LocalDate.parse("2022-05-07")

    private fun text(language: String) =
        Format.monthYearInText(day, Locale.forLanguageTag(language))

    @Test
    fun theMonthTakesTheFormItHasInASentence() {
        assertEquals("May 2022", text("en-US"))
        // Not the form of a title, "maj 2022" and "май 2022".
        assertEquals("maja 2022", text("pl"))
        // Russian adds the word for "year".
        assertTrue(text("ru"), text("ru").startsWith("мая 2022"))
        assertEquals("Mai 2022", text("de"))
        assertEquals("maggio 2022", text("it"))
        assertEquals("mei 2022", text("nl"))
        assertEquals("2022年5月", text("ja"))
        assertEquals("2022년 5월", text("ko"))
        assertEquals("2022 මැයි", text("si"))
        assertEquals("மே 2022", text("ta"))
    }

    @Test
    fun itIsOneIsolatedRunInRightToLeftText() {
        val arabic = text("ar")
        assertEquals(Bidi.FSI, arabic.first())
        assertEquals(Bidi.PDI, arabic.last())
    }
}
