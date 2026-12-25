// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.metric.CoachNight
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.SleepCoach
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.FakeAppLanguage
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The unit TalkBack reads after a metric's value has the form that number needs (#286,
 * docs/ux-i18n.md 4): Polish and Russian pick it from the whole number and have their own form
 * for decimals, and French and Brazilian Portuguese keep decimals below 2 in the singular, which
 * European Portuguese does not. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class MetricSpokenUnitsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    @Test
    @Config(qualifiers = "pl-rPL-h4000dp")
    fun polishUnitsAgreeWithTheirNumber() = assertHeroesRead(
        "pl-PL",
        Spoken(DetailMetric.Hrv, 1.0, "1 milisekunda"),
        Spoken(DetailMetric.Hrv, 2.0, "2 milisekundy"),
        Spoken(DetailMetric.Hrv, 5.0, "5 milisekund"),
        Spoken(DetailMetric.Hrv, 22.0, "22 milisekundy"),
        Spoken(DetailMetric.HeartRate, 52.0, "52 uderzenia na minutę"),
        Spoken(DetailMetric.HeartRate, 55.0, "55 uderzeń na minutę"),
        Spoken(DetailMetric.Intensity, 22.0, "22 minuty"),
        Spoken(DetailMetric.Distance, 6.4, "6,4 kilometra"),
        // The fitness age is shown and read as a whole number.
        Spoken(DetailMetric.FitnessAge, 38.4, "38 lat"),
    )

    @Test
    @Config(qualifiers = "ru-rRU-h4000dp")
    fun russianUnitsAgreeWithTheirNumber() = assertHeroesRead(
        "ru-RU",
        Spoken(DetailMetric.Hrv, 1.0, "1 миллисекунда"),
        Spoken(DetailMetric.Hrv, 2.0, "2 миллисекунды"),
        Spoken(DetailMetric.Hrv, 5.0, "5 миллисекунд"),
        Spoken(DetailMetric.Hrv, 22.0, "22 миллисекунды"),
        Spoken(DetailMetric.HeartRate, 52.0, "52 удара в минуту"),
        Spoken(DetailMetric.Spo2, 91.0, "91 процент"),
        Spoken(DetailMetric.Spo2, 95.0, "95 процентов"),
        Spoken(DetailMetric.Distance, 6.4, "6,4 километра"),
    )

    @Test
    @Config(qualifiers = "fr-rFR-h4000dp")
    fun frenchDecimalsBelowTwoAreSingular() = assertHeroesRead(
        "fr-FR",
        Spoken(DetailMetric.Distance, 0.4, "0,4 kilomètre"),
        Spoken(DetailMetric.Distance, 1.5, "1,5 kilomètre"),
        Spoken(DetailMetric.Distance, 2.0, "2,0 kilomètres"),
        Spoken(DetailMetric.Distance, 6.4, "6,4 kilomètres"),
    )

    @Test
    @Config(qualifiers = "pt-rBR-h4000dp")
    fun brazilianDecimalsBelowTwoAreSingularAndZeroIsPlural() = assertHeroesRead(
        "pt-BR",
        Spoken(DetailMetric.Distance, 1.5, "1,5 quilômetro"),
        Spoken(DetailMetric.Distance, 2.0, "2,0 quilômetros"),
        Spoken(DetailMetric.Distance, 0.0, "0,0 quilômetros"),
        Spoken(DetailMetric.Intensity, 0.0, "0 minutos"),
    )

    @Test
    @Config(qualifiers = "pt-rPT-h4000dp")
    fun europeanPortugueseDecimalsBelowTwoStayPlural() = assertHeroesRead(
        "pt-PT",
        Spoken(DetailMetric.Distance, 1.5, "1,5 quilómetros"),
        Spoken(DetailMetric.Distance, 6.4, "6,4 quilómetros"),
    )

    @Test
    @Config(qualifiers = "it-rIT-h4000dp")
    fun italianDecimalsBelowTwoArePlural() = assertHeroesRead(
        "it-IT",
        Spoken(DetailMetric.Hrv, 1.0, "1 millisecondo"),
        Spoken(DetailMetric.HeartRate, 52.0, "52 battiti al minuto"),
        Spoken(DetailMetric.Distance, 1.5, "1,5 chilometri"),
        Spoken(DetailMetric.Distance, 6.4, "6,4 chilometri"),
    )

    @Test
    @Config(qualifiers = "nl-rNL-h4000dp")
    fun dutchMeasuresStaySingular() = assertHeroesRead(
        "nl-NL",
        Spoken(DetailMetric.Hrv, 2.0, "2 milliseconden"),
        Spoken(DetailMetric.HeartRate, 52.0, "52 slagen per minuut"),
        Spoken(DetailMetric.Distance, 1.5, "1,5 kilometer"),
        Spoken(DetailMetric.Distance, 6.4, "6,4 kilometer"),
    )

    @Test
    @Config(qualifiers = "ko-rKR-h4000dp")
    fun koreanHasOneFormForEveryNumber() = assertHeroesRead(
        "ko-KR",
        Spoken(DetailMetric.Hrv, 1.0, "1밀리초"),
        Spoken(DetailMetric.HeartRate, 52.0, "분당 52회"),
        Spoken(DetailMetric.Distance, 6.4, "6.4킬로미터"),
        Spoken(DetailMetric.FitnessAge, 38.4, "38세"),
    )

    @Test
    @Config(qualifiers = "si-rLK-h4000dp")
    fun sinhalaUnitsStandBeforeTheirNumber() = assertHeroesRead(
        "si-LK",
        Spoken(DetailMetric.Hrv, 1.0, "මිලිතත්පර 1"),
        Spoken(DetailMetric.HeartRate, 52.0, "මිනිත්තුවට ස්පන්දන 52"),
        Spoken(DetailMetric.Distance, 6.4, "කිලෝමීටර 6.4"),
        Spoken(DetailMetric.FitnessAge, 38.4, "වසර 38"),
    )

    @Test
    @Config(qualifiers = "ta-rIN-h4000dp")
    fun tamilMeasuresKeepOneForm() = assertHeroesRead(
        "ta-IN",
        Spoken(DetailMetric.Hrv, 1.0, "1 மில்லிவிநாடி"),
        Spoken(DetailMetric.HeartRate, 52.0, "நிமிடத்துக்கு 52 துடிப்புகள்"),
        Spoken(DetailMetric.Distance, 6.4, "6.4 கிலோமீட்டர்"),
        Spoken(DetailMetric.FitnessAge, 38.4, "வயது 38"),
    )

    /** Without a sign, and the difference in the form it has after a number alone. */
    @Test
    @Config(qualifiers = "pl-rPL-h4000dp")
    fun polishSaysWhetherTheSleepNeedIsMoreOrLess() = assertCoachReads(
        "pl-PL",
        -61 to "mniej niż zwykła potrzeba (8 godzin), różnica: 1 godzina 1 minuta",
        22 to "więcej niż zwykła potrzeba (8 godzin), różnica: 22 minuty",
    )

    @Test
    @Config(qualifiers = "ru-rRU-h4000dp")
    fun russianSaysWhetherTheSleepNeedIsMoreOrLess() = assertCoachReads(
        "ru-RU",
        -61 to "меньше вашего базового уровня (8 часов), разница: 1 час 1 минута",
        22 to "больше вашего базового уровня (8 часов), разница: 22 минуты",
    )

    /** Shows the sleep coach for each difference in minutes and checks what it reads. */
    private fun assertCoachReads(tag: String, vararg texts: Pair<Int, String>) {
        AppLocale.load(FakeAppLanguage(system = listOf(tag)))
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    texts.forEach { (delta, _) -> SleepCoachCard(coach(480 + delta), today) }
                }
            }
        }
        texts.forEach { (_, text) ->
            compose.onNode(hasContentDescription(text, substring = true), useUnmergedTree = true)
                .assertExists()
        }
    }

    private fun coach(needMinutes: Int) = SleepCoach(
        night = CoachNight.Tonight,
        needMinutes = needMinutes,
        baselineMinutes = 480,
        bedtime = null,
        reasons = emptyList(),
        timing = null,
    )

    /** A [value] of [metric] and how its hero reads it. */
    private data class Spoken(val metric: DetailMetric, val value: Double, val text: String)

    /** Shows one hero per value in the language [tag] and checks that each reads its text. */
    private fun assertHeroesRead(tag: String, vararg values: Spoken) {
        AppLocale.load(FakeAppLanguage(system = listOf(tag)))
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column { values.forEach { HeroRow(state(it)) {} } }
            }
        }
        values.forEach {
            // The value stands between the metric's name and the next part, never inside a longer
            // number or word ("2 milisekundy" in "22 milisekundy").
            val found = compose.onAllNodes(
                hasContentDescription(", ${it.text}", substring = true),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().count { node -> reads(node.config.toString(), it.text) }
            assertEquals("$tag: ${it.text}", 1, found)
        }
    }

    /** Whether [description] has [text] as a whole part. */
    private fun reads(description: String, text: String): Boolean =
        Regex(", " + Regex.escape(text) + """(?!\p{L})""").containsMatchIn(description)

    private fun state(spoken: Spoken) = MetricDetailUiState(
        metric = spoken.metric,
        date = today,
        today = today,
        range = DetailRange.D30,
        history = HistoryData(primary = mapOf(today to spoken.value)),
        historyLoading = false,
    )
}
