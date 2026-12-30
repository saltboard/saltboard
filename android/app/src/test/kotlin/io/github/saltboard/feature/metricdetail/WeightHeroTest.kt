// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.components.AddWeighInHint
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.repository.WeighInSearch
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The Weight hero without a weigh-in on Robolectric (docs/ux-metric-detail.md "Weight"): what it
 * shows and TalkBack reads when the search found none or failed, Retry as its own button that runs
 * the search again, the "Add a weigh-in" hint only on today, and the loading placeholder, which
 * keeps the hero's height. Synthetic data only.
 */
@RunWith(RobolectricTestRunner::class)
// A phone-sized screen, so "Couldn't load weigh-ins" fits beside Retry on one line in English.
@Config(sdk = [35], qualifiers = "w411dp-h891dp", application = android.app.Application::class)
class WeightHeroTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-05")

    private var state by mutableStateOf(weightState(WeighInSearchState.Searching))
    private var retries = 0

    private fun string(id: Int, vararg args: Any): String =
        RuntimeEnvironment.getApplication().getString(id, *args)

    private val title get() = string(R.string.trends_weight_title)
    private val failed get() = string(R.string.weight_load_failed)
    private val none: String
        get() = RuntimeEnvironment.getApplication().resources.getQuantityString(
            R.plurals.weight_none_years,
            WeighInSearch.LOOK_BACK_YEARS,
            WeighInSearch.LOOK_BACK_YEARS,
        )

    private fun weightState(search: WeighInSearchState, date: LocalDate = today) =
        MetricDetailUiState(
            metric = DetailMetric.Weight,
            date = date,
            today = today,
            range = DetailRange.D30,
            historyLoading = false,
            weighInSearch = search,
        )

    /** The hero row and, as the screen lists it, the hint item under it. */
    private fun show(initial: MetricDetailUiState) {
        state = initial
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    Box(Modifier.testTag(HERO)) { HeroRow(state) { retries++ } }
                    if (showsAddWeighInHint(state)) AddWeighInHint(onClick = {})
                }
            }
        }
    }

    private fun heroHeight() =
        compose.onNodeWithTag(HERO, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.height

    @Test
    fun failedReadsAsOneNodeAndRetryIsItsOwnButton() {
        show(weightState(WeighInSearchState.Failed))
        compose.onNodeWithContentDescription("$title, $failed").assertExists()
        compose.onNodeWithText(string(R.string.action_retry))
            .assertHasClickAction()
            .performClick()
        assertEquals(1, retries)
        // A failure is never "none", and it offers no hint.
        compose.onNodeWithText(none, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText(string(R.string.weight_add_hint_button)).assertDoesNotExist()
    }

    @Test
    fun noneOnTodayReadsWithTheHeroAndShowsTheHint() {
        show(weightState(WeighInSearchState.None))
        compose.onNodeWithContentDescription("$title, $none").assertExists()
        compose.onNodeWithText(string(R.string.weight_add_hint_button)).assertExists()
        compose.onNodeWithText(string(R.string.action_retry)).assertDoesNotExist()
    }

    @Test
    fun noneOnAPastDayKeepsTheUsualGapAndNoHint() {
        show(weightState(WeighInSearchState.None, date = today.minusDays(40)))
        compose.onNodeWithText(none, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText(
            string(R.string.metric_gap_no_reading_day),
            useUnmergedTree = true,
        ).assertExists()
        compose.onNodeWithText(string(R.string.weight_add_hint_button)).assertDoesNotExist()
    }

    @Test
    fun theLoadingPlaceholderKeepsTheHeroHeight() {
        show(weightState(WeighInSearchState.Searching))
        // The placeholder stands in for the line: no reason is shown or read yet.
        compose.onNodeWithText(string(R.string.metric_gap_not_synced), useUnmergedTree = true)
            .assertDoesNotExist()
        compose.onNodeWithText(failed, useUnmergedTree = true).assertDoesNotExist()
        val loading = heroHeight()
        state = weightState(WeighInSearchState.Failed)
        compose.waitForIdle()
        assertEquals(loading, heroHeight(), 0.5f)
        state = weightState(WeighInSearchState.None)
        compose.waitForIdle()
        assertEquals(loading, heroHeight(), 0.5f)
    }

    private companion object {
        const val HERO = "hero"
    }
}
