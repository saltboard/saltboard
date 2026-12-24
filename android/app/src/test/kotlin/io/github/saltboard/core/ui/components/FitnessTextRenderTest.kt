// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What Me and the VO2max detail share about the fitness estimates (docs/ux-fitness-metrics.md): a
 * change drawn with its arrow and read in words, and the button that says why VO2max is not updating.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp", application = android.app.Application::class)
class FitnessTextRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun string(id: Int): String = RuntimeEnvironment.getApplication().getString(id)

    @Test
    fun theInfoButtonSaysWhichActivitiesUpdateVo2Max() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) { Vo2StaleInfoButton() }
        }
        val why = compose.onNodeWithContentDescription(string(R.string.fitness_vo2_stale_why))
        why.assertHasClickAction()
        why.performClick()
        compose.onNodeWithText(string(R.string.fitness_vo2_info)).assertExists()
    }

    @Test
    fun aChangeIsWrittenBesideItsArrowAndReadInWords() {
        val up = Change(1.7, Direction.Up, Tone.Good)
        val down = Change(-1.7, Direction.Down, Tone.Attention)
        val texts = mutableListOf<String>()
        compose.setContent {
            texts += fitnessChangeText(up, DetailRange.D90)
            texts += fitnessChangeText(up, DetailRange.D90, spoken = true)
            texts += fitnessChangeText(down, DetailRange.D90, spoken = true)
        }
        compose.waitForIdle()
        assertEquals(
            listOf("1.7 in 90 days", "1.7 higher in 90 days", "1.7 lower in 90 days"),
            texts.take(3),
        )
    }
}
