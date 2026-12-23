// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.art.MetricGlyph
import io.github.saltboard.core.ui.theme.SaltboardLightTopicColors
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The energy badge is a lying pill in its topic's accent, as wide as the badge but not as tall. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w360dp-h640dp-xxhdpi",
    application = android.app.Application::class,
)
class TopicBadgeRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theEnergyBadgeIsALyingPill() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Box(Modifier.testTag(TAG).background(Color.White)) {
                    TopicBadge(Topic.Energy, MetricGlyph.Stress)
                }
            }
        }
        val pixels = compose.onNodeWithTag(TAG).captureToImage().toPixelMap()
        val accent = SaltboardLightTopicColors.of(Topic.Energy).accent
        val middle = pixels.width / 2
        // 28 dp wide and 21 dp tall: the sides touch the badge's edge, 3.5 dp stay free above.
        assertEquals(accent, pixels[EDGE, middle])
        assertEquals(accent, pixels[pixels.width - 1 - EDGE, middle])
        assertEquals(Color.White, pixels[middle, EDGE])
        assertEquals(Color.White, pixels[middle, pixels.height - 1 - EDGE])
    }

    private companion object {
        const val TAG = "badge"

        /** Distance from the edge in px, past the smoothed border. */
        const val EDGE = 3
    }
}
