// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.textLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What Me and the VO2max detail share about the fitness estimates (docs/ux-fitness-metrics.md): a
 * change drawn with its arrow and read in words, and the button that says why VO2max is not
 * updating.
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

    /** With several lines of text the arrow stands at the first one, and it grows with the font. */
    @Test
    fun theArrowStandsAtTheFirstLine() {
        val text = "8 higher than your usual value of the last days (50)"
        val fonts = listOf(1f, 2f)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    fonts.forEach { font ->
                        val density = Density(LocalDensity.current.density, font)
                        CompositionLocalProvider(LocalDensity provides density) {
                            Box(
                                Modifier.width(220.dp).background(Color.White).testTag("$font"),
                            ) {
                                ChangeIndicator(ChangeDirection.Up, text, Color.Black)
                            }
                        }
                    }
                }
            }
        }
        val heights = fonts.map { font ->
            val box = compose.onNodeWithTag("$font")
            val words = compose
                .onNode(hasText(text) and hasAnyAncestor(hasTestTag("$font")), true)
                .fetchSemanticsNode()
            val at = words.positionInRoot - box.fetchSemanticsNode().positionInRoot
            val layout = words.textLayout()
            assertTrue("lines at $font", layout.lineCount > 1)
            val pixels = box.captureToImage().toPixelMap()
            val arrow = (0 until pixels.height).filter { y ->
                (0 until at.x.toInt()).any { x -> pixels[x, y].red < 0.5f }
            }
            val line = at.y + (layout.getLineTop(0) + layout.getLineBottom(0)) / 2
            val middle = (arrow.first() + arrow.last() + 1) / 2f
            val near = with(compose.density) { 2.dp.toPx() }
            assertEquals("the arrow's middle at $font", line, middle, near)
            arrow.last() - arrow.first()
        }
        assertTrue("the arrow's height $heights", heights[1] > heights[0] * 1.6)
    }
}
