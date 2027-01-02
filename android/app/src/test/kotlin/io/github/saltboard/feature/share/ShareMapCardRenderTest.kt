// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.map.BasemapColors
import io.github.saltboard.core.ui.map.MapStyles
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The map card of the share image at its real size while its map is missing ([MapCard]): the land
 * of the map with the track where it will be, without a credit, in the same place as the map.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w1080dp-h1350dp-mdpi",
    application = android.app.Application::class,
)
class ShareMapCardRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var height = 0

    private class Drawn(val credit: Int, val track: Int, val panel: Rect)

    /** The credit's surface at the bottom left and a point of the track, from a render of it. */
    private fun drawn(model: ShareCardModel): Drawn {
        val image = compose.onNodeWithTag(CARD).captureToImage().asAndroidBitmap()
        val (left, top) = model.format.frame.run { sidePx to topPx }
        val route = model.tracks.routes.single()
        val camera = checkNotNull(shareMapCamera(route, model.format.cardWidthPx, height))
        val (x, y) = camera.project(route[route.size / 4])
        return Drawn(
            credit = image.getPixel(left + CREDIT_LEFT_PX.toInt() - 4, top + height - 50),
            track = image.getPixel(left + x.toInt(), top + y.toInt()),
            panel = compose.onNodeWithTag(SHARE_PANEL_TAG).fetchSemanticsNode().boundsInRoot,
        )
    }

    private fun checkMissing(style: ShareStyle, land: Int) {
        val case = PreviewCase(PreviewSport.Run, ShareFormat.Post, ShareMapMode.Map, style)
        val card = previewModel(case).inFormat(ShareFormat.Post, ShareMap())
        var model by mutableStateOf(card)
        compose.setContent {
            SaltboardTheme(dynamicColor = false) {
                ShareCard(model, Modifier.testTag(CARD), onMapHeight = { height = it })
            }
        }
        compose.waitForIdle()
        val missing = drawn(card)
        assertEquals("no credit", land, missing.credit)
        assertNotEquals("the track", land, missing.track)

        fun map(cardHeight: Int) = ShareMap(
            standInMapImage(
                card.tracks.routes.single(),
                card.format.cardWidthPx,
                cardHeight,
                MAP,
            ),
        )
        compose.runOnIdle { model = card.withMap(map(height)) }
        compose.waitForIdle()
        val there = drawn(card)
        assertNotEquals("the credit", MAP, there.credit)
        assertNotEquals("the credit", land, there.credit)
        assertEquals("the track", missing.track, there.track)
        assertEquals("the text", missing.panel, there.panel)

        compose.runOnIdle { model = card.withMap(map(height - 40)) }
        compose.waitForIdle()
        assertEquals("the map of another height", land, drawn(card).credit)
    }

    @Test
    fun aMissingLightMap() = checkMissing(
        ShareStyle.Sunset,
        MapStyles.land(dark = false).toArgb(),
    )

    @Test
    fun aMissingDarkMap() = checkMissing(
        ShareStyle.Night,
        MapStyles.land(dark = true).toArgb(),
    )

    /** The colour of the frame is that of the style whose map follows. */
    @Test
    fun theLandIsThatOfTheMapStyles() {
        fun listed(colors: Map<String, Int>) = colors.getValue("land") or (0xFF shl 24)
        assertEquals(listed(BasemapColors.LIGHT), MapStyles.land(dark = false).toArgb())
        assertEquals(listed(BasemapColors.DARK), MapStyles.land(dark = true).toArgb())
    }

    private companion object {
        const val CARD = "share-card"
        const val MAP = 0xFF3366CC.toInt()
    }
}
