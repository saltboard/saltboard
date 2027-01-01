// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import android.graphics.Bitmap
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.wholeBounds
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [TranslucentBottomBarContainer] over a page of one colour: the same material as the top bar with
 * translucent bars, `surfaceContainer` without, down to the window's end behind the navigation bar.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w360dp-h640dp-xhdpi",
    application = android.app.Application::class,
)
class TranslucentBottomBarRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var look by mutableStateOf(SaltboardLook.TranslucentBars)
    private var quality by mutableStateOf(TranslucentQuality.Blur)
    private var surface = 0
    private var surfaceContainer = 0
    private var taps = 0
    private lateinit var view: View

    private fun show(dark: Boolean = false) = compose.setContent {
        view = LocalView.current
        SaltboardTheme(dark, dynamicColor = false, look = look) {
            surface = MaterialTheme.colorScheme.surface.toArgb()
            surfaceContainer = MaterialTheme.colorScheme.surfaceContainer.toArgb()
            CompositionLocalProvider(
                LocalTranslucentBackdrop provides remember { TranslucentBackdrop() },
                LocalTranslucentQuality provides quality,
            ) {
                Scaffold(
                    topBar = {
                        TranslucentTopBarContainer { Box(Modifier.fillMaxWidth().height(80.dp)) }
                    },
                    bottomBar = {
                        TranslucentBottomBarContainer { Box(Modifier.testTag(ACTION).size(48.dp)) }
                    },
                ) { padding ->
                    SaltboardScreenContent(padding) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color(0xFFB04060))
                                .clickable { taps++ },
                        )
                    }
                }
            }
        }
    }

    @Test
    fun theBandIsTheMaterialOfTheTopBarInLight() = checkMaterial(dark = false)

    @Test
    fun theBandIsTheMaterialOfTheTopBarInDark() = checkMaterial(dark = true)

    private fun checkMaterial(dark: Boolean) {
        show(dark)
        for (step in TranslucentQuality.entries) {
            quality = step
            val image = capture()
            val middle = image.width / 2
            // The first row of the bar, and the last one of the window: no edge and no shadow.
            val band = listOf(
                image.getPixel(middle, barTop()),
                image.getPixel(middle, image.height - 1),
            )
            val topBar = image.getPixel(middle, 0)
            assertEquals("$step", listOf(hex(topBar), hex(topBar)), band.map(::hex))
            assertEquals("$step", step == TranslucentQuality.Opaque, topBar == surface)
        }
        look = SaltboardLook.Expressive
        assertEquals(hex(surfaceContainer), hex(capture().getPixel(0, barTop())))
    }

    /** What lies under the band cannot be tapped through it. */
    @Test
    fun theBandTakesTheTouchesBesideItsContent() {
        show()
        for (shown in SaltboardLook.entries) {
            look = shown
            taps = 0
            compose.waitForIdle()
            val top = barTop()
            compose.onRoot().performTouchInput { tap(Offset(10f, top + 10f)) }
            compose.waitForIdle()
            assertEquals("$shown, on the bar", 0, taps)
            compose.onRoot().performTouchInput { tap(Offset(10f, top - 10f)) }
            compose.waitForIdle()
            assertEquals("$shown, on the page", 1, taps)
        }
    }

    private fun TouchInjectionScope.tap(at: Offset) {
        down(at)
        up()
    }

    @Test
    fun theContentStaysAboveTheNavigationBar() {
        show()
        for (shown in SaltboardLook.entries) {
            look = shown
            cover(bottom = 0)
            val before = action().bottom
            cover(bottom = NAVIGATION_BAR)
            assertEquals("$shown", before - NAVIGATION_BAR, action().bottom, 0.5f)
            val image = capture()
            val end = image.getPixel(image.width / 2, image.height - 1)
            assertEquals("$shown", hex(image.getPixel(image.width / 2, barTop())), hex(end))
        }
    }

    /** Lets the system's navigation bar cover [bottom] px. */
    private fun cover(bottom: Int) {
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
            .build()
        compose.runOnIdle { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        compose.waitForIdle()
    }

    private fun action() = compose.onNodeWithTag(ACTION).fetchSemanticsNode().wholeBounds

    /** The first row (px) of the bar, whose content stands 16 dp under it. */
    private fun barTop(): Int = (action().top - 16 * compose.density.density).toInt()

    private fun capture(): Bitmap {
        compose.waitForIdle()
        return compose.onRoot().captureToImage().asAndroidBitmap()
    }

    private fun hex(argb: Int) = "%06X".format(argb and 0xFFFFFF)

    private companion object {
        const val ACTION = "action"

        /** 48 dp, three buttons. */
        const val NAVIGATION_BAR = 96
    }
}
