// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.contrastRatio
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The levels of a line chart (yearly medians) stay visible in the middle of hundreds of dots, which
 * keep 3:1 on the card, and a dot on or beside a level is seen whole. Light and dark, on the
 * neutral card of the detail and on the strong card of Me.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w400dp-h600dp-xhdpi",
    application = android.app.Application::class,
)
class ChartLevelsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The colours of a chart on its card. */
    private class Look(val dot: Color, val card: Color, val ink: ChartInk)

    @Composable
    private fun look(onMe: Boolean): Look {
        if (!onMe) {
            val card = SaltboardTheme.topics.neutral.container
            return Look(SaltboardTheme.colors.seriesSteps, card, chartInk())
        }
        val tone = SaltboardTheme.topics.fitnessHero
        return Look(tone.quietMark, tone.container, ChartInk.on(tone))
    }

    @Test
    fun levelsLieOverTheDotsInLight() = assertLevels(dark = false, onMe = false)

    @Test
    fun levelsLieOverTheDotsInDark() = assertLevels(dark = true, onMe = false)

    @Test
    fun levelsLieOverTheDotsOnMeInLight() = assertLevels(dark = false, onMe = true)

    @Test
    fun levelsLieOverTheDotsOnMeInDark() = assertLevels(dark = true, onMe = true)

    @Test
    fun aDotAtALevelIsWholeInLight() = assertWholeDots(dark = false, onMe = false)

    @Test
    fun aDotAtALevelIsWholeInDark() = assertWholeDots(dark = true, onMe = false)

    @Test
    fun aDotAtALevelIsWholeOnMeInLight() = assertWholeDots(dark = false, onMe = true)

    @Test
    fun aDotAtALevelIsWholeOnMeInDark() = assertWholeDots(dark = true, onMe = true)

    /** What a dot covers without the level stays a mark with it, and never turns into the card. */
    private fun assertWholeDots(dark: Boolean, onMe: Boolean) {
        var levels by mutableStateOf(emptyList<ChartLevel>())
        var dot = Color.Unspecified
        var card = Color.Unspecified
        compose.setContent {
            SaltboardTheme(darkTheme = dark, dynamicColor = false) {
                val look = look(onMe)
                dot = look.dot
                card = look.card
                Column(Modifier.width(360.dp).background(card)) {
                    SaltboardLineChart(
                        x = (0 until FEW_DOTS).map { it.toDouble() },
                        // From below the level to above it, in steps smaller than a dot.
                        y = (0 until FEW_DOTS).map { 45.0 + (it - FEW_DOTS / 2) * 0.02 },
                        modifier = Modifier.testTag(CHART),
                        color = dot,
                        showPoints = true,
                        gapThreshold = 0.0,
                        yTicks = listOf(43.0, 45.0, 47.0),
                        levels = levels,
                        ink = look.ink,
                    )
                }
            }
        }
        val alone = pixels()
        levels = listOf(ChartLevel(0.0..FEW_DOTS - 1.0, 45.0))
        compose.waitForIdle()
        val crossed = pixels()
        val dots = alone.indices.filter { alone[it] == dot.toArgb() }
        assertTrue("dots", dots.size > FEW_DOTS * 10)
        val lost = dots.count { crossed[it] == card.toArgb() }
        assertEquals("pixels cut from the dots", 0, lost)
        assertTrue("no level", alone.indices.any { alone[it] != crossed[it] })
    }

    private fun pixels(): IntArray {
        val image = compose.onNodeWithTag(CHART).captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    private fun assertLevels(dark: Boolean, onMe: Boolean) {
        var level = Color.Unspecified
        var dot = Color.Unspecified
        var card = Color.Unspecified
        compose.setContent {
            SaltboardTheme(darkTheme = dark, dynamicColor = false) {
                val look = look(onMe)
                level = look.ink.level
                dot = look.dot
                card = look.card
                Column(Modifier.width(360.dp).background(card)) {
                    SaltboardLineChart(
                        x = (0 until DOTS).map { it.toDouble() },
                        // A solid band of dots around the level.
                        y = (0 until DOTS).map { 45.0 + (it % 7 - 3) * 0.1 },
                        modifier = Modifier.testTag(CHART),
                        color = dot,
                        showPoints = true,
                        gapThreshold = 0.0,
                        levels = listOf(ChartLevel(0.0..DOTS - 1.0, 45.0)),
                        ink = look.ink,
                    )
                }
            }
        }
        val image = compose.onNodeWithTag(CHART).captureToImage()
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        // Also where a dot shows through it, a level looks more like itself than like the dot.
        val longest = pixels.toList().chunked(image.width).maxOf { row ->
            row.count { apart(it, level.toArgb()) < apart(it, dot.toArgb()) && it != card.toArgb() }
        }
        assertTrue("$longest of ${image.width}", longest > image.width * 0.8)
        val light = dot.copy(alpha = 0.8f).compositeOver(card).toArgb()
        assertTrue("dots", pixels.any { near(it, light) })
        assertTrue("dots on the card", contrastRatio(light, card.toArgb()) >= 3.0)
    }

    /** How far two colours are from each other, over their three channels. */
    private fun apart(a: Int, b: Int): Int =
        listOf(16, 8, 0).sumOf { abs((a shr it and 0xFF) - (b shr it and 0xFF)) }

    /** Equal up to the rounding of the blend. */
    private fun near(a: Int, b: Int) = listOf(16, 8, 0).all { shift ->
        abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) <= 2
    }

    private companion object {
        const val CHART = "chart"
        const val DOTS = 600

        /** So few that they keep their full size and colour. */
        const val FEW_DOTS = 21
    }
}
