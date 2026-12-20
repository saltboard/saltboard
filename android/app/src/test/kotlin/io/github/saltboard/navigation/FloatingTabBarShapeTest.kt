// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.CornerStyle
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The floating tab bar always has circular ends (#272, android/docs/design.md §2.3): with "Smooth
 * corners" on, the capsule, its shadow and clip, and the selection lens draw exactly as with the
 * setting off, expanded and minimised. Rendered at xxhdpi over black, where the milky capsule's
 * edge and the lens's edge show clearly, so a smooth outline (up to about 1 dp off the circular
 * one near the ends) would change many pixels.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [31],
    qualifiers = "w360dp-h640dp-xxhdpi",
    application = android.app.Application::class,
)
class FloatingTabBarShapeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theBarUsesCircularEnds() {
        assertSame(SaltboardCorners.Circular, FloatingTabBarDefaults.Corners)
    }

    @Test
    fun smoothCornersDrawTheBarAsCircularCornersDo() {
        compose.setContent {
            Column(Modifier.fillMaxSize().background(Color.Black)) {
                for (minimized in MINIMIZED) {
                    for (style in CornerStyle.entries) {
                        TaggedBar(minimized, style)
                    }
                }
            }
        }
        compose.waitForIdle()
        for (minimized in MINIMIZED) {
            val circular = pixels(tag(minimized, CornerStyle.Circular))
            val smooth = pixels(tag(minimized, CornerStyle.Smooth))
            assertTrue("no bar drawn (minimized $minimized)", circular.any { it != BLACK })
            assertEquals(circular.size, smooth.size)
            val differing = circular.indices.count { differs(circular[it], smooth[it]) }
            assertEquals("pixels changed by smooth corners (minimized $minimized)", 0, differing)
        }
    }

    /** The bar in its own clipped box, with corner [style], tagged for [pixels]. */
    @Composable
    private fun TaggedBar(minimized: Boolean, style: CornerStyle) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(BOX_HEIGHT)
                .clipToBounds()
                .testTag(tag(minimized, style)),
        ) {
            SaltboardTheme(darkTheme = false, dynamicColor = false, corners = style) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                    FloatingTabBar(
                        current = TopLevelDestination.entries.first(),
                        minimized = minimized,
                        onSelect = {},
                        onExpand = {},
                    )
                }
            }
        }
    }

    private fun tag(minimized: Boolean, style: CornerStyle) = "bar-$minimized-$style"

    /** The ARGB pixels of the node tagged [tag]. */
    private fun pixels(tag: String): IntArray {
        val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        val out = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(out, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return out
    }

    /** Whether [a] and [b] differ by more than [CHANNEL_TOLERANCE] in any colour channel. */
    private fun differs(a: Int, b: Int): Boolean =
        listOf(16, 8, 0).any { shift ->
            abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) > CHANNEL_TOLERANCE
        }

    private companion object {
        val MINIMIZED = listOf(false, true)

        /** Room for one bar with its gap below and part of its shadow above. */
        val BOX_HEIGHT = 120.dp

        /** Opaque black, the background. */
        const val BLACK = 0xFF000000.toInt()

        /** Largest per-channel difference (of 255) still counted as the same pixel. */
        const val CHANNEL_TOLERANCE = 8
    }
}
