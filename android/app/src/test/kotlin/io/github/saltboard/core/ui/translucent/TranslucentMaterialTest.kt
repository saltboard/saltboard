// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.ui.theme.LookColors
import io.github.saltboard.core.ui.theme.WALLPAPER_HUES
import io.github.saltboard.core.ui.theme.wallpaperScheme
import io.github.saltboard.data.model.ColorStyle
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The material keeps the tabs legible and the selected tab's pill apart from the bar, whatever the
 * content is, and the bar's edge a quiet line (docs/translucent-bars.md 3).
 */
class TranslucentMaterialTest {
    // The app's own scheme (core/ui/theme/Color.kt).
    private val lightSurface = 0xF7FAF9
    private val lightOnSurface = 0x171D1C
    private val lightOnSurfaceVariant = 0x3F4947
    private val darkSurface = 0x0E1413
    private val darkOnSurfaceVariant = 0xBEC9C5

    /** The colours of the floating tab bar, as 0xRRGGBB. */
    private data class Palette(
        val surface: Int,
        val onSurface: Int,
        val outline: Int,
        val edge: Int,
        val primary: Int,
        val onPrimary: Int,
    ) {
        constructor(scheme: ColorScheme) : this(
            scheme.surface.rgb(),
            scheme.onSurface.rgb(),
            scheme.outline.rgb(),
            TranslucentMaterial.edgeColor(scheme.outline, scheme.outlineVariant).rgb(),
            scheme.primary.rgb(),
            scheme.onPrimary.rgb(),
        )

        val dark = TranslucentMaterial.luminance(surface) < 0.5
    }

    /**
     * Both color styles with the app's own colours and with the wallpaper's in every hue, and the
     * M3 baseline (purple) scheme.
     */
    private val palettes = listOf(lightColorScheme(), darkColorScheme()).map(::Palette) + ColorStyle.entries.flatMap { style ->
        listOf(false, true).flatMap { dark ->
            val look = LookColors.of(style, dark)
            val wallpapers = WALLPAPER_HUES.map { look.ofWallpaper(wallpaperScheme(it, dark)) }
            (wallpapers + look.scheme).map(::Palette)
        }
    }

    /** What can lie behind the bar: every grey, and colours from every part of the cube. */
    private val contents: List<Int> = (0..255 step 5).map(::grey) + CHANNEL.flatMap { r ->
        CHANNEL.flatMap { g -> CHANNEL.map { b -> (r shl 16) or (g shl 8) or b } }
    }

    private fun grey(v: Int) = (v shl 16) or (v shl 8) or v

    /** The bar over [content], as the backdrop's colour matrix and the tint draw it. */
    private fun bar(content: Int, palette: Palette): Int {
        val matrix = TranslucentMaterial.backdropMatrix(palette.dark, floating = true)
        return TranslucentMaterial.translucentUnderLabels(
            through(matrix, content),
            palette.surface,
            TranslucentMaterial.tintAlpha(TranslucentQuality.Blur, palette.dark, floating = true),
            palette.dark,
            floating = true,
        )
    }

    /** The bar over [content] without blur: the tint alone. */
    private fun opaque(content: Int, palette: Palette): Int =
        TranslucentMaterial.translucentUnderLabels(
            content,
            palette.surface,
            TranslucentMaterial.tintAlpha(TranslucentQuality.Opaque, palette.dark, true),
            palette.dark,
            floating = true,
        )

    /** Runs [check] with the bar in both qualities over every content in every palette. */
    private fun overEveryContent(
        check: (where: () -> String, Palette, content: Int, bar: Int) -> Unit,
    ) {
        for (palette in palettes) {
            for (content in contents) {
                val where = { "over %06X %s".format(content, palette) }
                check(where, palette, content, bar(content, palette))
                check(where, palette, content, opaque(content, palette))
            }
        }
    }

    @Test
    fun theTabBarIsFlatMilkThatAThirdOfTheContentShowsThrough() {
        for (dark in listOf(false, true)) {
            val tint = TranslucentMaterial.tintAlpha(TranslucentQuality.Blur, dark, true)
            assertTrue("tint $tint", tint in 0.64f..0.66f)
            assertEquals(0f, TranslucentMaterial.sheen(dark, floating = true), 0f)
        }
        // More see-through than a top bar's band, so more blurred.
        val blur = TranslucentMaterial.blurRadiusDp(floating = true)
        assertTrue("blur $blur", blur > TranslucentMaterial.blurRadiusDp(floating = false))
    }

    /** Nothing of the content shades the titles or the names of the tabs. */
    @Test
    fun withoutBlurTheBarsAreOpaque() {
        for (palette in palettes) {
            for (content in contents) assertEquals(palette.surface, opaque(content, palette))
        }
        for (dark in listOf(false, true)) {
            assertEquals(1f, TranslucentMaterial.tintAlpha(TranslucentQuality.Opaque, dark, false), 0f)
        }
    }

    @Test
    fun labelsReadOverEveryContent() = overEveryContent { where, palette, _, bar ->
        assertAtLeast(AA_TEXT, TranslucentMaterial.contrast(palette.onSurface, bar), where)
        assertAtLeast(
            AA_TEXT,
            TranslucentMaterial.contrast(palette.onPrimary, palette.primary),
            where,
        )
    }

    /** The pill is opaque, so only the bar around it changes with the content. */
    @Test
    fun thePillStandsOutFromTheBarOverEveryContent() = overEveryContent { where, palette, _, bar ->
        assertAtLeast(AA_GRAPHICS, TranslucentMaterial.contrast(palette.primary, bar), where)
    }

    /** The edge is decoration, yet it never vanishes in both the bar and the content beside it. */
    @Test
    fun theEdgeIsVisibleOverEveryContent() = overEveryContent { where, palette, content, bar ->
        val inside = TranslucentMaterial.contrast(palette.edge, bar)
        val outside = TranslucentMaterial.contrast(palette.edge, content)
        assertAtLeast(EDGE_SEEN, maxOf(inside, outside), where)
    }

    /** A quiet line on a plain page: clearly there, and clearly weaker than `outline`. */
    @Test
    fun theEdgeIsLighterThanTheOutline() {
        for (palette in palettes) {
            val edge = TranslucentMaterial.contrast(palette.edge, palette.surface)
            val outline = TranslucentMaterial.contrast(palette.outline, palette.surface)
            assertTrue("$edge, outline $outline: $palette", edge in 2.0..outline * 0.6)
        }
    }

    /** With the high contrast settings the bar is opaque and its edge is the full `outline`. */
    @Test
    fun theStrongEdgeStandsOutFromTheOpaqueBar() {
        for (palette in palettes) {
            val seen = TranslucentMaterial.contrast(palette.outline, palette.surface)
            assertAtLeast(AA_GRAPHICS, seen) { "$palette" }
        }
    }

    @Test
    fun theTabBarSaturatesAndLimitsOnlyTheHardEndOfTheRange() {
        val matrix = TranslucentMaterial.backdropMatrix(dark = false, floating = true)
        assertEquals(grey(255), through(matrix, 0xFFFFFF))
        assertEquals(grey(64), through(matrix, 0x000000))
        val darkMatrix = TranslucentMaterial.backdropMatrix(dark = true, floating = true)
        assertEquals(grey(235), through(darkMatrix, 0xFFFFFF))
        assertEquals(grey(0), through(darkMatrix, 0x000000))
        // Saturation pushes a muted red further from grey.
        val red = through(matrix, 0xC08080)
        assertTrue(((red shr 16) and 0xFF) > ((red shr 8) and 0xFF) + 0x40)
    }

    @Test
    fun barTitlesAndSubtitlesReachAaOverBlackOrWhiteContent() {
        val light = TranslucentMaterial.worstCaseBackground(
            lightSurface,
            dark = false,
            floating = false,
        )
        val dark = TranslucentMaterial.worstCaseBackground(
            darkSurface,
            dark = true,
            floating = false,
        )
        assertAtLeast(4.5, TranslucentMaterial.contrast(lightOnSurfaceVariant, light))
        assertAtLeast(4.5, TranslucentMaterial.contrast(darkOnSurfaceVariant, dark))
        assertAtLeast(7.0, TranslucentMaterial.contrast(lightOnSurface, light))
    }

    @Test
    fun luminosityBandMapsBlackAndWhiteIntoTheBand() {
        val (scale, offset) = TranslucentMaterial.lumaBand(dark = false)
        val matrix = TranslucentMaterial.colorMatrix(TranslucentMaterial.SATURATION, scale, offset)
        assertEquals(127.5f, apply(matrix, 0f), 0.01f)
        assertEquals(255f, apply(matrix, 255f), 0.01f)
        val (darkScale, darkOffset) = TranslucentMaterial.lumaBand(dark = true)
        val darkMatrix = TranslucentMaterial.colorMatrix(
            TranslucentMaterial.SATURATION,
            darkScale,
            darkOffset,
        )
        assertEquals(0f, apply(darkMatrix, 0f), 0.01f)
        assertEquals(114.75f, apply(darkMatrix, 255f), 0.01f)
        // Alpha passes through unchanged.
        assertEquals(1f, matrix[18], 0f)
        assertEquals(0f, matrix[19], 0f)
    }

    @Test
    fun saturationKeepsGreysGrey() {
        val matrix = TranslucentMaterial.colorMatrix(TranslucentMaterial.SATURATION, 1f, 0f)
        for (row in 0..2) {
            val sum = matrix[row * 5] + matrix[row * 5 + 1] + matrix[row * 5 + 2]
            assertEquals(1f, sum, 0.001f)
        }
    }

    @Test
    fun contrastFollowsWcag() {
        assertEquals(21.0, TranslucentMaterial.contrast(0x000000, 0xFFFFFF), 0.01)
        assertEquals(1.0, TranslucentMaterial.contrast(0x777777, 0x777777), 0.0001)
    }

    /** [rgb] (0xRRGGBB) through a colour [matrix], as the platform's colour filter does it. */
    private fun through(matrix: FloatArray, rgb: Int): Int {
        val channels = listOf(16, 8, 0).map { (rgb shr it) and 0xFF }
        fun row(i: Int): Int {
            val sum = channels.indices.sumOf { (matrix[i * 5 + it] * channels[it]).toDouble() }
            return (sum + matrix[i * 5 + 4]).roundToInt().coerceIn(0, 255)
        }
        return (row(0) shl 16) or (row(1) shl 8) or row(2)
    }

    /** Red channel of a grey pixel [value] (0..255) through [matrix]. */
    private fun apply(matrix: FloatArray, value: Float): Float =
        (matrix[0] + matrix[1] + matrix[2]) * value + matrix[4]

    /** [where] is asked only for a failure: there are half a million places. */
    private fun assertAtLeast(min: Double, actual: Double, where: () -> String = { "" }) {
        if (actual < min) fail("contrast $actual < $min ${where()}")
    }

    private companion object {
        const val AA_TEXT = 4.5
        const val AA_GRAPHICS = 3.0
        const val EDGE_SEEN = 1.3
        val CHANNEL = 0..255 step 17

        fun Color.rgb(): Int = toArgb() and 0xFFFFFF
    }
}
