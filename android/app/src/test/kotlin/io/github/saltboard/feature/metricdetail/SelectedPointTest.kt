// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.LocaleRule
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The selected point of the History chart, on each kind of page: its text and "Show day" stand
 * between the chart and the numbers, open the day of the point, and go when the chart changes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class SelectedPointTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-GB")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")
    private val first = LocalDate.parse("2026-11-06")
    private val opened = mutableListOf<LocalDate>()
    private var shown by mutableStateOf(state(DetailMetric.HeartRate))

    /** A value on every day of 30, the first of them on [first]. */
    private fun state(metric: DetailMetric): MetricDetailUiState {
        val days = (0L..29L).map { first.plusDays(it) }
        val low = if (metric == DetailMetric.BodyBattery) 20.0 else 45.0
        return MetricDetailUiState(
            metric = metric,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = HistoryData(
                primary = days.associateWith { 52.0 },
                secondary = days.associateWith { low },
            ),
            historyLoading = false,
        )
    }

    @Test
    fun aPointOpensItsDayOnEveryKindOfPage() {
        show()
        for (metric in listOf(
            DetailMetric.HeartRate,
            DetailMetric.Steps,
            DetailMetric.Sleep,
            DetailMetric.BodyBattery,
            DetailMetric.Weight,
            DetailMetric.Vo2Max,
            DetailMetric.FitnessAge,
        )) {
            shown = state(metric)
            compose.waitForIdle()
            assertEquals("$metric", 0, texts().count { it == SHOW_DAY })
            step(NEXT)

            val texts = texts()
            val button = texts.indexOf(SHOW_DAY)
            assertTrue("$metric: $texts", button > 0 && "6 Nov" in texts[button - 1])
            // The numbers of the range stand under it; fitness age has none.
            val numbers = texts.indexOfFirst { it.startsWith("Min") || it.startsWith("Lowest") }
            assertTrue("$metric: $texts", (numbers < 0) == (metric == DetailMetric.FitnessAge))
            assertTrue("$metric: $texts", numbers < 0 || button < numbers)

            compose.onNodeWithText(SHOW_DAY).performClick()
            assertEquals("$metric", listOf(first), opened)
            opened.clear()
        }
    }

    @Test
    fun theShownDayHasNoButton() {
        show()
        step(PREVIOUS)
        val texts = texts()
        assertTrue("$texts", texts.any { "5 Dec" in it && "52" in it })
        assertEquals(0, texts.count { it == SHOW_DAY })
    }

    /** A refresh keeps the point; another range or sport has other points. */
    @Test
    fun aPointGoesWithItsChart() {
        show()
        step(NEXT)
        shown = shown.copy(historyLoading = true)
        compose.waitForIdle()
        assertEquals("a refresh keeps it", 1, texts().count { it == SHOW_DAY })
        shown = shown.copy(range = DetailRange.D90)
        compose.waitForIdle()
        assertEquals("another range", 0, texts().count { it == SHOW_DAY })

        shown = state(DetailMetric.Vo2Max)
        compose.waitForIdle()
        step(NEXT)
        assertEquals(1, texts().count { it == SHOW_DAY })
        shown = shown.copy(vo2Choice = Vo2Sport.Cycling)
        compose.waitForIdle()
        assertEquals("another sport", 0, texts().count { it == SHOW_DAY })
    }

    private fun show() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.testTag(CARD)) { key(shown.metric) { HistoryOf(shown) } }
            }
        }
    }

    /** The card as the page of the metric draws it. */
    @Composable
    private fun HistoryOf(state: MetricDetailUiState) {
        val open: (LocalDate) -> Unit = { opened += it }
        when (state.metric) {
            DetailMetric.Vo2Max, DetailMetric.FitnessAge ->
                FitnessHistoryCard(state, {}, {}, onShowDay = open, onShowEarlier = {})

            DetailMetric.Weight ->
                WeightHistoryCard(state, CompositionMetric.Weight, {}, {}, onShowDay = open)

            DetailMetric.BodyBattery ->
                BodyBatteryHistoryCard(state, BodyBatteryView.DailyRange, {}, {}, onShowDay = open)

            else -> {
                val points =
                    MetricDetailMath.series(state.metric, state.history, state.date, state.range)
                HistoryCard(state, points, hasValues = true, onRange = {}, onShowDay = open)
            }
        }
    }

    /** Moves the marker of the chart by its TalkBack action [label], as a finger does. */
    private fun step(label: String) {
        // Sleep has a second chart under it, of the scores.
        val chart = compose.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions),
        ).onFirst().fetchSemanticsNode()
        val action = chart.config[SemanticsActions.CustomActions].single { it.label == label }
        compose.runOnUiThread { action.action() }
        compose.waitForIdle()
    }

    /** What the card says, in order. */
    private fun texts(): List<String> =
        compose.onNodeWithTag(CARD, useUnmergedTree = true).fetchSemanticsNode().said()

    private fun SemanticsNode.said(): List<String> {
        val description = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
        val text = config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        val under = if (config.isClearingSemantics) emptyList() else children.flatMap { it.said() }
        return listOfNotNull(description ?: text) + under
    }

    private companion object {
        const val CARD = "card"
        const val SHOW_DAY = "Show day"
        const val NEXT = "Next point"
        const val PREVIOUS = "Previous point"
    }
}
