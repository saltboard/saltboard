// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

/*
 * Pure layout and colour rules of the illustrated header card of a water sport without GPS
 * (docs/ux-art.md §6.3), kept out of SportHeaderCard so they can be unit-tested. Lengths are
 * in dp unless a name says otherwise; the colours come from the art generator (SportArtData.kt).
 */

/** Height of the scene at the top of the card; it keeps this height at any font scale. */
const val SPORT_HEADER_SCENE_DP = 136f

/** Height of the text area under the scene at the default font scale (the card is 208 dp). */
const val SPORT_HEADER_TEXT_DP = 72f

/** The scrim starts this far above the text area, over the scene's nearest waves. */
const val SPORT_HEADER_SCRIM_LEAD_DP = 32f

/** Scrim opacity at the card's bottom edge. */
const val SPORT_HEADER_SCRIM_ALPHA = 0.72f

/** Where (fraction of the scrim height) the scrim reaches 70 % of [SPORT_HEADER_SCRIM_ALPHA]. */
const val SPORT_HEADER_SCRIM_KNEE = 0.45f

/** Empty sky (viewport units) cut from the top of most scenes. */
const val SPORT_HEADER_SKY_CROP = 40f

/**
 * Viewport rows cut from the top of [motif]'s scene in the header card: the empty sky, except for
 * the kite, sail and wing, which must stay whole.
 */
fun sportHeaderCropTop(motif: SportMotif): Float = when (motif) {
    SportMotif.Kitesurf, SportMotif.Windsurf, SportMotif.Wingfoil -> 0f
    else -> SPORT_HEADER_SKY_CROP
}

/**
 * Horizontal nudge (viewport units, see [SportArt]'s `nudgeX`) of [motif]'s scene in the narrow
 * header crop, so the rider stays in view next to the boat or kite.
 */
fun sportHeaderNudgeX(motif: SportMotif): Float = when (motif) {
    SportMotif.Wakeboard -> 20f
    SportMotif.Kitesurf -> 10f
    else -> 0f
}

/** Opacity of the sea-ink scrim at [fraction] (0 = its top, 1 = the card's bottom edge). */
fun sportHeaderScrimAlpha(fraction: Float): Float {
    val f = fraction.coerceIn(0f, 1f)
    val knee = SPORT_HEADER_SCRIM_ALPHA * 0.7f
    return if (f <= SPORT_HEADER_SCRIM_KNEE) {
        knee * f / SPORT_HEADER_SCRIM_KNEE
    } else {
        val rest = (f - SPORT_HEADER_SCRIM_KNEE) / (1f - SPORT_HEADER_SCRIM_KNEE)
        knee + (SPORT_HEADER_SCRIM_ALPHA - knee) * rest
    }
}

/**
 * The flat sea under the scene (the scenes' nearest wave band, `w4`), opaque ARGB; [water] is the
 * local scene's water palette (docs/ux-art.md §7), null for the tropical sea.
 */
fun sportHeaderSea(dark: Boolean, water: SceneWater? = null): Int = when (water) {
    null -> if (dark) SCENE_SEA_DARK else SCENE_SEA_LIGHT
    else -> sceneWaterSea(water, dark)
}.toInt()

/** The scrim's sea-ink colour, opaque ARGB (its opacity is [sportHeaderScrimAlpha]). */
fun sportHeaderScrim(dark: Boolean): Int =
    (if (dark) SCENE_SCRIM_DARK else SCENE_SCRIM_LIGHT).toInt()

/** Title ink, the same in both themes (the text area is dark sea in both). */
val SPORT_HEADER_INK: Int = SCENE_INK.toInt()

/** Date and attribution ink. */
val SPORT_HEADER_INK_SECONDARY: Int = SCENE_INK_SECONDARY.toInt()

/**
 * The lightest pixel behind the header text for a text area [textDp] tall: the top of the text
 * area, where the scrim is weakest, over the flat sea. The scrim spans the text area plus
 * [SPORT_HEADER_SCRIM_LEAD_DP] above it.
 */
fun sportHeaderTextBackground(
    dark: Boolean,
    textDp: Float = SPORT_HEADER_TEXT_DP,
    water: SceneWater? = null,
): Int {
    val scrimH = textDp + SPORT_HEADER_SCRIM_LEAD_DP
    val alpha = sportHeaderScrimAlpha(SPORT_HEADER_SCRIM_LEAD_DP / scrimH)
    return blendArgb(sportHeaderSea(dark, water), sportHeaderScrim(dark), alpha)
}
