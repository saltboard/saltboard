// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import androidx.compose.runtime.Immutable

/*
 * Pure geometry and colour rules of the sport bands (design.md §10, docs/ux-art.md §6.2): the
 * picture at the bottom of a wakesurf, wakeboard, kite or surf session's stats card. A band is the
 * card wave plus a small generated scene (CardBandData.kt, from design/card-bands/), kept out
 * of the drawing code so it can be unit-tested. Lengths are in dp.
 */

/** Which picture a [CardDecoration.SportBand] shows. */
enum class SportBandKind {
    /** A wake boat and, behind its stern, the surfer riding the wake (ropeless). */
    Wakesurf,

    /** A boat towing the rider, who is in the air above the wake holding the handle. */
    Wakeboard,

    /** A kite in the sky, its lines down to the rider slightly in the air. */
    Kite,

    /** A rider on the face of a wave whose lip curls over. */
    Surf,
}

/**
 * The colour role of a band shape: the three wave tones and the foam of the card wave
 * ([cardWaveColors]), the figure's ink and an accent (the kite canopy). Roles, not colours, so
 * the band follows light, dark and dynamic colour like the wave.
 */
enum class BandRole { Back, Middle, Front, Foam, Ink, Accent }

/** One filled shape of a band scene: SVG path data in the scene's viewport and its role. */
@Immutable
internal class CardBandLayer(val d: String, val role: BandRole)

/**
 * A band scene in a [width] × [CARD_BAND_VIEWPORT_HEIGHT] viewport. [groupLeft]..[groupRight]
 * (viewport units) is the scene's group (boat, rope, rider, kite, wake crest), which is centred on
 * the card ([cardBandLeftDp]). Shapes may reach past the viewport's sides
 * (water running out to the card edge).
 */
@Immutable
internal class CardBandArt(
    val width: Float,
    val groupLeft: Float,
    val groupRight: Float,
    val layers: List<CardBandLayer>,
)

/** Every band scene, built once (the path strings are long; layout and drawing read them often). */
private val cardBandArts: Map<SportBandKind, CardBandArt> by lazy {
    SportBandKind.entries.associateWith { generatedCardBandArt(it) }
}

/** The scene of [kind]'s band (generated into CardBandData.kt by design/card-bands/gen_kt.py). */
internal fun cardBandArt(kind: SportBandKind): CardBandArt = cardBandArts.getValue(kind)

/** Height of a band scene's viewport, in its own units: the whole band. */
const val CARD_BAND_VIEWPORT_HEIGHT = 100f

/** Band height as a share of the card width, clamped to [CARD_BAND_MIN_DP]..[CARD_BAND_MAX_DP]. */
const val CARD_BAND_WIDTH_RATIO = 0.13f

/** Lowest band height: a 328 dp card (360 dp phone) still gets a readable rider (about 17 dp). */
const val CARD_BAND_MIN_DP = 46f

/** Highest band height: wide cards get more water to the sides, not a bigger figure. */
const val CARD_BAND_MAX_DP = 60f

/** Share of the band (from its bottom) the wave layers fill; the figure stands above it. */
const val CARD_BAND_WATER_FRACTION = 0.46f

/** Height (dp) of the band on a card [cardWidthDp] wide (about 49 dp on a 380 dp card). */
fun cardBandHeightDp(cardWidthDp: Float): Float =
    (cardWidthDp * CARD_BAND_WIDTH_RATIO).coerceIn(CARD_BAND_MIN_DP, CARD_BAND_MAX_DP)

/** Height (dp) of the band's water: the card wave layers, scaled to this height. */
fun cardBandWaterDp(cardWidthDp: Float): Float =
    cardBandHeightDp(cardWidthDp) * CARD_BAND_WATER_FRACTION

/**
 * Bottom inset (dp) the band of [kind] adds on top of the content's own bottom padding
 * ([contentBottomPaddingDp]) so the content ends [CARD_WAVE_CLEARANCE_DP] above the highest
 * point of its scene (the kite, the boat's tower, the rider's head); 0 when the padding is
 * already enough. The scene's top comes from the generator ([cardBandArtTop]).
 */
fun cardBandInsetDp(cardWidthDp: Float, kind: SportBandKind, contentBottomPaddingDp: Float): Float {
    val band = cardBandHeightDp(cardWidthDp)
    val top = cardBandArtTop(kind) / CARD_BAND_VIEWPORT_HEIGHT
    val needed = band * (1f - top) + CARD_WAVE_CLEARANCE_DP
    return (needed - contentBottomPaddingDp).coerceAtLeast(0f)
}

/** Gap (dp) the band's group keeps from the card's start and end edges. */
const val CARD_BAND_SIDE_DP = 12f

/**
 * Start (dp from the card's start edge) of [kind]'s viewport, so that its group (boat, rope,
 * rider, kite, wake crest) is centred on the card, but kept
 * [CARD_BAND_SIDE_DP] inside the card's edges so the figure is never cut by an edge or corner.
 */
fun cardBandLeftDp(cardWidthDp: Float, kind: SportBandKind): Float {
    val art = cardBandArt(kind)
    val s = cardBandHeightDp(cardWidthDp) / CARD_BAND_VIEWPORT_HEIGHT
    val g0 = art.groupLeft * s
    val g1 = art.groupRight * s
    val left = cardWidthDp / 2f - (g0 + g1) / 2f
    val min = CARD_BAND_SIDE_DP - g0
    val max = cardWidthDp - CARD_BAND_SIDE_DP - g1
    return if (min <= max) left.coerceIn(min, max) else left
}

/** Centre (dp from the card's start edge) of [kind]'s group on a card [cardWidthDp] wide. */
fun cardBandGroupCenterDp(cardWidthDp: Float, kind: SportBandKind): Float {
    val art = cardBandArt(kind)
    val s = cardBandHeightDp(cardWidthDp) / CARD_BAND_VIEWPORT_HEIGHT
    return cardBandLeftDp(cardWidthDp, kind) + (art.groupLeft + art.groupRight) / 2f * s
}

/**
 * Contrast of the figure's ink against the front wave layer it stands on (`primary` ink, at
 * 5.6:1 / 7.0:1 against the card, is too strong). 3.1:1 keeps the WCAG
 * 1.4.11 minimum for a graphic object (3:1) against the front layer and, since the other layers
 * are closer to the card, against every wave tone and the card (about 5.3:1 light, 5.6:1 dark).
 */
const val CARD_BAND_INK_ON_FRONT = 3.1f

/**
 * Share of neutral grey mixed into the front wave colour before it is toned into the ink: a calm,
 * deeper (light) or lighter (dark) shade of the water instead of a saturated accent.
 */
const val CARD_BAND_INK_GREY = 0.35f

/** Mid grey the ink is softened with ([CARD_BAND_INK_GREY]). */
private const val INK_NEUTRAL = 0xFF808080.toInt()

/** Contrast of the accent (the kite canopy, always over the plain card) against the card, light. */
const val CARD_BAND_ACCENT_LIGHT = 3.4f

/** Dark-theme accent contrast against the card. */
const val CARD_BAND_ACCENT_DARK = 3.6f

/**
 * [toneToContrast] against [card] (any base colour), then, if clipping kept it short of
 * [target] (a source with an empty channel), blended towards white ([lighter]) or black in small
 * steps until it gets there.
 */
internal fun reachContrast(
    source: Int,
    card: Int,
    target: Float,
    lighter: Boolean,
    fallback: Int,
): Int {
    val toned = toneToContrast(source, card, target, lighter, fallback)
    val end = if (lighter) 0xFFFFFFFF.toInt() else 0xFF000000.toInt()
    var out = toned
    var t = 0f
    while (contrastRatio(out, card) < target && t < 1f) {
        t += 0.02f
        out = blendArgb(toned, end, t.coerceAtMost(1f))
    }
    return out
}

/**
 * The opaque colours of a band, indexed by [BandRole.ordinal]: the card wave's three layers and
 * foam ([cardWaveColors]), the ink (the front layer, [CARD_BAND_INK_GREY] grey, toned to
 * [CARD_BAND_INK_ON_FRONT] against the front layer: darker in light, lighter in dark) and the
 * accent (`tertiary` toned to [CARD_BAND_ACCENT_LIGHT] / [CARD_BAND_ACCENT_DARK]).
 */
fun cardBandColors(roles: CardWaveRoles, dark: Boolean): List<Int> {
    val wave = cardWaveColors(roles, dark)
    val front = wave[BandRole.Front.ordinal]
    val ink = reachContrast(
        blendArgb(front, INK_NEUTRAL, CARD_BAND_INK_GREY),
        front,
        CARD_BAND_INK_ON_FRONT,
        lighter = dark,
        fallback = roles.primary,
    )
    val accent = reachContrast(
        roles.tertiary,
        roles.card,
        if (dark) CARD_BAND_ACCENT_DARK else CARD_BAND_ACCENT_LIGHT,
        lighter = dark,
        fallback = roles.primary,
    )
    return wave + ink + accent
}
