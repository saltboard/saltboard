// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.model.ColorStyle
import org.junit.Assert.assertArrayEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The share image, which the Share screen also shows as its preview, is the same in both colour
 * styles: other people see it, and the style is about the reader's own eyes.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w1080dp-h1350dp-mdpi",
    application = android.app.Application::class,
)
class ShareColorStyleTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** A single activity has the colour of its sport, joined ones have those of the parts. */
    @Test
    fun bothStylesDrawTheSameImage() {
        val cases = listOf(ShareStyle.Sunset to 1, ShareStyle.Night to 1, ShareStyle.Sunset to 2)
        val models = cases.map { (style, parts) ->
            previewModel(
                SharePreviewRenderTest.PreviewCase(
                    PreviewSport.Wakesurf,
                    ShareFormat.Post,
                    ShareMapMode.Map,
                    style,
                    parts = parts,
                ),
            )
        }
        var model by mutableStateOf(models.first())
        var colorStyle by mutableStateOf(ColorStyle.Calm)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false, colorStyle = colorStyle) {
                ShareCard(model, Modifier.testTag(CARD))
            }
        }
        models.forEachIndexed { i, shown ->
            val (calm, vivid) = ColorStyle.entries.map { style ->
                compose.runOnIdle {
                    model = shown
                    colorStyle = style
                }
                compose.waitForIdle()
                pixels()
            }
            assertArrayEquals("${cases[i]}", vivid, calm)
        }
    }

    private fun pixels(): IntArray {
        val image = compose.onNodeWithTag(CARD).captureToImage()
        return IntArray(image.width * image.height).also { image.readPixels(it) }
    }

    private companion object {
        const val CARD = "share-card"
    }
}
