// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The material keeps text legible over any content and the selection lens a soft but visible pill
 * (docs/translucent-bars.md 3).
 */
class TranslucentMaterialTest {
    // The app's own scheme (core/ui/theme/Color.kt).
    private val lightSurface = 0xF7FAF9
    private val lightOnSurface = 0x171D1C
    private val lightOnSurfaceVariant = 0x3F4947
    private val darkSurface = 0x0E1413
    private val darkOnSurface = 0xDEE4E2
    private val darkOnSurfaceVariant = 0xBEC9C5

    private val lightPalette = TranslucentPalette(
        surface = lightSurface,
        onSurface = lightOnSurface,
        tint = lightSurface,
        lens = 0xCCE8E2,
        onLens = 0x05201C,
    )
    private val darkPalette = TranslucentPalette(
        surface = darkSurface,
        onSurface = darkOnSurface,
        tint = darkSurface,
        lens = 0x334B47,
        onLens = 0xCCE8E2,
    )

    /**
     * Light and dark palettes: the app's own, the M3 baseline (purple) scheme, and the bare tones
     * dynamic colour uses for every hue (surface T98 / T6, onSurface T10 / T90,
     * secondaryContainer T90 / T30, onSecondaryContainer T10 / T90, and T30 in light as in the
     * 2025 schemes): WCAG luminance depends only on the tone, so greys of those tones stand for
     * any wallpaper hue.
     */
    private val palettes: List<Pair<TranslucentPalette, Boolean>> = listOf(
        lightPalette to false,
        darkPalette to true,
        TranslucentPalette(0xFEF7FF, 0x1D1B20, 0xFEF7FF, 0xE8DEF8, 0x1D192B) to false,
        TranslucentPalette(0x141218, 0xE6E0E9, 0x141218, 0x4A4458, 0xE8DEF8) to true,
        TranslucentPalette(t(98), t(10), t(98), t(90), t(10)) to false,
        TranslucentPalette(t(98), t(10), t(98), t(90), t(30)) to false,
        TranslucentPalette(t(6), t(90), t(6), t(30), t(90)) to true,
    )

    private fun palette(dark: Boolean) = if (dark) darkPalette else lightPalette

    private fun grey(v: Int) = (v shl 16) or (v shl 8) or v

    /** A neutral grey of CIE L* [tone] (0..100), as 0xRRGGBB. */
    private fun t(tone: Int): Int {
        val y = if (tone > 8) Math.pow((tone + 16) / 116.0, 3.0) else tone / 903.3
        val c = if (y <= 0.0031308) y * 12.92 else 1.055 * Math.pow(y, 1 / 2.4) - 0.055
        return grey(Math.round(c * 255).toInt().coerceIn(0, 255))
    }

    private fun bar(worst: Int, tint: Float, palette: TranslucentPalette, dark: Boolean): Int =
        TranslucentMaterial.translucentUnderLabels(worst, palette.tint, tint, dark, floating = true)

    private fun labelsOn(worst: Int, tint: Float, dark: Boolean): Double =
        TranslucentMaterial.labelContrast(bar(worst, tint, palette(dark), dark), palette(dark))

    @Test
    fun floatingTabBarIsTranslucentFlatMilk() {
        for (dark in listOf(false, true)) {
            val floor = TranslucentMaterial.tintAlpha(
                TranslucentQuality.Blur,
                dark,
                floating = true,
            )
            // Clearly translucent: content visibly shows through.
            assertTrue("floating tint $floor", floor in 0.5f..0.7f)
            assertTrue(floor < TranslucentMaterial.FROSTED_ALPHA)
            // Flat (M3E): no sheen; the content keeps its full range under the milk.
            assertEquals(0f, TranslucentMaterial.sheen(dark, floating = true), 0f)
            assertEquals(1f to 0f, TranslucentMaterial.lumaBand(dark, floating = true))
        }
        assertTrue(TranslucentMaterial.blurRadiusDp(floating = true) in 20f..24f)
    }

    @Test
    fun tabLabelsReachAaOverBlackOrWhiteContentBeforeAnySample() {
        for (dark in listOf(false, true)) {
            val tint = TranslucentMaterial.floatingTint(null, palette(dark), dark)
            val worst = TranslucentMaterial.worstContent(dark, floating = true)
            assertAtLeast(TranslucentMaterial.MIN_CONTRAST, labelsOn(worst, tint, dark))
            assertTrue("tint $tint below the cap", tint <= TranslucentMaterial.FLOATING_TINT_MAX)
        }
    }

    @Test
    fun labelsReadOverAnyContentInEveryPalette() {
        for ((palette, dark) in palettes) {
            val matrix = TranslucentMaterial.backdropMatrix(dark, floating = true)
            val floor = TranslucentMaterial.tintAlpha(
                TranslucentQuality.Blur,
                dark,
                floating = true,
            )
            for (v in 0..255 step 5) {
                val content = TranslucentMaterial.applyMatrix(matrix, grey(v))
                val tint = TranslucentMaterial.floatingTint(BackdropSample(content), palette, dark)
                val where = "dark=$dark palette=$palette content=$v"
                // Only near-black (light) / near-white (dark) content lifts the tint, a little.
                assertTrue("$where: tint $tint", tint >= floor && tint <= floor + 0.05f)
                val onBar = bar(content, tint, palette, dark)
                assertAtLeast(
                    TranslucentMaterial.MIN_CONTRAST,
                    TranslucentMaterial.labelContrast(onBar, palette),
                    where,
                )
                assertAtLeast(
                    TranslucentMaterial.MIN_CONTRAST,
                    TranslucentMaterial.selectedLabelContrast(onBar, palette),
                    where,
                )
            }
        }
    }

    @Test
    fun calmContentKeepsTheTranslucentFloor() {
        for ((palette, dark) in palettes) {
            val matrix = TranslucentMaterial.backdropMatrix(dark, floating = true)
            val floor = TranslucentMaterial.tintAlpha(
                TranslucentQuality.Blur,
                dark,
                floating = true,
            )
            val calm = if (dark) listOf(palette.surface) else listOf(palette.surface, 0xFFFFFF)
            for (content in calm) {
                val sample = BackdropSample(TranslucentMaterial.applyMatrix(matrix, content))
                assertEquals(
                    floor,
                    TranslucentMaterial.floatingTint(sample, palette, dark),
                    0.0001f,
                )
            }
        }
    }

    @Test
    fun lensIsASoftButVisiblePillOverCalmContent() {
        for ((palette, dark) in palettes) {
            val matrix = TranslucentMaterial.backdropMatrix(dark, floating = true)
            val floor = TranslucentMaterial.tintAlpha(
                TranslucentQuality.Blur,
                dark,
                floating = true,
            )
            val calm = if (dark) listOf(palette.surface) else listOf(palette.surface, 0xFFFFFF)
            for (content in calm) {
                val onBar =
                    bar(TranslucentMaterial.applyMatrix(matrix, content), floor, palette, dark)
                val frosted = TranslucentMaterial.over(
                    palette.tint,
                    TranslucentMaterial.FROSTED_ALPHA,
                    content,
                )
                for (background in listOf(onBar, frosted)) {
                    val ratio = TranslucentMaterial.lensContrast(background, palette)
                    val where = "dark=$dark palette=$palette content=$content"
                    assertAtLeast(TranslucentMaterial.MIN_LENS_CONTRAST, ratio, where)
                    // Soft in light: barely darker than the bar, not a coloured pill.
                    if (!dark) assertTrue("$where: $ratio not soft", ratio <= 1.3)
                }
            }
        }
    }

    @Test
    fun frostedFallbackKeepsAllLabelsReadable() {
        for ((palette, dark) in palettes) {
            for (content in listOf(0x000000, 0xFFFFFF)) {
                val frosted = TranslucentMaterial.over(
                    palette.tint,
                    TranslucentMaterial.FROSTED_ALPHA,
                    content,
                )
                val where = "dark=$dark palette=$palette content=$content"
                assertAtLeast(
                    TranslucentMaterial.MIN_CONTRAST,
                    TranslucentMaterial.labelContrast(frosted, palette),
                    where,
                )
                assertAtLeast(
                    TranslucentMaterial.MIN_CONTRAST,
                    TranslucentMaterial.selectedLabelContrast(frosted, palette),
                    where,
                )
            }
        }
    }

    @Test
    fun adaptiveTintRisesJustEnoughForAHigherTarget() {
        // The safety net, should the milk ever be thinned: over black content the light bar
        // needs a denser tint for 10:1, and gets no more than that.
        val floor = TranslucentMaterial.FLOATING_TINT_LIGHT
        val tint = TranslucentMaterial.requiredTint(
            0x000000,
            lightPalette,
            false,
            floor,
            target = 10.0,
        )
        assertTrue("tint $tint above floor", tint > floor)
        assertAtLeast(10.0, labelsOn(0x000000, tint, dark = false))
        assertTrue("not minimal", labelsOn(0x000000, tint - 0.03f, dark = false) < 10.0)
    }

    @Test
    fun theTargetKeepsAMarginAboveAa() {
        assertTrue(TranslucentMaterial.TARGET_CONTRAST > TranslucentMaterial.MIN_CONTRAST)
        assertTrue(TranslucentMaterial.FLOATING_TINT_MAX < TranslucentMaterial.FROSTED_ALPHA)
    }

    @Test
    fun sampleOfUniformContentGivesItsBandedColour() {
        val white = IntArray(64 * 10) { 0xFFFFFFFF.toInt() }
        assertEquals(
            BackdropSample(0xFFFFFF),
            TranslucentMaterial.sampleBackdrop(white, 64, 10, dark = false),
        )
    }

    @Test
    fun samplePicksTheWorstPartForTheTheme() {
        // Left half black, right half white.
        val pixels = IntArray(64 * 10) { if (it % 64 < 32) 0xFF000000.toInt() else -1 }
        val light = TranslucentMaterial.sampleBackdrop(pixels, 64, 10, dark = false)!!
        val dark = TranslucentMaterial.sampleBackdrop(pixels, 64, 10, dark = true)!!
        // The floating tab bar keeps the full range: black is the worst under the light material,
        // white under the dark material.
        assertEquals(grey(0), light.worst)
        assertEquals(grey(255), dark.worst)
        assertNull(TranslucentMaterial.sampleBackdrop(IntArray(0), 0, 0, dark = false))
    }

    @Test
    fun floatingMatrixSaturatesAndKeepsTheRange() {
        val matrix = TranslucentMaterial.backdropMatrix(dark = false, floating = true)
        assertEquals(grey(255), TranslucentMaterial.applyMatrix(matrix, 0xFFFFFF))
        assertEquals(grey(0), TranslucentMaterial.applyMatrix(matrix, 0x000000))
        // Saturation pushes a muted red further from grey.
        val red = TranslucentMaterial.applyMatrix(matrix, 0xC08080)
        assertTrue(((red shr 16) and 0xFF) > ((red shr 8) and 0xFF))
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

    /** Red channel of a grey pixel [value] (0..255) through [matrix]. */
    private fun apply(matrix: FloatArray, value: Float): Float =
        (matrix[0] + matrix[1] + matrix[2]) * value + matrix[4]

    private fun assertAtLeast(min: Double, actual: Double, where: String = "") =
        assertTrue("contrast $actual < $min $where", actual >= min)
}
