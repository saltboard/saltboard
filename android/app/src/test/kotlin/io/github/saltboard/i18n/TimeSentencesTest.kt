// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Format
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.FakeAppLanguage
import java.time.LocalTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A time in the 12-hour clock ends in a full stop in some languages and regions ("3:42 p. m."), so
 * no text sets one of its own right behind it. In every shipped language, and in regions that write
 * the marker with full stops where the language's own does not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class TimeSentencesTest {
    /** The locale of a phone by the language tag its texts are found under. */
    private val phones: Map<String, Locale> =
        AppLocale.SHIPPED.associateWith(QaRequest::systemLocale) +
            listOf("en-CA", "fr-CA", "es-MX").associateWith(Locale::forLanguageTag)

    /** The texts with a time that are sentences. */
    private val sentences = listOf(
        R.string.hint_rate_limited_body,
        R.string.sleep_coach_info_window,
        R.string.sleep_coach_info_midpoints,
    )

    @After
    fun tearDown() = AppLocale.unload()

    @Test
    fun noTextEndsInTwoFullStops() {
        val markers = mutableListOf<String>()
        for ((tag, locale) in phones) {
            RuntimeEnvironment.setQualifiers(TranslationFolders.deviceQualifier(tag))
            AppLocale.load(FakeAppLanguage(system = listOf(locale.toLanguageTag())))
            val time = Format.timeOfDay(LocalTime.of(15, 42), is24Hour = false)
            markers += time.filterNot { it.isDigit() }
            for (id in sentences) {
                val text = RuntimeEnvironment.getApplication().getString(id, time, time)
                assertTrue("$tag: $text", time in text)
                assertFalse("$tag: $text", ".." in text.filterNot { it in INVISIBLE })
            }
        }
        assertTrue("$markers", markers.any { it.trimEnd().endsWith(".") })
    }

    private companion object {
        /** Direction marks and isolates around a formatted value. */
        val INVISIBLE = '\u200E'..'\u200F' union ('\u2066'..'\u2069')
    }
}
