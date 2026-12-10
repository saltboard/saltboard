// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

/*
 * Pure geometry and colour rules of the card wave (docs/ux-art.md §6.1), kept out of the drawing code so they can be unit-tested. Lengths are in dp.
 */

/**
 * How big the wave is on a kind of card. The band height is [widthRatio] of the card width,
 * clamped to [minDp]..[maxDp], so a wide card gets a taller swell but never a wall of water.
 */
enum class CardWaveSize(val widthRatio: Float, val minDp: Float, val maxDp: Float) {
    /** The Today hero card: about 28 dp on a 380 dp card, 24..32 dp. */
    Hero(widthRatio = 0.075f, minDp = 24f, maxDp = 32f),

    /** The activity stats card: a little lower (its tiles are denser), 20..26 dp. */
    Stats(widthRatio = 0.06f, minDp = 20f, maxDp = 26f),

    /**
     * An activity list row of a water sport (a delicate wave background on
     * the list row): a very faint, low band, 10..12 dp, inside the row's bottom padding; two
     * translucent layers ([cardWaveRowColors]), no foam, no roll-in.
     */
    Row(widthRatio = 0.03f, minDp = 10f, maxDp = 12f),
}

/** Height (dp) of the wave band on a card [cardWidthDp] wide. */
fun cardWaveHeightDp(cardWidthDp: Float, size: CardWaveSize): Float =
    (cardWidthDp * size.widthRatio).coerceIn(size.minDp, size.maxDp)

/** Gap (dp) between the last line of the card's content and the highest crest. */
const val CARD_WAVE_CLEARANCE_DP = 6f

/**
 * Bottom inset (dp) the wave adds on top of the content's own bottom padding
 * ([contentBottomPaddingDp]) so the content ends [CARD_WAVE_CLEARANCE_DP] above the highest
 * crest; 0 when the padding is already enough.
 */
fun cardWaveInsetDp(cardWidthDp: Float, size: CardWaveSize, contentBottomPaddingDp: Float): Float {
    val needed = cardWaveHeightDp(cardWidthDp, size) * (1f - cardWaveHighestCrest()) +
        CARD_WAVE_CLEARANCE_DP
    return (needed - contentBottomPaddingDp).coerceAtLeast(0f)
}

/**
 * One layer of the wave, all as fractions so the composition looks the same on any card:
 * [baseline] and [amplitude] of the band height (baseline measured down from the band top),
 * [wavelength] of the card width, [phase] in radians.
 */
internal data class CardWaveLayer(
    val baseline: Float,
    val amplitude: Float,
    val wavelength: Float,
    val phase: Float,
)

/**
 * Weight of the second harmonic. `cos θ + h·cos 2θ` is a Stokes-like swell: crests are higher and
 * sharper, troughs flatter, the bold organic curve M3E asks for instead of a plain sine.
 */
internal const val CARD_WAVE_HARMONIC = 0.3f

/** Highest value of the swell shape `cos θ + h·cos 2θ` (at θ = 0). */
private const val SWELL_MAX = 1f + CARD_WAVE_HARMONIC

/** The three layers, back to front: long far swell, middle swell, short near swell. */
internal val CardWaveLayers: List<CardWaveLayer> = listOf(
    CardWaveLayer(baseline = 0.36f, amplitude = 0.24f, wavelength = 0.70f, phase = 0.6f),
    CardWaveLayer(baseline = 0.56f, amplitude = 0.20f, wavelength = 0.52f, phase = 2.4f),
    CardWaveLayer(baseline = 0.76f, amplitude = 0.15f, wavelength = 0.38f, phase = 4.3f),
)

/** Upward swell (−0.72..1.3) of [layer] at [x] (dp) on a card [widthDp] wide. */
private fun swell(layer: CardWaveLayer, x: Float, widthDp: Float): Float {
    val theta = 2f * PI.toFloat() * x / (layer.wavelength * widthDp) + layer.phase
    return cos(theta) + CARD_WAVE_HARMONIC * cos(2f * theta)
}

/**
 * Depth (fraction of the band height, 0 = band top) of [layer]'s surface at [x] dp from the
 * card's start edge on a card [widthDp] wide.
 */
internal fun cardWaveY(layer: CardWaveLayer, x: Float, widthDp: Float): Float =
    layer.baseline - layer.amplitude * swell(layer, x, widthDp)

/** The highest crest of any layer, as a fraction of the band height below its top (≥ 0). */
internal fun cardWaveHighestCrest(): Float =
    CardWaveLayers.minOf { it.baseline - it.amplitude * SWELL_MAX }

/**
 * The card's colour roles the wave is painted from (ARGB). [tertiary] only paints the accent of
 * the sport bands ([cardBandColors]); it defaults to [primary] where no band is drawn.
 */
data class CardWaveRoles(
    val card: Int,
    val primary: Int,
    val primaryContainer: Int,
    val tertiaryContainer: Int,
    val tertiary: Int = primary,
)

/**
 * Target contrast (WCAG ratio against the card) per layer, back to front, light theme: the layers
 * are darker than the card. The wave is decoration, so WCAG 1.4.11 sets no minimum; the targets
 * make three clearly visible steps, and the front cap keeps `onSurfaceVariant` text ≥ 4.5:1 on
 * it, should a font scale ever push text onto the wave.
 */
val CardWaveTargetsLight: List<Float> = listOf(1.15f, 1.38f, 1.70f)

/**
 * Dark-theme targets, designed for night water rather than scaled from light: the layers are
 * lighter than the card, deeper at the back and lighter towards the front, each keeping its
 * role's hue ([toneToContrast]), so the band never turns into grey mud.
 */
val CardWaveTargetsDark: List<Float> = listOf(1.20f, 1.45f, 1.80f)

/**
 * Contrast of the dark-theme foam line against the card: a calm, slightly luminous crest
 * (about 1.17:1 against the front layer), never a glow.
 */
const val CARD_WAVE_FOAM_TARGET_DARK = 2.2f

/** Share of white in the light-theme foam line over the front layer: a pale rim on the crest. */
const val CARD_WAVE_FOAM_WHITE_LIGHT = 0.55f

/** Below this relative luminance a colour has no usable hue to scale ([toneToContrast]). */
private const val MIN_SOURCE_LUMINANCE = 0.002

private fun toLinear(channel: Int): Double {
    val s = channel / 255.0
    return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
}

private fun toSrgb(linear: Double): Int {
    val x = linear.coerceIn(0.0, 1.0)
    val s = if (x <= 0.0031308) x * 12.92 else 1.055 * x.pow(1.0 / 2.4) - 0.055
    return (s * 255.0).roundToInt().coerceIn(0, 255)
}

/**
 * [source] with its linear RGB scaled by one factor until its contrast against [card] is
 * [target]: lighter than the card when [lighter] (dark theme), darker otherwise. Scaling linear
 * light keeps the chromaticity, so the hue and saturation of the role survive (blending towards a
 * grey card would wash them out); channels clip at white. A near-black [source] is replaced by
 * [fallback].
 */
internal fun toneToContrast(
    source: Int,
    card: Int,
    target: Float,
    lighter: Boolean,
    fallback: Int,
): Int {
    val src = if (relativeLuminance(source) < MIN_SOURCE_LUMINANCE) fallback else source
    val lc = relativeLuminance(card)
    val goal = if (lighter) target * (lc + 0.05) - 0.05 else (lc + 0.05) / target - 0.05
    val channels = intArrayOf(16, 8, 0).map { toLinear((src shr it) and 0xFF) }
    fun scaled(k: Double): Int {
        val r = toSrgb(channels[0] * k)
        val g = toSrgb(channels[1] * k)
        val b = toSrgb(channels[2] * k)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    var lo = 0.0
    var hi = 1.0
    while (relativeLuminance(scaled(hi)) < goal && hi < 1e4) hi *= 2
    repeat(40) {
        val mid = (lo + hi) / 2
        if (relativeLuminance(scaled(mid)) < goal) lo = mid else hi = mid
    }
    return scaled(hi)
}

/**
 * The opaque colours of the wave: the three layers back to front, then the foam line on the front
 * crest. Layers: `tertiaryContainer` (far water), `primaryContainer` (middle and front), each
 * toned to its target ([CardWaveTargetsLight] / [CardWaveTargetsDark]) with its hue kept, so the
 * hue follows dynamic colour and the strength is the same in every scheme. Foam: in dark the
 * front layer mixed with `primary` and toned to [CARD_WAVE_FOAM_TARGET_DARK]; in light the front
 * layer mixed with white ([CARD_WAVE_FOAM_WHITE_LIGHT]).
 */
fun cardWaveColors(roles: CardWaveRoles, dark: Boolean): List<Int> {
    val targets = if (dark) CardWaveTargetsDark else CardWaveTargetsLight
    val sources = listOf(roles.tertiaryContainer, roles.primaryContainer, roles.primaryContainer)
    val layers = sources.mapIndexed { i, source ->
        toneToContrast(source, roles.card, targets[i], lighter = dark, fallback = roles.primary)
    }
    val front = layers.last()
    val foam = if (dark) {
        toneToContrast(
            blendArgb(front, roles.primary, 0.5f),
            roles.card,
            CARD_WAVE_FOAM_TARGET_DARK,
            lighter = true,
            fallback = roles.primary,
        )
    } else {
        blendArgb(front, 0xFFFFFFFF.toInt(), CARD_WAVE_FOAM_WHITE_LIGHT)
    }
    return layers + foam
}

/**
 * Target contrast (against the row) of the row wave's back layer and of its front layer over the
 * back, light theme: clearly fainter than the stats card's wave (1.15 / 1.70), so the row reads
 * as a list row with a hint of water, never as a picture.
 */
val CardWaveRowTargetsLight: List<Float> = listOf(1.10f, 1.22f)

/** Dark-theme row targets (night water is a little lighter than the row, still faint). */
val CardWaveRowTargetsDark: List<Float> = listOf(1.14f, 1.30f)

/** The layers of [CardWaveLayers] the row wave draws: the far swell and the near one. */
internal val CardWaveRowLayers: List<CardWaveLayer> = listOf(CardWaveLayers[0], CardWaveLayers[2])

/**
 * The row wave's two layers, back then front, as (opaque colour, alpha) to draw *over* the row
 * (translucent, so anything in the strip stays visible): the card wave's back and front tones
 * ([cardWaveColors]), each at the alpha that lands its target ([CardWaveRowTargetsLight] /
 * [CardWaveRowTargetsDark]) against what is under it: the row for the back layer, the back layer
 * over the row for the front one.
 */
fun cardWaveRowColors(roles: CardWaveRoles, dark: Boolean): List<Pair<Int, Float>> {
    val wave = cardWaveColors(roles, dark)
    val targets = if (dark) CardWaveRowTargetsDark else CardWaveRowTargetsLight
    val back = wave[0]
    val front = wave[2]
    val backAlpha = alphaForContrast(roles.card, back, roles.card, targets[0])
    val underFront = blendArgb(roles.card, back, backAlpha)
    val frontAlpha = alphaForContrast(underFront, front, roles.card, targets[1])
    return listOf(back to backAlpha, front to frontAlpha)
}

/**
 * The alpha (0..1) at which [over] composited on [base] reaches [target] contrast against
 * [reference]; 1 when even the opaque colour stays below it.
 */
internal fun alphaForContrast(base: Int, over: Int, reference: Int, target: Float): Float {
    if (contrastRatio(blendArgb(base, over, 1f), reference) < target) return 1f
    var lo = 0f
    var hi = 1f
    repeat(30) {
        val mid = (lo + hi) / 2f
        if (contrastRatio(blendArgb(base, over, mid), reference) < target) lo = mid else hi = mid
    }
    return hi
}
