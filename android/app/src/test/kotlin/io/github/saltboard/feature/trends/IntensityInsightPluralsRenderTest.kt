// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The "minutes to go" insight of a week agrees with its number (#58,
 * docs/ux-i18n.md §4): "1 intensity minute" in English, and Polish picks its one, few or many
 * form.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class IntensityInsightPluralsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Shows the insight with [minutesToGo] and checks that it reads [expected]. */
    private fun assertReads(minutesToGo: Int, expected: String) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                InsightsCard(listOf(TrendInsight.IntensityToGo(minutesToGo)))
            }
        }
        compose.onAllNodes(hasText(expected), useUnmergedTree = true).assertCountEquals(1)
    }

    @Test
    fun oneMinuteReadsInTheSingular() {
        assertReads(1, "1 intensity minute to go to reach 150 this week.")
    }

    @Test
    fun severalMinutesReadInThePlural() {
        assertReads(25, "25 intensity minutes to go to reach 150 this week.")
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishOneMinute() {
        assertReads(1, "Jeszcze 1 minuta intensywności do 150 w tym tygodniu.")
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishFewMinutes() {
        assertReads(23, "Jeszcze 23 minuty intensywności do 150 w tym tygodniu.")
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishManyMinutes() {
        assertReads(15, "Jeszcze 15 minut intensywności do 150 w tym tygodniu.")
    }
}
