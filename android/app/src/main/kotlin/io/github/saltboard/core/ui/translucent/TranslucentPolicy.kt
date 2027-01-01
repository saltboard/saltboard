// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * How the translucent bars are rendered.
 *
 * [Blur] samples the content under the chrome, blurs and saturates it and lays a tint on top.
 * [Opaque] is the fallback when the system asks for less translucency: plain `surface`. Without
 * blur even a faint trace of the content would be sharp and shade the names of the tabs and the
 * titles, so none of it shows.
 */
enum class TranslucentQuality { Blur, Opaque }

/**
 * Picks the translucent rendering from the system state. Android has no single "reduce
 * transparency" switch, so every signal that asks for less translucency or more contrast falls back
 * to [TranslucentQuality.Opaque].
 *
 * Cross-window blur (`WindowManager.isCrossWindowBlurEnabled`) is deliberately not a signal: it is
 * about blurring *other windows* behind ours and is off on phones whose vendor blurs windows its
 * own way (Samsung One UI reports false on the S26 Ultra), while the material is an in-app
 * `RenderEffect` that every hardware-rendered window can draw. Gating on it would leave such phones
 * on the opaque fallback.
 *
 * @param powerSave Battery Saver is on (blurring every frame costs GPU time).
 * @param reduceTransparency an OEM "Reduce transparency and blur" accessibility setting (Samsung
 *   One UI) is on.
 * @param moreContrast the system is asked for more contrast ("High contrast text", or increased
 *   contrast from "Medium" on): the bars' text and the tab bar's strong edge then stand on a plain
 *   colour.
 */
fun translucentQuality(
    powerSave: Boolean,
    reduceTransparency: Boolean,
    moreContrast: Boolean,
): TranslucentQuality = if (!powerSave && !reduceTransparency && !moreContrast) {
    TranslucentQuality.Blur
} else {
    TranslucentQuality.Opaque
}

/**
 * The one place that decides how see-through and how blurred the bars are. The top bar and the bar
 * at the bottom (the floating tab bar or a screen's own) are on the screen together and share this
 * material, in both themes: a change here changes them all. Never give one bar a value of its own
 * (BarMaterialRulesTest). After changing a number, run TranslucentMaterialTest, which names the
 * limits (the contrast of the subtitle, the tab labels and the pill), and update
 * docs/translucent-bars.md ("Change the material").
 *
 * The numbers are kept out of the composables so that the contrast can be tested. Only
 * [TranslucentBackground] draws with them.
 *
 * The backdrop is blurred, saturated and *luminosity-compressed*: every colour channel of the
 * content is mapped into a band ([BAND]). A `surface` tint ([TINT]) lies on top. The band is
 * narrowed only as far as the quietest text of a top bar (`onSurfaceVariant`, 4.5:1), the labels of
 * the tabs (4.5:1) and the selected tab's pill (3:1) need it to keep their contrast over whatever
 * lies behind (TranslucentMaterialTest). The tab bar's edge is decoration ([edgeColor]).
 */
object TranslucentMaterial {
    /**
     * Blur radius of the backdrop, dp (Android's blur radius; converted to px): text behind a bar
     * is a smudge that does not compete with the bar's own.
     */
    const val BLUR_RADIUS_DP = 30f

    /** Saturation boost, so colours under the material stay lively after the blur. */
    const val SATURATION = 1.6f

    /**
     * The share of the brightness range that the content keeps. The light theme lifts it by the
     * rest, so white stays white; the dark theme does not, so black stays black. It keeps a
     * subtitle at least 4.51:1 from the bar over every content; at 0.75 Calm's falls to 4.47:1.
     */
    const val BAND = 0.74f

    /**
     * Opacity of the milky `surface` tint: 35 % of the backdrop's light comes through. A lighter
     * tint needs a narrower [BAND], which greys the content.
     */
    const val TINT = 0.65f

    /**
     * How far the floating tab bar's edge goes from `outline` (0) to `outlineVariant` (1):
     * [edgeColor].
     */
    const val EDGE_BLEND = 0.65f

    /**
     * The floating tab bar's edge from the scheme's [outline] and [outlineVariant]: a quiet line,
     * [EDGE_BLEND] of the way to the second. It is decoration, since labels, icons and the pill
     * say what the tabs are, so it has no 3:1 to reach: it is about 2.2:1 (light) and 2.9:1 (dark)
     * from a plain page and at least 1.3:1 from the bar or from the content beside it, whatever
     * that is. With the system's high contrast settings the bar is opaque and has the strong edge
     * of cards instead (`SaltboardTheme.cardBorder`).
     */
    fun edgeColor(outline: Color, outlineVariant: Color): Color =
        lerp(outline, outlineVariant, EDGE_BLEND)

    /**
     * The colour matrix of the backdrop: [SATURATION] followed by the luminosity [BAND], as a 4×5
     * matrix in `android.graphics.ColorMatrix` layout (row-major R, G, B, A; the fifth column is an
     * offset in 0..255).
     */
    fun backdropMatrix(dark: Boolean): FloatArray {
        val lift = if (dark) 0f else 1 - BAND
        // Rec. 709 luma weights, as ColorMatrix.setSaturation uses.
        val weights = floatArrayOf(0.213f, 0.715f, 0.072f)
        val matrix = FloatArray(20)
        for (row in 0..2) {
            for (col in 0..2) {
                val saturated = weights[col] * (1 - SATURATION) + if (row == col) SATURATION else 0f
                matrix[row * 5 + col] = saturated * BAND
            }
            matrix[row * 5 + 4] = lift * 255f
        }
        matrix[18] = 1f
        return matrix
    }
}
