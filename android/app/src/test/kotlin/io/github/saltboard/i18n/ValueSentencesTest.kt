// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.i18n

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.qa.QaRequest
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.LocaleRule
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * A time in the 12-hour clock ends in a full stop in some languages and regions ("3:42 p. m."), and
 * so does a date with a short month ("5 déc.") or a Russian year ("2026 г."), so no text sets one of
 * its own right behind it. In every shipped language, and in regions that write the marker with
 * full stops where the language's own does not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ValueSentencesTest {
    @get:Rule
    val locales = LocaleRule()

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

    @Test
    fun noTimeIsFollowedByTwoFullStops() {
        val times = mutableListOf<String>()
        for ((tag, locale) in phones) {
            speak(tag, locale)
            val time = Format.timeOfDay(LocalTime.of(15, 42), is24Hour = false)
            times += time
            for (id in sentences) assertOneFullStop(tag, id, time)
        }
        assertTrue("$times", times.any { it.trimEnd().endsWith(".") })
    }

    /** The day, week and month of the hints without data, and the days a search names. */
    @Test
    fun noDateIsFollowedByTwoFullStops() {
        val dates = mutableListOf<String>()
        for ((tag, locale) in phones) {
            speak(tag, locale)
            for (today in listOf(LocalDate.of(2026, 12, 31), LocalDate.of(2027, 12, 31))) {
                for (month in 1..12) {
                    val start = LocalDate.of(2026, month, 2)
                    val day = PeriodTitles.day(start, today).date
                    val week = PeriodTitles.week(start, start.plusDays(6), today)
                    val name = PeriodTitles.month(YearMonth.from(start), today)
                    val searched = Format.date(start, DateSkeleton.DAY_MONTH_YEAR)
                    dates += listOf(day, week, name, searched)
                    assertOneFullStop(tag, R.string.hint_old_day_body, day)
                    assertOneFullStop(tag, R.string.trends_hint_no_data_body, week)
                    assertOneFullStop(tag, R.string.trends_hint_no_data_body, name)
                    assertOneFullStop(tag, R.string.fitness_vo2_none_found, searched)
                    assertOneFullStop(tag, R.string.fitness_vo2_first_estimate, searched)
                }
            }
        }
        assertTrue("$dates", dates.any { it.trimEnd().endsWith(".") })
    }

    private fun speak(tag: String, locale: Locale) {
        RuntimeEnvironment.setQualifiers(TranslationFolders.deviceQualifier(tag))
        locales.usePhone(locale.toLanguageTag())
    }

    private fun assertOneFullStop(tag: String, @StringRes id: Int, value: String) {
        val text = RuntimeEnvironment.getApplication().getString(id, value, value)
        assertTrue("$tag: $text", value in text)
        assertFalse("$tag: $text", ".." in text.filterNot { it in INVISIBLE })
    }

    private companion object {
        /** Direction marks and isolates around a formatted value. */
        val INVISIBLE = '\u200E'..'\u200F' union ('\u2066'..'\u2069')
    }
}
