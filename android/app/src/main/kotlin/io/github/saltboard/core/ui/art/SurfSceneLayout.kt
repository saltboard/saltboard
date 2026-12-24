// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Pure layout and colour rules of the surf scenes (docs/ux-art.md), kept out of the drawing code so they can be
 * unit-tested. Lengths are in dp unless a name says px. The generator (design/surf-scene/surf_scene.py)
 * mirrors these numbers in its previews; keep both in step.
 */

/** How a scene is painted (ux-art.md §1). */
enum class SurfArtMode {
    /** The fixed surf palette; only where no text overlaps it (or in a declared text-safe zone). */
    Full,

    /** `primary` at low alpha over `surface`: follows dynamic colour and may sit behind text. */
    Tonal,
}

/** The scene placements (ux-art.md §2), each with its own composition. */
enum class SurfSceneVariant(internal val spec: SurfSceneSpec) {
    /** Login, full-bleed above the sheet: horizon at 79 %, sun centre-left, island and a 130 dp palm at 80 %. */
    Login(
        SurfSceneSpec(
            SurfArtMode.Full,
            horizon = 0.79f,
            sunX = 0.36f,
            islandX = 0.80f,
            palmDp = 130f,
        ),
    ),

    /** Login with the keyboard open: a 250 dp header, lower horizon, 76 dp palm. */
    LoginCompact(
        SurfSceneSpec(
            SurfArtMode.Full,
            horizon = 0.70f,
            sunX = 0.36f,
            islandX = 0.80f,
            palmDp = 76f,
        ),
    ),

    /** Empty states: a 300 x 160 dp postcard. */
    Postcard(
        SurfSceneSpec(
            SurfArtMode.Full,
            horizon = 0.66f,
            sunX = 0.68f,
            islandX = 0.24f,
            palmDp = 70f,
        ),
    ),

    /**
     * The steps card of Today: a 112 x 120 dp window with a round top at the card's bottom end
     * corner, beside the number and never under text. The island stands near the middle, where
     * the round top leaves the palm's leaves whole, and the sun beside its trunk.
     */
    Hero(
        SurfSceneSpec(
            SurfArtMode.Full,
            horizon = 0.62f,
            sunX = 0.30f,
            islandX = 0.66f,
            palmDp = 60f,
        ),
    ),

    /** Settings, under the last item: 130 dp to the bottom edge. */
    Footer(
        SurfSceneSpec(
            SurfArtMode.Tonal,
            horizon = 0.55f,
            sunX = 0.30f,
            islandX = 0.72f,
            palmDp = 70f,
        ),
    ),

    /** Activities, after the last page: 170 dp. */
    ListEnd(
        SurfSceneSpec(
            SurfArtMode.Tonal,
            horizon = 0.60f,
            sunX = 0.50f,
            islandX = 0.20f,
            palmDp = 80f,
        ),
    ),
    ;

    /** The mode the spec gives this placement. */
    val mode: SurfArtMode get() = spec.mode

    /** Horizon as a fraction of the box height. */
    val horizon: Float get() = spec.horizon

    /** Palm height the spec asks for, in dp (shrunk to fit by [fitPalm] / [loginPalmHeight]). */
    val palmDp: Float get() = spec.palmDp
}

/**
 * Composition of one scene.
 *
 * @property horizon horizon height as a fraction of the box height (0 = top).
 * @property sunX sun centre as a fraction of the width.
 * @property islandX island centre as a fraction of the width.
 * @property palmDp palm height; the motif reaches [SURF_MOTIF_TOP] times this above the horizon.
 */
internal data class SurfSceneSpec(
    val mode: SurfArtMode,
    val horizon: Float,
    val sunX: Float,
    val islandX: Float,
    val palmDp: Float,
)

/** Highest alpha of `primary` any tonal pixel may have (ux-art.md §3). */
const val TONAL_ALPHA_CAP = 0.16f

/** Contrast limits of the strongest tonal pixel against `surface`: 1.3:1 in light, 1.4:1 in dark. */
const val TONAL_CONTRAST_LIMIT_LIGHT = 1.3f
const val TONAL_CONTRAST_LIMIT_DARK = 1.4f

/** Gap between the motif's top and the box top, so leaf tips are never cut off. */
internal const val PALM_TOP_GAP_DP = 4f

/** Gap the Login palm keeps below the tagline baseline (ux-art.md §5.1). */
const val LOGIN_PALM_TEXT_GAP_DP = 24f

/** Below this height the palm is not drawn at all (a stub of a palm looks like a mistake). */
internal const val MIN_PALM_DP = 24f

/**
 * Palm height that keeps the whole motif inside the box: at most [wantedDp], and its leaf tips at least
 * [PALM_TOP_GAP_DP] under the top. 0 when there is no room for [MIN_PALM_DP].
 */
fun fitPalm(wantedDp: Float, horizonDp: Float, motifTop: Float = SURF_MOTIF_TOP): Float {
    val room = (horizonDp - PALM_TOP_GAP_DP) / motifTop
    val palm = min(wantedDp, room)
    return if (palm < MIN_PALM_DP) 0f else palm
}

/**
 * Login palm height: the spec's 130 dp, scaled down (never moved up) so its top stays [LOGIN_PALM_TEXT_GAP_DP] below
 * the tagline baseline at [textBottomDp] (ux-art.md §5.1, §5.3). 0 hides it on very short screens.
 */
fun loginPalmHeight(
    maxDp: Float,
    horizonDp: Float,
    textBottomDp: Float,
    motifTop: Float = SURF_MOTIF_TOP,
): Float {
    val room = (horizonDp - textBottomDp - LOGIN_PALM_TEXT_GAP_DP) / motifTop
    val palm = min(maxDp, room)
    return if (palm < MIN_PALM_DP) 0f else palm
}

/** Sun radius: 12 % of the width for full scenes (smaller when the sky is short), as in the generator. */
internal fun fullSunRadius(widthDp: Float, horizonDp: Float): Float = min(
    widthDp * 0.12f,
    horizonDp * 0.45f,
)

/** Sun radius of tonal scenes: smaller and capped by the band height. */
internal fun tonalSunRadius(widthDp: Float, heightDp: Float): Float = min(
    widthDp * 0.07f,
    heightDp * 0.22f,
)

/** One wave band: its line's baseline [y], amplitude, wavelength (dp) and phase (radians). */
internal data class WaveBand(val y: Float, val amp: Float, val lambda: Float, val phase: Float)

/** Five layered sea bands of full scenes, from the horizon down to the bottom (as in the generator). */
internal fun fullWaveBands(horizonDp: Float, heightDp: Float): List<WaveBand> =
    (0 until 5).map { i ->
        WaveBand(horizonDp + i * (heightDp - horizonDp) / 5.5f, 2f + i, 90f + 30f * i, i * 1.3f)
    }

/** Three sea bands of tonal scenes, 12 dp apart. */
internal fun tonalWaveBands(horizonDp: Float): List<WaveBand> = (0 until 3).map { i ->
    WaveBand(horizonDp + 12f * i, 2.5f, 110f + 30f * i, i.toFloat())
}

/** Wave line of [band] from 10 dp before 0 to 10 dp past [widthDp], every 4 dp: x0, y0, x1, y1, ... (dp). */
internal fun waveLine(band: WaveBand, widthDp: Float, stepDp: Float = 4f): FloatArray {
    val n = ((widthDp + 20f) / stepDp).toInt() + 1
    val out = FloatArray(n * 2)
    for (i in 0 until n) {
        val x = -10f + i * stepDp
        out[2 * i] = x
        out[2 * i + 1] = band.y - band.amp * sin(2f * PI.toFloat() * x / band.lambda + band.phase)
    }
    return out
}

/** Star positions of the dark full sky, as fractions of (width, horizon height). */
internal val SURF_STARS: List<Pair<Float, Float>> = listOf(
    0.08f to 0.1f,
    0.28f to 0.22f,
    0.44f to 0.08f,
    0.6f to 0.3f,
    0.9f to 0.14f,
    0.15f to 0.4f,
    0.82f to 0.42f,
)

// ---------------------------------------------------------------- tonal colours

/** [over] composited at [alpha] (0..1) over the opaque [base], in sRGB like alpha blending; returns opaque ARGB. */
fun blendArgb(base: Int, over: Int, alpha: Float): Int {
    fun ch(c: Int, shift: Int) = (c shr shift) and 0xFF
    fun mix(shift: Int) = (
        ch(
            base,
            shift,
        ) + (ch(over, shift) - ch(base, shift)) * alpha
        ).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}

/** WCAG relative luminance of an ARGB colour (alpha ignored). */
fun relativeLuminance(argb: Int): Double {
    fun lin(c: Int): Double {
        val s = c / 255.0
        return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * lin((argb shr 16) and 0xFF) + 0.7152 * lin((argb shr 8) and 0xFF) +
        0.0722 * lin(argb and 0xFF)
}

/** WCAG contrast ratio of two colours (1..21). */
fun contrastRatio(a: Int, b: Int): Double {
    val la = relativeLuminance(a)
    val lb = relativeLuminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

/**
 * Factor (0..1) for every tonal alpha so the strongest pixel ([TONAL_ALPHA_CAP] of [primary] over [surface]) stays
 * within the contrast limit (1.3:1 light, 1.4:1 dark). 1 for the fallback scheme; below 1 only when a wallpaper scheme
 * has a very strong `primary` (ux-art.md §3: re-check at runtime and scale the alpha down).
 */
fun tonalAlphaScale(primary: Int, surface: Int, dark: Boolean): Float {
    val limit = if (dark) TONAL_CONTRAST_LIMIT_DARK else TONAL_CONTRAST_LIMIT_LIGHT
    fun ok(scale: Float) =
        contrastRatio(blendArgb(surface, primary, TONAL_ALPHA_CAP * scale), surface) <= limit
    if (ok(1f)) return 1f
    var lo = 0f
    var hi = 1f
    repeat(16) {
        val mid = (lo + hi) / 2f
        if (ok(mid)) lo = mid else hi = mid
    }
    return lo
}
