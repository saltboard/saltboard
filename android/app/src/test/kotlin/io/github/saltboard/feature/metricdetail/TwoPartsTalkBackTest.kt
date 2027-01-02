// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.talkBackText
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The pages of the calories and the intensity minutes as shown and as TalkBack reads them: the
 * total of the day with both parts, each bar, and the legend with the numbers of the range.
 * Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class TwoPartsTalkBackTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-GB")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")
    private val yesterday = today.minusDays(1)

    private val calories = HistoryData(
        primary = mapOf(
            today to 1_337.0,
            yesterday to 2_120.0,
            today.minusDays(2) to 2_000.0,
            today.minusDays(3) to 1_900.0,
        ),
        firstPart = mapOf(today to 211.0, yesterday to 430.0, today.minusDays(2) to 410.0),
    )

    private val minutes = HistoryData(
        primary = mapOf(today to 28.0, yesterday to 180.0),
        firstPart = mapOf(today to 20.0, yesterday to 180.0),
    )

    private fun state(metric: DetailMetric, history: HistoryData, date: LocalDate = today) =
        MetricDetailUiState(
            metric = metric,
            date = date,
            today = today,
            range = DetailRange.D7,
            history = history,
            historyLoading = false,
        )

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        SaltboardTheme(darkTheme = false, dynamicColor = false) { Column { content() } }
    }

    private fun showCard(state: MetricDetailUiState) = show {
        val points = MetricDetailMath.series(
            state.metric,
            state.history,
            state.date,
            state.range,
            state.uncountedDay,
        )
        HistoryCard(state, points, hasValues = true, onRange = {}, onShowDay = {})
    }

    private fun assertRead(spoken: String) = compose.onNode(
        hasContentDescription(spoken),
        useUnmergedTree = true,
    ).fetchSemanticsNode().assertReadsOnly(spoken)

    private fun assertDrawn(text: String) =
        compose.onNodeWithText(text, useUnmergedTree = true).assertExists()

    @Test
    fun theRunningDayReadsAsTodaysCardDoes() {
        show { HeroRow(state(DetailMetric.Calories, calories)) {} }
        assertDrawn("1,337")
        assertDrawn("211 active · 1,126 resting")
        assertDrawn("today so far")
        assertRead("Calories so far, 1,337 kilocalories: 211 active, 1,126 resting")
    }

    @Test
    fun theActiveCaloriesAreNamedAndHaveNoParts() {
        val active = state(DetailMetric.Calories, calories, yesterday).inView(CaloriesView.Active)
        show { HeroRow(active) {} }
        val hero = compose.onNode(
            hasContentDescription("430 kilocalories", substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNode().talkBackText()
        assertTrue(hero, hero.startsWith("Calories, Active, 430 kilocalories"))
        compose.onAllNodesWithText("resting", substring = true, useUnmergedTree = true)
            .fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }

    @Test
    fun theMinutesSayWhichOnesCountDouble() {
        show { HeroRow(state(DetailMetric.Intensity, minutes)) {} }
        assertDrawn("20 moderate · 4 vigorous ×2")
        val hero = compose.onNode(
            hasContentDescription("vigorous", substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNode().talkBackText()
        val expected = "Intensity minutes, 28 minutes: 20 moderate, 4 vigorous, counted double"
        assertTrue(hero, hero.startsWith(expected))
    }

    /** Today, whose calories still grow, is in no average; a day without parts only in the bars. */
    @Test
    fun theLegendHasTheAveragesOfTheCalories() {
        showCard(state(DetailMetric.Calories, calories))
        assertDrawn("Daily average")
        assertDrawn("Active 420 kcal")
        assertDrawn("Resting 1,640 kcal")
        assertDrawn("Total only")
        assertRead(
            "Daily average, 2,060 kilocalories: 420 active, 1,640 resting. Total only",
        )
    }

    @Test
    fun theLegendHasTheSumsOfTheMinutes() {
        showCard(state(DetailMetric.Intensity, minutes))
        assertDrawn("In total")
        assertDrawn("Moderate 200 min")
        assertDrawn("Vigorous 4 min ×2")
        assertDrawn("Vigorous minutes count double")
        assertRead("In total, 208 intensity minutes: 200 moderate, 4 vigorous, counted double")
    }

    /** "Previous point" goes to the last bar first, then back day by day. */
    @Test
    fun eachBarReadsItsTotalAndItsParts() {
        showCard(state(DetailMetric.Calories, calories))
        fun day(date: LocalDate) = Format.date(date, DateSkeleton.WEEKDAY_DAY_MONTH_LONG)
        assertEquals(
            "${day(today)}, 1,337 kilocalories: 211 active, 1,126 resting",
            stepBack(),
        )
        assertEquals(
            "${day(yesterday)}, 2,120 kilocalories: 430 active, 1,690 resting",
            stepBack(),
        )
        stepBack()
        assertEquals(
            "${day(today.minusDays(3))}, 1,900 kilocalories, Total only",
            stepBack(),
        )
        assertEquals("${day(today.minusDays(4))}, no reading for this day", stepBack())
    }

    private fun stepBack(): String? {
        val chart = SemanticsMatcher("the chart") { node ->
            node.config.getOrNull(SemanticsActions.CustomActions).orEmpty()
                .any { it.label == PREVIOUS }
        }
        fun config() = compose.onNode(chart, useUnmergedTree = true).fetchSemanticsNode().config
        val action = config()[SemanticsActions.CustomActions].first { it.label == PREVIOUS }
        compose.runOnIdle { action.action() }
        compose.waitForIdle()
        return config().getOrNull(SemanticsProperties.StateDescription)
    }

    @Test
    fun theChoiceIsNamedAndChangesTheView() {
        var view by mutableStateOf(CaloriesView.All)
        show { CaloriesViewRow(view) { view = it } }
        compose.onNode(hasContentDescription("Calories, All"), useUnmergedTree = true)
            .assertExists()
        compose.onAllNodes(hasText("Active")).onFirst().performClick()
        compose.runOnIdle { assertEquals(CaloriesView.Active, view) }
    }

    private companion object {
        const val PREVIOUS = "Previous point"
    }
}
