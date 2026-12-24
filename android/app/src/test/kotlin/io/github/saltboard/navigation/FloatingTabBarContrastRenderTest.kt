// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.translucent.LocalTranslucentBackdrop
import io.github.saltboard.core.ui.translucent.LocalTranslucentQuality
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.TranslucentBackdrop
import io.github.saltboard.core.ui.translucent.TranslucentMaterial
import io.github.saltboard.core.ui.translucent.TranslucentQuality
import io.github.saltboard.testing.wholeBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The floating tab bar as it is drawn, over the hardest content: a card's edge behind the middle of
 * the bar, black over white, which a scrolled page can stop at. The pill is opaque `primary`, the
 * bar around it is 3:1 from it at every height, and the edge line is there.
 * TranslucentMaterialTest checks the colours for every content.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w360dp-h640dp-xxhdpi",
    application = android.app.Application::class,
)
class FloatingTabBarContrastRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun lightWithBlur() = check(dark = false, TranslucentQuality.Blur)

    @Test
    fun darkWithBlur() = check(dark = true, TranslucentQuality.Blur)

    @Test
    fun lightFrosted() = check(dark = false, TranslucentQuality.Frosted)

    @Test
    fun darkFrosted() = check(dark = true, TranslucentQuality.Frosted)

    @Test
    fun lightWithWallpaperColours() =
        check(dark = false, TranslucentQuality.Blur, dynamicColor = true)

    @Test
    fun darkWithWallpaperColours() =
        check(dark = true, TranslucentQuality.Blur, dynamicColor = true)

    private fun check(dark: Boolean, quality: TranslucentQuality, dynamicColor: Boolean = false) {
        var primary = 0
        compose.setContent {
            SaltboardTheme(dark, dynamicColor, look = SaltboardLook.TranslucentBars) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
                CompositionLocalProvider(
                    LocalTranslucentBackdrop provides remember { TranslucentBackdrop() },
                    LocalTranslucentQuality provides quality,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        SaltboardScreenContent(PaddingValues()) { CardEdge() }
                        FloatingTabBar(
                            current = TopLevelDestination.entries.first(),
                            layout = rememberFloatingTabBarLayout(),
                            onSelect = {},
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        val dp = compose.density.density
        val first = compose.onAllNodes(TabLabelChecks.IS_TAB).fetchSemanticsNodes().first()
            .wholeBounds
        val middle = first.center.y
        // Just inside the pill's start, and in the gap between the pill and the bar's edge.
        val pill = image.at(first.left + 3 * dp, middle)
        assertEquals("the pill is opaque", hex(primary), hex(pill))
        for (y in listOf(middle - 6 * dp, middle, middle + 6 * dp)) {
            val bar = image.at(first.left - 2 * dp, y)
            val ratio = TranslucentMaterial.contrast(pill, bar)
            assertTrue("pill ${hex(pill)} on ${hex(bar)}: $ratio", ratio >= 3.0)
        }
        // The top edge, over the middle of a tab, and the bar just under it.
        val top = first.top - FloatingTabBarDefaults.InnerPadding.value * dp
        val edge = image.at(first.center.x, top + dp / 2)
        val under = image.at(first.center.x, top + 2.5f * dp)
        val above = image.at(first.center.x, top - 2 * dp)
        val seen = maxOf(
            TranslucentMaterial.contrast(edge, under),
            TranslucentMaterial.contrast(edge, above),
        )
        assertTrue("edge ${hex(edge)}, ${hex(under)}, ${hex(above)}: $seen", seen >= 3.0)
    }

    /** Black above, white below, meeting behind the middle of the bar. */
    @Composable
    private fun CardEdge() = Column(Modifier.fillMaxSize()) {
        val below = FloatingTabBarDefaults.MinHeight / 2 + FloatingTabBarDefaults.BottomGap
        Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black))
        Box(Modifier.fillMaxWidth().height(below).background(Color.White))
    }

    private fun Bitmap.at(x: Float, y: Float): Int = getPixel(x.toInt(), y.toInt())

    private fun hex(argb: Int) = "%06X".format(argb and 0xFFFFFF)
}
