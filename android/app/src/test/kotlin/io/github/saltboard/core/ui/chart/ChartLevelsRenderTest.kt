// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.art.contrastRatio
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The levels of a line chart (yearly medians) stay visible in the middle of hundreds of dots: they
 * are drawn over them, and the lighter dots keep 3:1 on the card. Light and dark.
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

    @Test
    fun levelsLieOverTheDotsInLight() = assertLevels(dark = false)

    @Test
    fun levelsLieOverTheDotsInDark() = assertLevels(dark = true)

    private fun assertLevels(dark: Boolean) {
        var level = Color.Unspecified
        var dot = Color.Unspecified
        var card = Color.Unspecified
        compose.setContent {
            SaltboardTheme(darkTheme = dark, dynamicColor = false) {
                level = MaterialTheme.colorScheme.onSurface
                dot = SaltboardTheme.colors.seriesSteps
                card = MaterialTheme.colorScheme.surfaceContainerLow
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
                    )
                }
            }
        }
        val image = compose.onNodeWithTag(CHART).captureToImage()
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        val longest = pixels.toList().chunked(image.width).maxOf { row ->
            row.count { it == level.toArgb() }
        }
        assertTrue("$longest of ${image.width}", longest > image.width * 0.8)
        val light = dot.copy(alpha = 0.8f).compositeOver(card).toArgb()
        assertTrue("dots", pixels.any { near(it, light) })
        assertTrue("dots on the card", contrastRatio(light, card.toArgb()) >= 3.0)
    }

    /** Equal up to the rounding of the blend. */
    private fun near(a: Int, b: Int) = listOf(16, 8, 0).all { shift ->
        abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) <= 2
    }

    private companion object {
        const val CHART = "chart"
        const val DOTS = 600
    }
}
