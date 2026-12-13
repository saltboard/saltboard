// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.feature.trends.InsightsCard as TrendsInsightsCard
import io.github.saltboard.feature.trends.TrendInsight
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The "minutes to go" insight on Today and in Trends agrees with its number (#58,
 * docs/ux-i18n.md §4): "1 intensity minute" in English, and Polish picks its one, few or many
 * form.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class IntensityInsightPluralsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Shows the insight with [minutesToGo] on both cards and checks each reads [expected]. */
    private fun assertBothCardsRead(minutesToGo: Int, expected: String) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    InsightsCard(
                        listOf(Insight(InsightRule.R6, InsightSeverity.Info, minutesToGo)),
                    )
                    TrendsInsightsCard(listOf(TrendInsight.IntensityToGo(minutesToGo)))
                }
            }
        }
        compose.onAllNodes(hasText(expected), useUnmergedTree = true).assertCountEquals(2)
    }

    @Test
    fun oneMinuteReadsInTheSingular() {
        assertBothCardsRead(1, "1 intensity minute to go to reach 150 this week.")
    }

    @Test
    fun severalMinutesReadInThePlural() {
        assertBothCardsRead(25, "25 intensity minutes to go to reach 150 this week.")
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishOneMinute() {
        assertBothCardsRead(1, "Jeszcze 1 minuta intensywności do 150 w tym tygodniu.")
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishFewMinutes() {
        assertBothCardsRead(23, "Jeszcze 23 minuty intensywności do 150 w tym tygodniu.")
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishManyMinutes() {
        assertBothCardsRead(15, "Jeszcze 15 minut intensywności do 150 w tym tygodniu.")
    }
}
