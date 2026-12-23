// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.feature.trends.InsightsCard as TrendsInsightsCard
import io.github.saltboard.feature.trends.TrendInsight
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Regression test of #303: the icon of every kind of insight message, on Today and on Week/Month,
 * is drawn in the container's own content colour (at least 4.5:1), not in a trend colour, in light
 * and dark.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w400dp-h800dp-xxhdpi",
    application = android.app.Application::class,
)
class InsightIconInkRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun iconsTakeTheContainersInkInLight() = assertIcons(dark = false)

    @Test
    fun iconsTakeTheContainersInkInDark() = assertIcons(dark = true)

    private fun assertIcons(dark: Boolean) {
        var ink = Color.Unspecified
        var container = Color.Unspecified
        compose.setContent {
            SaltboardTheme(darkTheme = dark, dynamicColor = false) {
                ink = MaterialTheme.colorScheme.onSecondaryContainer
                container = MaterialTheme.colorScheme.secondaryContainer
                Column {
                    TODAY.forEach { insight ->
                        Box(Modifier.testTag(insight.severity.name)) {
                            InsightsCard(listOf(insight))
                        }
                    }
                    Box(Modifier.testTag(TRENDS)) {
                        TrendsInsightsCard(listOf(TrendInsight.IntensityGoalReached(160)))
                    }
                }
            }
        }
        compose.waitForIdle()
        val ratio = contrast(ink, container)
        assertTrue("$ratio:1", ratio >= 4.5)
        for (tag in TODAY.map { it.severity.name } + TRENDS) {
            val drawn = iconPixels(tag).count { it == ink.toArgb() }
            assertTrue("$tag: $drawn px in the container's ink", drawn > MIN_ICON_PIXELS)
        }
    }

    /** The pixels of the 20 dp icon at the start of the first message of the card [tag]. */
    private fun iconPixels(tag: String): List<Int> {
        val image = compose.onNodeWithTag(tag).captureToImage()
        val pixels = IntArray(image.width * image.height).also { image.readPixels(it) }
        val from = (SaltboardSpacing.cardPadding.value * compose.density.density).toInt()
        val until = from + (ICON_DP * compose.density.density).toInt()
        return (from until until).flatMap { y ->
            (from until until).map { x -> pixels[y * image.width + x] }
        }
    }

    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    private companion object {
        /** One message of each kind. */
        val TODAY = listOf(
            Insight(InsightRule.R3, InsightSeverity.Attention),
            Insight(InsightRule.R5, InsightSeverity.Positive),
            Insight(InsightRule.R6, InsightSeverity.Info, minutesToGo = 20),
        )
        const val TRENDS = "trends"
        const val ICON_DP = 20

        /** Well below the solid area of a 20 dp icon at xxhdpi (3,600 px), above stray pixels. */
        const val MIN_ICON_PIXELS = 500
    }
}
