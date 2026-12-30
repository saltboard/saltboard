// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import android.app.UiModeManager
import android.graphics.Bitmap
import android.provider.Settings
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.contrastRatio
import io.github.saltboard.core.ui.translucent.LocalTranslucentBackdrop
import io.github.saltboard.core.ui.translucent.LocalTranslucentQuality
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.TranslucentBackdrop
import io.github.saltboard.core.ui.translucent.TranslucentMaterial
import io.github.saltboard.core.ui.translucent.TranslucentQuality
import io.github.saltboard.core.ui.translucent.TranslucentTopBarContainer
import io.github.saltboard.core.ui.translucent.rememberTranslucentQuality
import io.github.saltboard.testing.wholeBounds
import kotlin.math.ceil
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The translucent bars as they are drawn. The floating tab bar lies over the hardest content: a
 * card's edge behind the middle of the bar, black over white, which a scrolled page can stop at.
 * The pill is opaque `primary`, the bar around it is 3:1 from it at every height, and the edge line
 * is there: a thin quiet one, or, on an opaque bar, the strong one with the system's high contrast
 * settings. TranslucentMaterialTest checks the colours for every content.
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
    fun lightOpaque() = check(dark = false, TranslucentQuality.Opaque)

    @Test
    fun darkOpaque() = check(dark = true, TranslucentQuality.Opaque)

    @Test
    fun lightWithWallpaperColours() =
        check(dark = false, TranslucentQuality.Blur, dynamicColor = true)

    @Test
    fun darkWithWallpaperColours() =
        check(dark = true, TranslucentQuality.Blur, dynamicColor = true)

    @Test
    fun moreContrastMakesTheBarOpaqueWithTheStrongEdge() {
        val manager = compose.activity.getSystemService(UiModeManager::class.java)
        shadowOf(manager).setContrast(1f)
        check(dark = false, TranslucentQuality.Opaque, strongEdge = true)
    }

    @Test
    fun highContrastTextKeepsTheStrongEdge() {
        Settings.Secure.putInt(compose.activity.contentResolver, "high_text_contrast_enabled", 1)
        check(dark = true, TranslucentQuality.Opaque, strongEdge = true)
    }

    /**
     * Draws the bar with [quality]; with [strongEdge], [quality] is what the system's settings are
     * expected to give.
     */
    private fun check(
        dark: Boolean,
        quality: TranslucentQuality,
        dynamicColor: Boolean = false,
        strongEdge: Boolean = false,
    ) {
        var primary = 0
        var surface = 0
        var line = 0
        compose.setContent {
            SaltboardTheme(dark, dynamicColor, look = SaltboardLook.TranslucentBars) {
                val colors = MaterialTheme.colorScheme
                primary = colors.primary.toArgb()
                surface = colors.surface.toArgb()
                line = if (strongEdge) {
                    colors.outline.toArgb()
                } else {
                    TranslucentMaterial.edgeColor(colors.outline, colors.outlineVariant).toArgb()
                }
                CompositionLocalProvider(
                    LocalTranslucentBackdrop provides remember { TranslucentBackdrop() },
                    LocalTranslucentQuality provides
                        if (strongEdge) rememberTranslucentQuality() else quality,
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
            val ratio = contrastRatio(pill, bar)
            assertTrue("pill ${hex(pill)} on ${hex(bar)}: $ratio", ratio >= 3.0)
            if (quality == TranslucentQuality.Opaque) {
                assertEquals(hex(surface), hex(bar))
                val edge = contrastRatio(line, bar)
                assertTrue("edge ${hex(line)} on ${hex(bar)}: $edge", !strongEdge || edge >= 3.0)
            }
        }
        // The top edge, over the middle of a tab: 0.5 dp and 1 dp in whole pixels.
        val top = (first.top - FloatingTabBarDefaults.InnerPadding.value * dp).roundToInt()
        val column = (top - 6 until top + 6).map { hex(image.at(first.center.x, it.toFloat())) }
        assertEquals("$column", if (strongEdge) 3 else 2, column.count { it == hex(line) })
    }

    @Test
    fun bothBarsAreOneMaterialInLight() = checkOneMaterial(dark = false)

    @Test
    fun bothBarsAreOneMaterialInDark() = checkOneMaterial(dark = true)

    /**
     * Over the same colour the top bar, from its first row on, and the tab bar are drawn the same:
     * see-through with blur, plain `surface` without.
     */
    private fun checkOneMaterial(dark: Boolean) {
        var surface = 0
        var quality by mutableStateOf(TranslucentQuality.Blur)
        compose.setContent {
            SaltboardTheme(dark, dynamicColor = false, look = SaltboardLook.TranslucentBars) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                CompositionLocalProvider(
                    LocalTranslucentBackdrop provides remember { TranslucentBackdrop() },
                    LocalTranslucentQuality provides quality,
                ) {
                    Box(Modifier.fillMaxSize()) {
                        SaltboardScreenContent(PaddingValues()) {
                            Box(Modifier.fillMaxSize().background(Color(0xFFB04060)))
                        }
                        TranslucentTopBarContainer {
                            Box(Modifier.fillMaxWidth().height(FloatingTabBarDefaults.MinHeight))
                        }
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
        for (step in TranslucentQuality.entries) {
            quality = step
            compose.waitForIdle()
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            val tab = compose.onAllNodes(TabLabelChecks.IS_TAB).fetchSemanticsNodes().first()
                .wholeBounds
            val tabBar = hex(image.at(tab.left - 2 * compose.density.density, tab.center.y))
            assertEquals("$step", tabBar, hex(image.at(image.width / 2f, 0f)))
            assertEquals("$step", step == TranslucentQuality.Opaque, tabBar == hex(surface))
        }
    }

    /** `Modifier.border` rounds the edge's width up, so it is there on a coarse screen, too. */
    @Test
    @Config(qualifiers = "w1600dp-h640dp-mdpi")
    fun theEdgeIsAtLeastOnePixelAtEveryDensity() {
        var density by mutableFloatStateOf(1f)
        var line = 0
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density)) {
                SaltboardTheme(false, dynamicColor = false, look = SaltboardLook.TranslucentBars) {
                    val colors = MaterialTheme.colorScheme
                    line = TranslucentMaterial.edgeColor(colors.outline, colors.outlineVariant)
                        .toArgb()
                    Box(Modifier.fillMaxSize().background(Color.White)) {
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
        for (step in listOf(0.75f, 1f, 1.5f, 2f, 2.625f, 2.8125f, 3f, 3.5f, 4f)) {
            density = step
            compose.waitForIdle()
            val image = compose.onRoot().captureToImage().asAndroidBitmap()
            val tab = compose.onAllNodes(TabLabelChecks.IS_TAB).fetchSemanticsNodes().first()
                .wholeBounds
            val pixels = (0 until tab.top.toInt())
                .count { hex(image.at(tab.center.x, it.toFloat())) == hex(line) }
            assertEquals("at $step", ceil(step / 2).toInt(), pixels)
        }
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
