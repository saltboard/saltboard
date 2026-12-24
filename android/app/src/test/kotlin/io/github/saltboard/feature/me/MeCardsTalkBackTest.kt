// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What TalkBack reads on Me and in the list of all metrics: one stop a card, in words, once. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class MeCardsTalkBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<Pair<DetailMetric, DetailRange>>()
    private val open: (DetailMetric, DetailRange) -> Unit = { metric, range ->
        opened += metric to range
    }

    /** Shows [content] and returns its tap targets, top to bottom. */
    private fun show(content: @Composable () -> Unit): List<SemanticsNode> {
        compose.setContent {
            CompositionLocalProvider(
                LocalAppClock provides FakeClock(MeSamples.today),
            ) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) { content() }
            }
        }
        return compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
    }

    private fun SemanticsNode.click() {
        val action = config.getOrNull(SemanticsActions.OnClick)?.action
        compose.runOnUiThread { checkNotNull(action).invoke() }
    }

    @Test
    fun theStrongCardIsReadInWordsBeforeItsButton() {
        val (card, button) = show { Vo2Card(MeSamples.sixYears, MeSamples.today, open) }
        val spoken = card.talkBackText()
        listOf(
            "VO2max, running",
            "48 millilitres per kilogram per minute",
            "fitness estimate, December 21",
            "1.2 higher vs the 90 days before",
            "Typical value of the last 90 days 47.4, before 46.2",
            "3.7 higher from 2022 to 2026",
            "Typical value per year: 2022, 44.3",
        ).forEach { assertEquals("$it: $spoken", 1, spoken.split(it).size - 1) }
        assertEquals("only the button's own text", listOf("Show earlier"), card.exposedTexts())
        card.click()
        button.click()
        assertEquals(List(2) { DetailMetric.Vo2Max to DetailRange.All }, opened)
    }

    @Test
    fun anOldEstimateIsReadWithItsDay() {
        val card = show { Vo2Card(MeSamples.stale, MeSamples.today, open) }.single()
        val spoken = card.talkBackText()
        assertTrue(spoken, spoken.startsWith("VO2max, cycling"))
        assertTrue(spoken, "No new estimate since September 28, 2025" in spoken)
        card.click()
        assertEquals(listOf(DetailMetric.Vo2Max to DetailRange.D90), opened)
    }

    @Test
    fun theTilesAreReadWithTheirDays() {
        val model = MeModel(
            fitnessAge = Section.Shown(FitnessAgeTile(age = 35, actualAge = 41, achievable = 32)),
            restingHr = Section.Shown(MeSamples.average(52.0, 51.0)),
            sleep = Section.Hidden,
        )
        val tiles = show {
            LazyColumn { tiles(model, MeActions(open, allMetrics = {}, refresh = {})) }
        }
        val (age, hr) = tiles.map { it.talkBackText() }
        listOf("Fitness age", "35", "41", "32").forEach { assertTrue("$it: $age", it in age) }
        listOf(
            "Resting heart rate, 52 beats per minute",
            "average of 28 days",
            "from 52 on November 23 to 51 on December 20",
        ).forEach { assertTrue("$it: $hr", it in hr) }
        tiles.forEach { it.click() }
        assertEquals(
            listOf(DetailMetric.FitnessAge, DetailMetric.HeartRate),
            opened.map {
                it.first
            },
        )
    }

    @Test
    fun theStepsOfTheFirstWeeksAreReadOnce() {
        val card = show { StepsHeroCard(MeSamples.average(6_421.0), open) }.single()
        assertEquals("Steps, 6,421 a day, average of 28 full days", card.talkBackText())
        card.click()
        assertEquals(listOf(DetailMetric.Steps to DetailRange.D30), opened)
    }

    @Test
    fun theWeightIsReadWithItsDay() {
        val weight = WeightModel(78.3, 18.2, LocalDate.of(2026, 11, 30), outOfDate = false)
        val row = show { WeightRow(weight, MeSamples.today, onOpen = {}) }.single()
        assertEquals(
            "Weight, 78.3 kilograms, Last weigh-in November 30, Body fat 18.2%",
            row.talkBackText(),
        )
    }

    /** Every metric opens its own detail, and reads its latest value in words where there is one. */
    @Test
    fun everyMetricIsOneRowThatOpensItsDetail() {
        val yesterday = MeSamples.today.minusDays(1)
        val state = AllMetricsUiState(
            MeSamples.today,
            mapOf(
                DetailMetric.HeartRate to MetricReading(52.0, yesterday),
                DetailMetric.Vo2Max to MetricReading(48.0, LocalDate.of(2025, 9, 28)),
            ),
        )
        val rows = show {
            Column {
                AllMetrics.groups(showWeight = true).forEach { (topic, inTopic) ->
                    TopicCard(topic, inTopic, state) { opened += it to DetailRange.D30 }
                }
            }
        }
        rows.forEach { it.click() }
        val metrics = opened.map { it.first }
        assertEquals(DetailMetric.entries.toSet(), metrics.toSet())
        assertEquals(DetailMetric.entries.size, rows.size)
        val spoken = rows.map { it.talkBackText() }
        assertEquals(
            "Heart rate, 52 beats per minute, Resting heart rate, Yesterday",
            spoken[metrics.indexOf(DetailMetric.HeartRate)],
        )
        assertEquals(
            "VO2max, 48 millilitres per kilogram per minute, September 28, 2025",
            spoken[metrics.indexOf(DetailMetric.Vo2Max)],
        )
    }
}
