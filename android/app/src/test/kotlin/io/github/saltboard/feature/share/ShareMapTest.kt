// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.core.ui.map.LocalMapEngine
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** When the Share screen takes a new map ([rememberShareMap]), with the stand-in for MapLibre. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ShareMapTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val content = previewModel(
        PreviewCase(
            PreviewSport.entries.first(),
            ShareFormat.Story,
            mapMode = ShareMapMode.None,
            style = ShareStyle.Day,
        ),
    ).content

    private var options by mutableStateOf(ShareOptions(style = ShareStyle.Day))
    private var height by mutableStateOf<Int?>(null)
    private var map = ShareMap()

    private fun show() = compose.setContent {
        CompositionLocalProvider(LocalMapEngine provides MapEngine.StandIn) {
            SaltboardTheme(dynamicColor = false) {
                val card = shareCardModel(
                    content,
                    ShareUiState(options = options),
                    shownTracks(content, options.hideEnds),
                    darkTheme = false,
                    surfArt = true,
                )
                map = rememberShareMap(card, height)
            }
        }
    }

    private fun image(): ShareMapImage = compose.runOnIdle { checkNotNull(map.image) }

    @Test
    fun theMapIsTakenAtTheHeightOfItsCard() {
        show()
        compose.runOnIdle { assertEquals("before the first layout", ShareMap(), map) }
        height = HEIGHT_PX
        assertEquals(ShareFormat.Story.cardWidthPx, image().bitmap.width)
        options = options.copy(mapMode = ShareMapMode.None)
        compose.runOnIdle { assertEquals("without a map", ShareMap(), map) }
    }

    @Test
    fun onlyAnotherMapStyleOrRouteTakesANewOne() {
        height = HEIGHT_PX
        show()
        val day = image()
        options = options.copy(style = ShareStyle.Sunset)
        assertSame("the same light map", day, image())
        options = options.copy(style = ShareStyle.Night)
        val night = image()
        assertNotSame("the dark map", day, night)
        options = options.copy(hideEnds = false)
        val whole = image()
        assertNotSame("another route", night, whole)
        options = options.copy(showName = true)
        assertSame("the same route", whole, image())
    }

    private companion object {
        const val HEIGHT_PX = 440
    }
}
