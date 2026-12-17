// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The floating tab bar's shadow (#43, android/docs/translucent-bars.md "Shadow"): soft, visible
 * all around the capsule (above, at the sides and below), in the same place expanded and
 * minimised. Rendered over white in the light theme (1 px = 1 dp), where the old elevation shadow
 * disappeared.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "w360dp-h240dp-mdpi", application = android.app.Application::class)
class FloatingTabBarShadowTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theDarkThemeShadowIsStrongerAndBothSitSlightlyLow() {
        for (dark in listOf(false, true)) {
            val ambient = FloatingTabBarDefaults.ambientShadow(dark)
            val key = FloatingTabBarDefaults.keyShadow(dark)
            assertEquals(Color.Black, ambient.color)
            assertEquals(Color.Black, key.color)
            // Wide and soft; the offset is small next to the blur, so it shows above the capsule.
            assertTrue(ambient.radius >= 16.dp)
            assertTrue(ambient.offset.y > 0.dp && ambient.offset.y * 4 <= ambient.radius)
            assertEquals(0.dp, ambient.offset.x)
            assertTrue(key.radius < ambient.radius && key.offset.y < ambient.offset.y)
        }
        val light = FloatingTabBarDefaults.ambientShadow(dark = false).alpha
        val dark = FloatingTabBarDefaults.ambientShadow(dark = true).alpha
        // Clearly visible in light, yet low opacity; darker in dark, where black shows less.
        assertTrue(light in 0.12f..0.25f)
        assertTrue(dark > light && dark <= 0.5f)
        assertTrue(
            FloatingTabBarDefaults.keyShadow(dark = true).alpha >
                FloatingTabBarDefaults.keyShadow(dark = false).alpha,
        )
    }

    @Test
    fun theShadowIsVisibleAllAroundTheExpandedCapsule() {
        assertShadowAllAround(minimized = false)
    }

    @Test
    fun theMinimisedCapsuleKeepsTheShadow() {
        assertShadowAllAround(minimized = true)
    }

    private fun assertShadowAllAround(minimized: Boolean) {
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1f)) {
                SaltboardTheme(
                    darkTheme = false,
                    dynamicColor = false,
                    look = SaltboardLook.TranslucentBars,
                ) {
                    Box(Modifier.fillMaxSize().background(Color.White).testTag(ROOT)) {
                        FloatingTabBar(
                            current = TopLevelDestination.Today,
                            minimized = minimized,
                            onSelect = {},
                            onExpand = {},
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        val capsule = capsuleBounds()
        val image = compose.onNodeWithTag(ROOT).captureToImage().asAndroidBitmap()
        val probes = mapOf(
            "above" to (capsule.center.x to capsule.top - GAP),
            "start side" to (capsule.left - GAP to capsule.center.y),
            "end side" to (capsule.right + GAP to capsule.center.y),
            "below" to (capsule.center.x to capsule.bottom + GAP / 2),
        )
        probes.forEach { (where, point) ->
            val shade = 1f - luminance(image, point.first, point.second)
            assertTrue("no shadow $where the capsule ($shade, $capsule)", shade >= MIN_SHADE)
            assertTrue("shadow $where the capsule too dark ($shade)", shade <= MAX_SHADE)
        }
        // Far from the capsule the content is untouched.
        assertEquals(0f, 1f - luminance(image, capsule.center.x, capsule.top - FAR), 0.01f)
    }

    /** The capsule: the tabs' bounds plus the bar's inner padding. */
    private fun capsuleBounds(): Rect {
        val tabs = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
            .fetchSemanticsNodes()
            .map { it.boundsInRoot }
        val pad = FloatingTabBarDefaults.InnerPadding.value
        return Rect(
            left = tabs.minOf { it.left } - pad,
            top = tabs.minOf { it.top } - pad,
            right = tabs.maxOf { it.right } + pad,
            bottom = tabs.maxOf { it.bottom } + pad,
        )
    }

    /** Relative luminance-like brightness (0 black … 1 white) of the pixel at ([x], [y]). */
    private fun luminance(image: Bitmap, x: Float, y: Float): Float {
        val pixel = image.getPixel(
            x.toInt().coerceIn(0, image.width - 1),
            y.toInt().coerceIn(0, image.height - 1),
        )
        val r = (pixel shr 16 and 0xFF) / 255f
        val g = (pixel shr 8 and 0xFF) / 255f
        val b = (pixel and 0xFF) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private companion object {
        const val ROOT = "root"

        /** Distance from the capsule's edge where the shadow is probed, dp (= px). */
        const val GAP = 4f

        /** Distance above the capsule where no shadow may remain, dp (= px). */
        const val FAR = 80f

        /** Least darkening of white next to the capsule: visible. */
        const val MIN_SHADE = 0.02f

        /** Most darkening of white next to the capsule: soft, not a dark outline. */
        const val MAX_SHADE = 0.2f
    }
}
