// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import kotlin.math.roundToInt

/**
 * How the translucent bars are rendered.
 *
 * [Blur] samples the content under the chrome, blurs and saturates it and lays a tint on top.
 * [Frosted] is the reduced-transparency fallback (less translucency when the system asks for it):
 * an almost opaque tint, no blur, so text contrast never depends on content.
 */
enum class TranslucentQuality { Blur, Frosted }

/**
 * Picks the translucent rendering from the system state. Android has no single "reduce
 * transparency" switch, so every signal that asks for less translucency or more contrast falls back
 * to [TranslucentQuality.Frosted].
 *
 * Cross-window blur (`WindowManager.isCrossWindowBlurEnabled`) is deliberately not a signal: it is
 * about blurring *other windows* behind ours and is off on phones whose vendor blurs windows its
 * own way (Samsung One UI reports false on the S26 Ultra), while the material is an in-app
 * `RenderEffect` that every hardware-rendered window can draw. Gating on it would leave such phones
 * on the near-opaque frosted fallback.
 *
 * @param powerSave Battery Saver is on (blurring every frame costs GPU time).
 * @param reduceTransparency an OEM "Reduce transparency and blur" accessibility setting (Samsung
 *   One UI) is on.
 * @param highContrastText Android's "High contrast text" accessibility setting is on.
 */
fun translucentQuality(
    powerSave: Boolean,
    reduceTransparency: Boolean,
    highContrastText: Boolean,
): TranslucentQuality = if (!powerSave && !reduceTransparency && !highContrastText) {
    TranslucentQuality.Blur
} else {
    TranslucentQuality.Frosted
}

/**
 * The numbers of the translucent material (docs/translucent-bars.md sections 2 and 3), kept out of
 * the composables so the contrast promise can be tested.
 *
 * The backdrop is blurred, saturated and then *luminosity-compressed*: every colour channel of the
 * content is mapped into a band ([lumaBand]). Full-width top bars carry titles: a strong blur, a
 * narrow band and a fixed tint ("regular" material). The floating tab bar is flat *milky* material:
 * a blur that makes text behind it illegible and a dense `surface` tint ([FLOATING_TINT]) over the
 * full range of the content, so its colours still show softly while the labels, the selected tab's
 * pill and the bar's edge keep their contrast over whatever lies behind (TranslucentMaterialTest).
 */
object TranslucentMaterial {
    /** Blur radius of top bars' backdrop, dp (Android's blur radius; converted to px). */
    const val BLUR_RADIUS_DP = 24f

    /**
     * Blur radius of the floating tab bar, dp: "more milky than glassy", text under the tab bar is
     * only a faint smudge.
     */
    const val FLOATING_BLUR_RADIUS_DP = 24f

    /** Saturation boost of top bars, so colours under the material stay lively after the blur. */
    const val SATURATION = 1.6f

    /** Saturation boost of the floating tab bar, as for top bars. */
    const val FLOATING_SATURATION = 1.6f

    /**
     * Top bars, light theme: content channels are scaled by this and lifted by
     * [LIGHT_LUMA_OFFSET] (0..1 of full scale).
     */
    const val LIGHT_LUMA_SCALE = 0.5f

    /** Top bars, light theme: the darkest content becomes this fraction of white. */
    const val LIGHT_LUMA_OFFSET = 0.5f

    /** Top bars, dark theme: the brightest content becomes this fraction of white (no lift). */
    const val DARK_LUMA_SCALE = 0.45f

    /**
     * Floating tab bar, light theme: channel scale. The content keeps its full range: the
     * fixed milky tint alone makes it a soft hint.
     */
    const val FLOATING_LIGHT_LUMA_SCALE = 1f

    /** Floating tab bar, light theme: the darkest content becomes this fraction of white. */
    const val FLOATING_LIGHT_LUMA_OFFSET = 0f

    /** Floating tab bar, dark theme: the brightest content becomes this fraction of white. */
    const val FLOATING_DARK_LUMA_SCALE = 1f

    /**
     * Milky `surface` tint of the floating tab bar, in both themes. The least at which the bar, its
     * `outline` edge and the content around it are 3:1 apart over every content.
     */
    const val FLOATING_TINT = 0.82f

    /**
     * Tint opacity of full-width top bars: titles and subtitles sit on them, so they stay calmer.
     */
    const val BAR_TINT_LIGHT = 0.55f

    /** Top bar tint in the dark theme. */
    const val BAR_TINT_DARK = 0.6f

    /** Tint opacity of the frosted fallback (no blur): content shows only as a faint shade. */
    const val FROSTED_ALPHA = 0.94f

    /**
     * White sheen at the top edge of top bars (light theme): lights the material, only ever lifts
     * the background.
     */
    const val SHEEN_LIGHT = 0.22f

    /**
     * White sheen at the top edge of top bars (dark theme): it lifts a dark background, so the
     * contrast check includes it. The floating tab bar has no sheen (no white wash).
     */
    const val SHEEN_DARK = 0.05f

    /**
     * Tint opacity over the backdrop for [quality], theme ([dark]) and kind of chrome ([floating]).
     */
    fun tintAlpha(quality: TranslucentQuality, dark: Boolean, floating: Boolean): Float = when {
        quality == TranslucentQuality.Frosted -> FROSTED_ALPHA
        floating -> FLOATING_TINT
        else -> if (dark) BAR_TINT_DARK else BAR_TINT_LIGHT
    }

    /** Blur radius (dp) of the backdrop for the kind of chrome. */
    fun blurRadiusDp(floating: Boolean): Float =
        if (floating) FLOATING_BLUR_RADIUS_DP else BLUR_RADIUS_DP

    /** Saturation of the backdrop for the kind of chrome. */
    fun saturation(floating: Boolean): Float = if (floating) FLOATING_SATURATION else SATURATION

    /** White sheen at the top edge for the theme and kind of chrome (0..1); none when floating. */
    fun sheen(dark: Boolean, floating: Boolean): Float = when {
        floating -> 0f
        dark -> SHEEN_DARK
        else -> SHEEN_LIGHT
    }

    /**
     * Luminosity band of the backdrop for the theme and kind of chrome: (scale, offset), both 0..1
     * of full scale.
     */
    fun lumaBand(dark: Boolean, floating: Boolean = false): Pair<Float, Float> = when {
        floating && dark -> FLOATING_DARK_LUMA_SCALE to 0f
        floating -> FLOATING_LIGHT_LUMA_SCALE to FLOATING_LIGHT_LUMA_OFFSET
        dark -> DARK_LUMA_SCALE to 0f
        else -> LIGHT_LUMA_SCALE to LIGHT_LUMA_OFFSET
    }

    /** The full colour matrix of the backdrop of this kind of chrome ([colorMatrix]). */
    fun backdropMatrix(dark: Boolean, floating: Boolean): FloatArray {
        val (scale, offset) = lumaBand(dark, floating)
        return colorMatrix(saturation(floating), scale, offset)
    }

    /**
     * Saturation followed by the luminosity band, as a 4×5 colour matrix in
     * `android.graphics.ColorMatrix` layout (row-major R, G, B, A; the fifth column is an offset in
     * 0..255).
     */
    fun colorMatrix(saturation: Float, lumaScale: Float, lumaOffset: Float): FloatArray {
        // Rec. 709 luma weights, as ColorMatrix.setSaturation uses.
        val weights = floatArrayOf(0.213f, 0.715f, 0.072f)
        val matrix = FloatArray(20)
        for (row in 0..2) {
            for (col in 0..2) {
                val saturated = weights[col] * (1 - saturation) + if (row == col) saturation else 0f
                matrix[row * 5 + col] = saturated * lumaScale
            }
            matrix[row * 5 + 4] = lumaOffset * 255f
        }
        matrix[18] = 1f
        return matrix
    }

    /**
     * The worst content colour (0xRRGGBB) after the luminosity band: black under the light
     * material, white under the dark material.
     */
    fun worstContent(dark: Boolean, floating: Boolean): Int {
        val (scale, offset) = lumaBand(dark, floating)
        val v = ((if (dark) scale else offset) * 255f).roundToInt().coerceIn(0, 255)
        return (v shl 16) or (v shl 8) or v
    }

    /**
     * The background labels sit on: [content] (already through the band) under a [tint] of
     * [surface], then the sheen of the theme and kind of chrome ([sheen]), which lifts the
     * background (it only counts in the dark theme, where it works against light labels). The
     * floating tab bar's shadow does not count: the blurred backdrop copy under the tint is opaque,
     * so the shadow never shows under the labels.
     */
    fun translucentUnderLabels(
        content: Int,
        surface: Int,
        tint: Float,
        dark: Boolean,
        floating: Boolean,
    ): Int {
        val sheen = if (dark) sheen(dark, floating) else 0f
        fun channel(shift: Int): Int {
            val c = (content shr shift) and 0xFF
            val s = (surface shr shift) and 0xFF
            val v = tint * s + (1 - tint) * c
            return (sheen * 255f + (1 - sheen) * v).toInt().coerceIn(0, 255)
        }
        return (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /**
     * The worst background text on the material can get, as 0xRRGGBB: [worstContent] under the
     * fixed tint ([tintAlpha]).
     *
     * @param surface the theme's `surface` colour, 0xRRGGBB.
     */
    fun worstCaseBackground(surface: Int, dark: Boolean, floating: Boolean): Int =
        translucentUnderLabels(
            worstContent(dark, floating),
            surface,
            tintAlpha(TranslucentQuality.Blur, dark, floating),
            dark,
            floating,
        )

    /** WCAG 2.x contrast ratio of two 0xRRGGBB colours (1..21). */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** WCAG 2.x relative luminance of a 0xRRGGBB colour (0..1). */
    fun luminance(rgb: Int): Double {
        fun linear(shift: Int): Double {
            val c = ((rgb shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(16) + 0.7152 * linear(8) + 0.0722 * linear(0)
    }
}
