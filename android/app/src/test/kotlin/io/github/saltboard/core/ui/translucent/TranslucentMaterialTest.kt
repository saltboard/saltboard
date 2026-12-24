// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The material keeps the tabs legible and the bar, its edge and the selected tab's pill apart from
 * each other and from the content, whatever that is (docs/translucent-bars.md 3).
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
        val primary: Int,
        val onPrimary: Int,
    ) {
        val dark = TranslucentMaterial.luminance(surface) < 0.5
    }

    /**
     * The app's own colours, the M3 baseline (purple) scheme, and the bare tones dynamic colour
     * uses for every hue: WCAG luminance depends only on the tone, so greys of those tones stand
     * for any wallpaper.
     */
    private val palettes = listOf(
        Palette(lightSurface, lightOnSurface, 0x6F7977, 0x006B5F, 0xFFFFFF),
        Palette(darkSurface, 0xDEE4E2, 0x899390, 0x53DBC9, 0x003731),
        // Calm: another page in light, another primary in dark (core/ui/theme/CalmColors.kt).
        Palette(0xF0F3F2, lightOnSurface, 0x6F7977, 0x006B5F, 0xFFFFFF),
        Palette(darkSurface, 0xDEE4E2, 0x899390, 0x6CC4B7, 0x00201C),
        Palette(0xFEF7FF, 0x1D1B20, 0x79747E, 0x6750A4, 0xFFFFFF),
        Palette(0x141218, 0xE6E0E9, 0x938F99, 0xD0BCFF, 0x381E72),
        Palette(t(98), t(10), t(50), t(40), t(100)),
        Palette(t(6), t(90), t(60), t(80), t(20)),
    )

    /** What can lie behind the bar: every grey, and colours from every part of the cube. */
    private val contents: List<Int> = (0..255 step 5).map(::grey) + CHANNEL.flatMap { r ->
        CHANNEL.flatMap { g -> CHANNEL.map { b -> (r shl 16) or (g shl 8) or b } }
    }

    private fun grey(v: Int) = (v shl 16) or (v shl 8) or v

    /** A neutral grey of CIE L* [tone] (0..100), as 0xRRGGBB. */
    private fun t(tone: Int): Int {
        val y = if (tone > 8) Math.pow((tone + 16) / 116.0, 3.0) else tone / 903.3
        val c = if (y <= 0.0031308) y * 12.92 else 1.055 * Math.pow(y, 1 / 2.4) - 0.055
        return grey(Math.round(c * 255).toInt().coerceIn(0, 255))
    }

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

    /** The bar over [content] without blur: the frosted tint alone. */
    private fun frosted(content: Int, palette: Palette): Int =
        TranslucentMaterial.translucentUnderLabels(
            content,
            palette.surface,
            TranslucentMaterial.tintAlpha(TranslucentQuality.Frosted, palette.dark, true),
            palette.dark,
            floating = true,
        )

    /** Runs [check] with the bar in both qualities over every content in every palette. */
    private fun overEveryContent(check: (where: String, Palette, content: Int, bar: Int) -> Unit) {
        for (palette in palettes) {
            for (content in contents) {
                val where = "content=%06X %s".format(content, palette)
                check("blur $where", palette, content, bar(content, palette))
                check("frosted $where", palette, content, frosted(content, palette))
            }
        }
    }

    @Test
    fun theTabBarIsDenseFlatMilk() {
        for (dark in listOf(false, true)) {
            // Still translucent, and denser than a top bar.
            val tint = TranslucentMaterial.tintAlpha(TranslucentQuality.Blur, dark, true)
            assertTrue("tint $tint", tint in 0.75f..0.85f)
            assertTrue(tint < TranslucentMaterial.FROSTED_ALPHA)
            assertEquals(0f, TranslucentMaterial.sheen(dark, floating = true), 0f)
            assertEquals(1f to 0f, TranslucentMaterial.lumaBand(dark, floating = true))
        }
        assertTrue(TranslucentMaterial.blurRadiusDp(floating = true) in 20f..24f)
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

    /** The edge line is told from the bar inside it or from the content outside it. */
    @Test
    fun theEdgeIsVisibleOverEveryContent() = overEveryContent { where, palette, content, bar ->
        val inside = TranslucentMaterial.contrast(palette.outline, bar)
        val outside = TranslucentMaterial.contrast(palette.outline, content)
        assertAtLeast(AA_GRAPHICS, maxOf(inside, outside), where)
    }

    @Test
    fun theTabBarSaturatesAndKeepsTheRange() {
        val matrix = TranslucentMaterial.backdropMatrix(dark = false, floating = true)
        assertEquals(grey(255), through(matrix, 0xFFFFFF))
        assertEquals(grey(0), through(matrix, 0x000000))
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

    private fun assertAtLeast(min: Double, actual: Double, where: String = "") =
        assertTrue("contrast $actual < $min $where", actual >= min)

    private companion object {
        const val AA_TEXT = 4.5
        const val AA_GRAPHICS = 3.0
        val CHANNEL = 0..255 step 17
    }
}
