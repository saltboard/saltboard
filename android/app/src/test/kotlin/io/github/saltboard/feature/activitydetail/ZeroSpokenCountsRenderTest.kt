// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.units.MeasureUnit
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Spoken counts of zero read naturally (#67, docs/ux-i18n.md 4): CLDR "one" covers 0 in Portuguese
 * and French, so a plain plural would read "0 minuto". A heart-rate zone that rounds to 0 minutes
 * reads "under a minute" or "no time", and a spoken unit of 0 reads in the plural in Portuguese
 * ("0 metros") and in the singular in French ("0 mètre", the French rule for 0).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ZeroSpokenCountsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Shows each spoken text and checks it reads as [expected], in order. */
    private fun assertSpoken(vararg expected: String) {
        compose.setContent {
            Column {
                Text(spokenMinutes(0.0))
                Text(spokenMinutes(20.0))
                Text(spokenMinutes(600.0))
                Text(spokenDuration(20.0))
                Text(spokenMeasure(Measure("0", MeasureUnit.Meter)))
                Text(spokenMeasure(Measure("0", MeasureUnit.Celsius)))
                Text(spokenMeasure(Measure("1", MeasureUnit.Meter)))
            }
        }
        expected.forEach {
            val found = compose.onAllNodesWithText(it).fetchSemanticsNodes()
            assertTrue("no text \"$it\"", found.isNotEmpty())
        }
    }

    @Test
    fun englishZoneMinutesNeverReadZero() {
        assertSpoken(
            "no time",
            "under a minute",
            "10 minutes",
            "0 meters",
            "0 degrees Celsius",
            "1 meter",
        )
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun portugueseReadsZeroInThePlural() {
        assertSpoken(
            "nenhum minuto",
            "menos de um minuto",
            "10 minutos",
            "0 metros",
            "0 graus Celsius",
            "1 metro",
        )
    }

    @Test
    @Config(qualifiers = "fr")
    fun frenchReadsZeroInTheSingular() {
        assertSpoken(
            "aucune minute",
            "moins d’une minute",
            "10 minutes",
            "0 mètre",
            "1 mètre",
        )
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishSaysAnEmptyZoneInWords() {
        assertSpoken(
            "zero minut",
            "poniżej minuty",
            "10 minut",
        )
    }

    @Test
    @Config(qualifiers = "ru")
    fun russianSaysAnEmptyZoneInWords() {
        assertSpoken(
            "ноль минут",
            "меньше минуты",
            "10 минут",
        )
    }

    @Test
    @Config(qualifiers = "ar")
    fun arabicSaysAnEmptyZoneInWords() {
        assertSpoken(
            "صفر دقيقة",
            "أقل من دقيقة",
        )
    }

    @Test
    @Config(qualifiers = "b+zh+Hans")
    fun simplifiedChineseSaysAnEmptyZoneInWords() {
        assertSpoken(
            "零分钟",
            "不到一分钟",
            "10 分钟",
        )
    }

    @Test
    @Config(qualifiers = "ja")
    fun japaneseSaysAnEmptyZoneInWords() {
        assertSpoken(
            "なし",
            "一分未満",
            "10 分",
        )
    }

    /** CLDR "one" covers 0 in Sinhala; its text has the number too. */
    @Test
    @Config(qualifiers = "si")
    fun sinhalaSaysAnEmptyZoneInWords() {
        assertSpoken(
            "මිනිත්තු බිංදුව",
            "මිනිත්තුවකට අඩු",
            "මිනිත්තු 10",
            "මීටර 0",
            "සෙල්සියස් අංශක 0",
            "මීටර 1",
        )
    }

    @Test
    @Config(qualifiers = "ta")
    fun tamilSaysAnEmptyZoneInWords() {
        assertSpoken(
            "பூஜ்ய நிமிடங்கள்",
            "ஒரு நிமிடத்துக்கும் குறைவு",
            "10 நிமிடங்கள்",
            "0 மீட்டர்",
            "0 டிகிரி செல்சியஸ்",
        )
    }

    @Test
    @Config(qualifiers = "ko")
    fun koreanSaysAnEmptyZoneInWords() {
        assertSpoken(
            "영 분",
            "일 분 미만",
            "10분",
            "0미터",
            "섭씨 0도",
        )
    }

    @Test
    @Config(qualifiers = "in")
    fun indonesianSaysAnEmptyZoneInWords() {
        assertSpoken(
            "nol menit",
            "kurang dari satu menit",
            "10 menit",
        )
    }
}
