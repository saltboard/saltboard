// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import kotlin.math.roundToInt
import kotlin.math.sign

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
 * narrow band and a fixed tint ("regular" material). The floating tab bar is flat, translucent
 * *milky* material: a blur that makes text behind it illegible and a
 * milky `surface` tint ([TranslucentPalette.tint]) of [FLOATING_TINT_LIGHT] / [FLOATING_TINT_DARK]
 * (full content range), so colours and shapes behind it
 * softly show through; no rim, sheen or refraction (M3E: no 3D bevel). The tint rises only where
 * the labels need it, and never above [FLOATING_TINT_MAX] ([floatingTint]: the tint keeps
 * the buttons legible whatever is behind them). The selection lens
 * is a soft translucent tonal pill
 * ([lensColor]: `secondaryContainer`, as the M3 navigation indicator) that only has to be
 * visibly distinct from calm content's bar ([MIN_LENS_CONTRAST]) and carries its label in
 * [TranslucentPalette.onLens].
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
     * Milky tint of the floating tab bar, light theme ([TranslucentPalette.tint] = `surface`):
     * translucent white milk, content behind it visibly shows through (much more tint is
     * practically opaque).
     */
    const val FLOATING_TINT_LIGHT = 0.55f

    /** Milky tint in the dark theme: smoky `surface`. */
    const val FLOATING_TINT_DARK = 0.65f

    /**
     * The adaptive tint never goes above this. Only near-black (light) or near-white (dark)
     * content under the labels lifts it, by a few percent (≈ 56 % / ≈ 68 %), to reach
     * [TARGET_CONTRAST]; calm content keeps the floor (TranslucentMaterialTest).
     */
    const val FLOATING_TINT_MAX = 0.9f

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
     * Opacity of the selection lens's `secondaryContainer` over the milky bar: a
     * very light pill, barely darker than the bar (an opaque or `secondary` pill looks too strong).
     */
    const val LENS_ALPHA = 0.9f

    /**
     * The selection lens against the bar over calm content (the app's background and cards):
     * visibly distinct, nothing more (luminance ratio; ≈ 1.2:1 in light, ≈ 1.5:1 in dark). Not
     * WCAG 1.4.11's 3:1: as in the M3 navigation bar, the selected state is not carried by the
     * pill's colour alone but by the filled icon and the emphasized label, and TalkBack announces
     * the tab as selected; the pill is a supporting cue. Over mid-grey content it may fade.
     */
    const val MIN_LENS_CONTRAST = 1.15

    /** WCAG AA for labels (tab labels are 12 sp). */
    const val MIN_CONTRAST = 4.5

    /**
     * What the adaptive tint aims for over the sampled worst colour: above [MIN_CONTRAST], because
     * a sample pixel (a few dp wide) averages away some detail under a label.
     */
    const val TARGET_CONTRAST = 5.0

    /**
     * Tint opacity over the backdrop for [quality], theme ([dark]) and kind of chrome ([floating]).
     * For the floating tab bar's material with blur this is the *floor* of [floatingTint].
     */
    fun tintAlpha(quality: TranslucentQuality, dark: Boolean, floating: Boolean): Float = when {
        quality == TranslucentQuality.Frosted -> FROSTED_ALPHA
        floating -> if (dark) FLOATING_TINT_DARK else FLOATING_TINT_LIGHT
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

    /** [rgb] (0xRRGGBB, alpha ignored) through a colour [matrix] ([colorMatrix] layout). */
    fun applyMatrix(matrix: FloatArray, rgb: Int): Int {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        fun row(i: Int): Int {
            val v = matrix[i * 5] * r + matrix[i * 5 + 1] * g + matrix[i * 5 + 2] * b
            return (v + matrix[i * 5 + 4]).roundToInt().coerceIn(0, 255)
        }
        return (row(0) shl 16) or (row(1) shl 8) or row(2)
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
     * [surface] (the tint colour: [TranslucentPalette.tint] for the floating tab bar), then the
     * sheen of the theme and kind of chrome ([sheen]), which lifts the background (it only counts
     * in the dark theme, where it works against light labels). The floating tab bar's shadow does
     * not count: the blurred backdrop copy under the tint is opaque, so the shadow never shows
     * under the labels.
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
     * fixed tint ([tintAlpha]). For the floating tab bar the adaptive tint is checked by
     * [floatingTint].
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

    /** [top] with [alpha] over [bottom], both 0xRRGGBB. */
    fun over(top: Int, alpha: Float, bottom: Int): Int {
        fun channel(shift: Int): Int =
            (alpha * ((top shr shift) and 0xFF) + (1 - alpha) * ((bottom shr shift) and 0xFF))
                .toInt().coerceIn(0, 255)
        return (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** Contrast of the unselected tab labels (`onSurface`) on the bar's [background]. */
    fun labelContrast(background: Int, palette: TranslucentPalette): Double =
        contrast(palette.onSurface, background)

    /**
     * The selection lens's colour: [TranslucentPalette.lens] (`secondaryContainer`) at [LENS_ALPHA]
     * over the bar's [background].
     */
    fun lensColor(background: Int, palette: TranslucentPalette): Int =
        over(palette.lens, LENS_ALPHA, background)

    /** Luminance ratio of the selection lens against the bar's [background]. */
    fun lensContrast(background: Int, palette: TranslucentPalette): Double =
        contrast(lensColor(background, palette), background)

    /**
     * Contrast of the selected tab's label ([TranslucentPalette.onLens]) on the lens over the bar.
     */
    fun selectedLabelContrast(background: Int, palette: TranslucentPalette): Double =
        contrast(palette.onLens, lensColor(background, palette))

    /**
     * The smallest tint (≥ [floor]) of the floating tab bar over the content colour [worst]
     * (0xRRGGBB, after the band) at which the tab labels reach [target] ([labelContrast]). A denser
     * tint always helps over the worst content, because the tint colour is what labels are designed
     * against.
     */
    fun requiredTint(
        worst: Int,
        palette: TranslucentPalette,
        dark: Boolean,
        floor: Float,
        target: Double = TARGET_CONTRAST,
    ): Float {
        fun ok(tint: Float): Boolean {
            val bar = translucentUnderLabels(worst, palette.tint, tint, dark, floating = true)
            return labelContrast(bar, palette) >= target
        }
        if (ok(floor)) return floor
        var low = floor
        var high = 1f
        repeat(20) {
            val mid = (low + high) / 2
            if (ok(mid)) high = mid else low = mid
        }
        return high
    }

    /**
     * Adaptive tint of the floating tab bar: the floor ([tintAlpha]) over calm content, rising
     * only as far as the darkest (light theme) or brightest (dark theme) part of the [sample]
     * needs for [TARGET_CONTRAST] (labels), at most [FLOATING_TINT_MAX]. Without a sample yet,
     * the worst possible content is assumed ([worstContent]), so labels are never unreadable.
     */
    fun floatingTint(sample: BackdropSample?, palette: TranslucentPalette, dark: Boolean): Float {
        val floor = tintAlpha(TranslucentQuality.Blur, dark, floating = true)
        val worst = sample?.worst ?: worstContent(dark, floating = true)
        return requiredTint(worst, palette, dark, floor).coerceAtMost(FLOATING_TINT_MAX)
    }

    /**
     * Reads a coarse capture of the content under the floating tab bar ([pixels], ARGB, row-major,
     * [width] × [height], each pixel a few dp wide): puts it through the floating tab bar's colour
     * matrix, averages each pixel with its neighbours (3 × 3, less than the material's own blur, so
     * extremes stay on the safe side) and returns the worst colour for labels. Null for an empty
     * capture.
     */
    fun sampleBackdrop(pixels: IntArray, width: Int, height: Int, dark: Boolean): BackdropSample? {
        if (width <= 0 || height <= 0 || pixels.size < width * height) return null
        val matrix = backdropMatrix(dark, floating = true)
        val banded = IntArray(width * height) { applyMatrix(matrix, pixels[it]) }
        var worst = 0
        var worstLuminance = if (dark) -1.0 else 2.0
        for (y in 0 until height) {
            for (x in 0 until width) {
                var r = 0
                var g = 0
                var b = 0
                var n = 0
                for (dy in -1..1) {
                    for (dx in -1..1) {
                        val sx = x + dx
                        val sy = y + dy
                        if (sx !in 0 until width || sy !in 0 until height) continue
                        val c = banded[sy * width + sx]
                        r += (c shr 16) and 0xFF
                        g += (c shr 8) and 0xFF
                        b += c and 0xFF
                        n++
                    }
                }
                val avg = ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
                val l = luminance(avg)
                if (if (dark) l > worstLuminance else l < worstLuminance) {
                    worstLuminance = l
                    worst = avg
                }
            }
        }
        return BackdropSample(worst = worst)
    }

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

/**
 * The theme colours the tab bar's contrast depends on, as 0xRRGGBB (dynamic colour included).
 *
 * @property surface the app background (`surface`).
 * @property onSurface unselected tab labels and icons.
 * @property tint the milky tint of the floating tab bar (`surface`).
 * @property lens the selection lens's colour (`secondaryContainer`, at
 *   [TranslucentMaterial.LENS_ALPHA]).
 * @property onLens the selected tab's icon and label (`onSecondaryContainer`).
 */
data class TranslucentPalette(
    val surface: Int,
    val onSurface: Int,
    val tint: Int,
    val lens: Int,
    val onLens: Int,
)

/**
 * What the floating tab bar's material learned from the content under it
 * ([TranslucentMaterial.sampleBackdrop]).
 *
 * @property worst the content colour (after the luminosity band, 0xRRGGBB) that is hardest for the
 *   labels: the darkest under the light material, the brightest under the dark material.
 */
data class BackdropSample(val worst: Int)

/**
 * Decides when the floating tab bar minimises:
 * reading on (content moving up) for [thresholdPx] minimises it, scrolling back by the same
 * distance expands it. Small back-and-forth movements below the threshold change nothing.
 *
 * @param thresholdPx scroll distance in pixels that flips the state; must be > 0.
 */
class TabBarMinimizer(private val thresholdPx: Float) {
    private var travel = 0f

    /**
     * Feeds one vertical scroll step.
     *
     * @param consumedY pixels the content scrolled in this step (Compose sign: negative = content
     *   moved up, i.e. the user reads further down).
     * @return true to minimise, false to expand, or null when the threshold was not crossed.
     */
    fun onScroll(consumedY: Float): Boolean? {
        if (consumedY == 0f) return null
        if (travel != 0f && sign(travel) != sign(consumedY)) travel = 0f
        travel += consumedY
        return when {
            travel <= -thresholdPx -> {
                travel = 0f
                true
            }

            travel >= thresholdPx -> {
                travel = 0f
                false
            }

            else -> null
        }
    }

    /** Forgets the distance travelled (e.g. after a tab switch). */
    fun reset() {
        travel = 0f
    }
}
