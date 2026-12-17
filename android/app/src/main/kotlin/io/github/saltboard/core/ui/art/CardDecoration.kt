// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

/**
 * A decoration drawn inside a card, behind its content (design.md §10, docs/ux-art.md §6): along
 * its bottom edge, or for [NightSky] also in its top end corner. Each variant owns the bottom
 * inset it needs, so a card's padding (and its skeleton's) always follows the variant it shows.
 *
 * **Adding a variant:** add an implementation here with its [bottomInsetDp] (pure, unit-tested),
 * draw it in `Modifier.cardDecoration` (`CardWave.kt`, one `when` branch: the `when` is
 * exhaustive, so the compiler points at it), and pick it in [CardDecorationStrategy] or pass it
 * directly from the card. Keep it non-informational: no text or data may sit on it. A new sport
 * band is a scene in `design/card-bands/bands.py` (regenerate `CardBandData.kt`), a
 * [SportBandKind] entry and a line in [CardDecorationStrategy.sportBandFor].
 */
sealed interface CardDecoration {
    /**
     * Bottom inset (dp) the decoration adds below content that already has
     * [contentBottomPaddingDp] of bottom padding, on a card [cardWidthDp] wide, so no text or data
     * ever overlaps it. 0 when the card stays plain.
     */
    fun bottomInsetDp(cardWidthDp: Float, contentBottomPaddingDp: Float): Float

    /** A plain card: nothing drawn, no inset. */
    data object None : CardDecoration {
        override fun bottomInsetDp(cardWidthDp: Float, contentBottomPaddingDp: Float): Float = 0f
    }

    /**
     * The tonal surf wave (card wave) in the given [size]. The list-row wave
     * ([CardWaveSize.Row]) is a faint translucent strip inside the row's own bottom padding, so
     * it adds no inset.
     */
    data class Wave(val size: CardWaveSize) : CardDecoration {
        override fun bottomInsetDp(cardWidthDp: Float, contentBottomPaddingDp: Float): Float =
            if (size == CardWaveSize.Row) {
                0f
            } else {
                cardWaveInsetDp(cardWidthDp, size, contentBottomPaddingDp)
            }
    }

    /**
     * A sport band (docs/ux-art.md §6.2): the card wave with a small scene of [kind] on it
     * (a rider behind a boat, under a kite or on a curling wave), taller than the wave so the
     * figure fits; its inset clears the scene's highest point.
     */
    data class SportBand(val kind: SportBandKind) : CardDecoration {
        override fun bottomInsetDp(cardWidthDp: Float, contentBottomPaddingDp: Float): Float =
            cardBandInsetDp(cardWidthDp, kind, contentBottomPaddingDp)
    }

    /**
     * The snow ridge of the winter sports (docs/ux-art.md §8.1, `CardSnowRidge.kt`): a far
     * mountain ridge with snow caps and a near snow drift, as tall as the stats wave. Waves stay
     * for the water sports.
     */
    data object SnowRidge : CardDecoration {
        override fun bottomInsetDp(cardWidthDp: Float, contentBottomPaddingDp: Float): Float =
            cardSnowRidgeInsetDp(cardWidthDp, contentBottomPaddingDp)
    }

    /**
     * The night sky of a sleep card (docs/ux-art.md §6.4, `CardNightSky.kt`): a tonal crescent
     * moon with three small stars in the top end corner and a calm night swell inside the
     * content's bottom padding. It adds no inset, so the card keeps its size with Illustrations
     * on or off; tonal, so text may pass over the moon at a large font.
     */
    data object NightSky : CardDecoration {
        override fun bottomInsetDp(cardWidthDp: Float, contentBottomPaddingDp: Float): Float = 0f
    }
}

/** Picks the decoration of cards that belong to an activity. Pure, so the rules are unit-tested. */
object CardDecorationStrategy {
    /**
     * The activity stats card, with "Surf art" on: a water sport
     * ([SportMotif.isWater]) gets the wave by default, and wakesurf, wakeboard, kitesurf and surf
     * get their own sport band instead ([sportBandFor]); a snow sport ([SportMotif.isWinter])
     * gets the snow ridge (docs/ux-art.md §8.1); a walk, run, ride, swim, court or gym
     * session gets a plain card. A water sport that already shows the illustrated header card
     * ([showsHeaderCard], no GPS) stays plain: one art element per screen
     * (docs/ux-art.md §6).
     */
    fun forActivityStats(
        motif: SportMotif?,
        surfArt: Boolean,
        showsHeaderCard: Boolean,
    ): CardDecoration {
        if (!surfArt || showsHeaderCard || motif == null) return CardDecoration.None
        if (motif.isWinter) return CardDecoration.SnowRidge
        if (!motif.isWater) return CardDecoration.None
        val band = sportBandFor(motif) ?: return CardDecoration.Wave(CardWaveSize.Stats)
        return CardDecoration.SportBand(band)
    }

    /**
     * An activity list row (Activities tab, Today, Week and Month lists): the
     * faint row wave for a water sport ([SportMotif.isWater]) with "Surf art" on, a plain row
     * otherwise. Never a figure: a picture would break the list's rhythm.
     */
    fun forActivityRow(motif: SportMotif?, surfArt: Boolean): CardDecoration =
        if (surfArt && motif?.isWater == true) {
            CardDecoration.Wave(CardWaveSize.Row)
        } else {
            CardDecoration.None
        }

    /**
     * The sport band of [motif], or null for the plain wave. Wingfoil keeps the wave: its
     * hand-held wing is not a kite on lines, and a kite picture would be wrong for it; windsurf,
     * SUP and waterski keep it too (four sport pictures in all).
     */
    fun sportBandFor(motif: SportMotif): SportBandKind? = when (motif) {
        SportMotif.Wakesurf -> SportBandKind.Wakesurf
        SportMotif.Wakeboard -> SportBandKind.Wakeboard
        SportMotif.Kitesurf -> SportBandKind.Kite
        SportMotif.Surf -> SportBandKind.Surf
        else -> null
    }
}
