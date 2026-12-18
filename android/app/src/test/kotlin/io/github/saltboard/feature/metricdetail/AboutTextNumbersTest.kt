// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.FakeAppLanguage
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The numbers in the "About this metric" texts and the guide numbers of legends and insights come
 * from the formatter (#193): in Arabic (Egypt) they are Arabic-Indic digits, never Latin ones
 * written into the Arabic text, and in German (a comma-decimal locale) Latin digits. Every metric's
 * About card is drawn as the metric detail draws it, with the formatting locale loaded as
 * `MainActivity` loads it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class AboutTextNumbersTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @After
    fun tearDown() {
        AppLocale.unload()
        FormatSymbols.use()
    }

    @Test
    @Config(qualifiers = "ar-rEG")
    fun arabicTextsUseArabicIndicDigits() {
        val texts = aboutTexts("ar-EG")
        val latin = texts.filter { text -> NAMES.replace(text, "").any { it in '0'..'9' } }
        assertTrue("Latin digits in Arabic text:\n${latin.joinToString("\n")}", latin.isEmpty())
        val scales = texts.count { "٠" in it && "١٠٠" in it }
        assertTrue("Body Battery and stress: 0–100", scales >= 2)
        assertTrue("stress bands", texts.any { "٧٦" in it && "٥١" in it && "٢٦" in it })
        assertTrue("intensity: 150 a week", texts.any { "١٥٠" in it })
        assertEquals("٢٨", GuideNumbers.baselineDays())
        assertEquals("٣", GuideNumbers.restingHrBand())
        assertEquals("٧", GuideNumbers.sleepHours())
        assertEquals("١٥٠", GuideNumbers.weeklyIntensityMinutes())
        assertEquals("٧", GuideNumbers.hrvAverageDays())
    }

    @Test
    @Config(qualifiers = "de-rDE")
    fun germanTextsUseLatinDigits() {
        val texts = aboutTexts("de-DE")
        assertTrue("Body Battery: 0–100", texts.any { "von 0–100" in it })
        assertTrue("stress bands", texts.any { "0–25 Ruhe" in it && "76–100 hoch" in it })
        assertTrue("intensity: 150 a week", texts.any { "mindestens 150 pro Woche" in it })
        assertTrue("sleep: 7 hours", texts.any { "7 oder mehr Stunden" in it })
        assertEquals("150", GuideNumbers.weeklyIntensityMinutes())
    }

    /** The texts of every metric's About card in [tag], drawn in one column. */
    private fun aboutTexts(tag: String): List<String> {
        AppLocale.load(FakeAppLanguage(system = listOf(tag)))
        val app = RuntimeEnvironment.getApplication()
        val config = Configuration(app.resources.configuration)
            .apply { setLocale(Locale.forLanguageTag(tag)) }
        FormatSymbols.load(app.createConfigurationContext(config).resources)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column { DetailMetric.entries.forEach { AboutCard(it) } }
            }
        }
        return compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
            .fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
            .map { it.text }
    }

    private companion object {
        /** Names that keep their digit in every language. */
        val NAMES = Regex("VO2|SpO2")
    }
}
