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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The baseline band (android/docs/design.md §5) on the line and column charts of the metric
 * detail, in light and dark: the band shows in `surfaceContainerHighest`, the latest point in
 * `primary` (line chart), and TalkBack hears the usual range.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w400dp-h1200dp-mdpi",
    application = android.app.Application::class,
)
class BaselineBandRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun bandAndLatestDotInLight() = assertBand(dark = false)

    @Test
    fun bandAndLatestDotInDark() = assertBand(dark = true)

    private fun assertBand(dark: Boolean) {
        var band = Color.Unspecified
        var dot = Color.Unspecified
        compose.setContent {
            SaltboardTheme(darkTheme = dark, dynamicColor = false) {
                band = MaterialTheme.colorScheme.surfaceContainerHighest
                dot = MaterialTheme.colorScheme.primary
                val card = MaterialTheme.colorScheme.surfaceContainerLow
                Column(Modifier.width(360.dp).background(card)) {
                    SaltboardLineChart(
                        x = (0..9).map { it.toDouble() },
                        y = listOf(52.0, 53.0, 51.0, 54.0, 55.0, 53.0, 52.0, 56.0, 58.0, 57.0),
                        modifier = Modifier.testTag(LINE),
                        band = 50.0..56.0,
                        contentDescription = describeUsualRange("Resting HR", "50", "56 bpm"),
                    )
                    SaltboardColumnChart(
                        values = listOf(7.0, 7.5, 6.5, 8.0, 7.2),
                        modifier = Modifier.testTag(COLUMNS),
                        band = 6.8..7.4,
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("Usual range 50 to 56 bpm.", substring = true)
            .assertExists()
        val line = pixels(LINE)
        assertTrue("band behind the line", line.count { it == band.toArgb() } > MIN_BAND_PIXELS)
        assertTrue("latest dot", line.any { it == dot.toArgb() })
        val columns = pixels(COLUMNS)
        assertTrue("band behind the bars", columns.count { it == band.toArgb() } > MIN_BAND_PIXELS)
    }

    private fun pixels(tag: String): IntArray {
        val image = compose.onNodeWithTag(tag).captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    private companion object {
        const val LINE = "line"
        const val COLUMNS = "columns"

        /** Well below the band's area on a 360 dp chart, well above stray antialiased pixels. */
        const val MIN_BAND_PIXELS = 500
    }
}
