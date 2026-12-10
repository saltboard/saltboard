// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which decoration an activity's stats card gets (design.md §10). */
class CardDecorationStrategyTest {
    private val water = listOf(
        SportMotif.Wakesurf,
        SportMotif.Wakeboard,
        SportMotif.Surf,
        SportMotif.Kitesurf,
        SportMotif.Windsurf,
        SportMotif.Wingfoil,
        SportMotif.Foil,
        SportMotif.Sup,
        SportMotif.Waterski,
    )

    private fun pick(motif: SportMotif?, surfArt: Boolean = true, headerCard: Boolean = false) =
        CardDecorationStrategy.forActivityStats(motif, surfArt, showsHeaderCard = headerCard)

    @Test
    fun fourWaterSportsGetTheirOwnSportBand() {
        assertEquals(CardDecoration.SportBand(SportBandKind.Wakesurf), pick(SportMotif.Wakesurf))
        assertEquals(CardDecoration.SportBand(SportBandKind.Wakeboard), pick(SportMotif.Wakeboard))
        assertEquals(CardDecoration.SportBand(SportBandKind.Kite), pick(SportMotif.Kitesurf))
        assertEquals(CardDecoration.SportBand(SportBandKind.Surf), pick(SportMotif.Surf))
        // Every band kind is reachable from exactly one sport.
        val kinds = water.mapNotNull { CardDecorationStrategy.sportBandFor(it) }
        assertEquals(SportBandKind.entries.toSet(), kinds.toSet())
        assertEquals(kinds.size, kinds.toSet().size)
    }

    @Test
    fun everyOtherWaterSportWithGpsGetsTheWave() {
        // Wingfoil's hand-held wing is not a kite: it keeps the wave, like windsurf, SUP, waterski.
        val waveSports =
            listOf(SportMotif.Windsurf, SportMotif.Wingfoil, SportMotif.Sup, SportMotif.Waterski)
        waveSports.forEach { motif ->
            assertEquals(motif.name, CardDecoration.Wave(CardWaveSize.Stats), pick(motif))
        }
    }

    @Test
    fun garminTypeKeysReachTheirBand() {
        fun band(typeKey: String): CardDecoration {
            val motif = SportMotif.fromTypeKey(typeKey)
            return CardDecorationStrategy.forActivityStats(
                motif,
                surfArt = true,
                showsHeaderCard = false,
            )
        }
        assertEquals(CardDecoration.SportBand(SportBandKind.Wakesurf), band("wakesurfing"))
        assertEquals(CardDecoration.SportBand(SportBandKind.Wakeboard), band("wakeboarding"))
        assertEquals(CardDecoration.SportBand(SportBandKind.Kite), band("kiteboarding_v2"))
        assertEquals(CardDecoration.SportBand(SportBandKind.Surf), band("surfing_v2"))
        assertEquals(CardDecoration.Wave(CardWaveSize.Stats), band("windsurfing_v2"))
        assertEquals(CardDecoration.None, band("running"))
    }

    @Test
    fun everyOtherSportGetsAPlainCard() {
        val others =
            SportMotif.entries - water.toSet() - SportMotif.entries.filter { it.isWinter }.toSet()
        // Walk, run, strength and both swims are not water sports by the isWater rules.
        listOf(
            SportMotif.Walk,
            SportMotif.Run,
            SportMotif.Strength,
            SportMotif.PoolSwim,
            SportMotif.OpenWater,
        ).forEach { check(it in others) }
        (others + listOf(null)).forEach { motif ->
            assertEquals(
                motif?.name,
                CardDecoration.None,
                pick(motif),
            )
        }
    }

    @Test
    fun noWaveOrBandWithSurfArtOffOrNextToTheHeaderCard() {
        water.forEach { motif ->
            assertEquals(
                CardDecoration.None,
                pick(motif, surfArt = false),
            )
            assertEquals(
                CardDecoration.None,
                pick(motif, headerCard = true),
            )
        }
    }

    @Test
    fun insetFollowsTheVariant() {
        assertEquals(0f, CardDecoration.None.bottomInsetDp(380f, 8f), 0f)
        assertEquals(0f, CardDecoration.None.bottomInsetDp(900f, 0f), 0f)
        val wave = CardDecoration.Wave(CardWaveSize.Stats)
        assertEquals(
            cardWaveInsetDp(380f, CardWaveSize.Stats, 8f),
            wave.bottomInsetDp(380f, 8f),
            0f,
        )
        assertTrue(wave.bottomInsetDp(380f, 8f) > 0f)
        SportBandKind.entries.forEach { kind ->
            val band = CardDecoration.SportBand(kind)
            assertEquals(
                cardBandInsetDp(380f, kind, 8f),
                band.bottomInsetDp(380f, 8f),
                0f,
            )
            // A band is a picture: it needs more room than the plain wave.
            assertTrue(band.bottomInsetDp(380f, 8f) > wave.bottomInsetDp(380f, 8f))
        }
    }

    @Test
    fun listRowsGetTheFaintWaveOnlyForWaterSportsWithSurfArt() {
        SportMotif.entries.forEach { motif ->
            val expected = if (motif in water) {
                CardDecoration.Wave(CardWaveSize.Row)
            } else {
                CardDecoration.None
            }
            assertEquals(motif.name, expected, CardDecorationStrategy.forActivityRow(motif, true))
            assertEquals(
                motif.name,
                CardDecoration.None,
                CardDecorationStrategy.forActivityRow(motif, false),
            )
        }
        assertEquals(CardDecoration.None, CardDecorationStrategy.forActivityRow(null, true))
        // Inside the row's own padding: the row keeps its height.
        assertEquals(0f, CardDecoration.Wave(CardWaveSize.Row).bottomInsetDp(380f, 0f), 0f)
    }

    @Test
    fun snowSportsGetTheSnowRidgeNotAWave() {
        val winter = SportMotif.entries.filter { it.isWinter }
        assertTrue(SportMotif.AlpineSki in winter && SportMotif.Snowboard in winter)
        winter.forEach { motif ->
            assertEquals(motif.name, CardDecoration.SnowRidge, pick(motif))
            assertEquals(
                motif.name,
                CardDecoration.None,
                CardDecorationStrategy.forActivityStats(
                    motif,
                    surfArt = false,
                    showsHeaderCard = false,
                ),
            )
            assertEquals(
                motif.name,
                CardDecoration.None,
                CardDecorationStrategy.forActivityRow(motif, true),
            )
        }
        // The ridge owns an inset that clears its highest peak, like the stats wave.
        val ridge = CardDecoration.SnowRidge.bottomInsetDp(380f, 0f)
        assertTrue(ridge > 0f)
        assertEquals(0f, CardDecoration.SnowRidge.bottomInsetDp(380f, 200f), 0f)
    }

    @Test
    fun snowRidgeStaysInsideItsBand() {
        (0..100).forEach { i ->
            val f = i / 100f
            assertTrue(snowRidgeFarY(f) in SNOW_RIDGE_PEAK..1f)
            assertTrue(snowRidgeNearY(f) in SNOW_RIDGE_PEAK..1f)
        }
        assertEquals(SNOW_RIDGE_PEAK, (0..1000).minOf { snowRidgeFarY(it / 1000f) }, 1e-4f)
    }
}
