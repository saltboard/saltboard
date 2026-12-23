// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The sport bands of the stats card (docs/ux-art.md §6.2, design.md §10). */
class CardBandTest {
    // The neutral card (theme/TopicColors.kt) and the app's own scheme (Color.kt), then saturated and grey wallpapers.
    private val light = CardWaveRoles(
        card = 0xFFFFFFFF.toInt(),
        primary = 0xFF006B5F.toInt(),
        primaryContainer = 0xFF74F8E5.toInt(),
        tertiaryContainer = 0xFFCCE5FF.toInt(),
        tertiary = 0xFF456179.toInt(),
    )
    private val redLight = CardWaveRoles(
        card = 0xFFFCEAE7.toInt(),
        primary = 0xFFB3261E.toInt(),
        primaryContainer = 0xFFFFDAD6.toInt(),
        tertiaryContainer = 0xFFFFDEA6.toInt(),
        tertiary = 0xFF775A0B.toInt(),
    )
    private val monoLight = CardWaveRoles(
        card = 0xFFEEEEEE.toInt(),
        primary = 0xFF5E5E5E.toInt(),
        primaryContainer = 0xFFE2E2E2.toInt(),
        tertiaryContainer = 0xFFE2E2E2.toInt(),
        tertiary = 0xFF5E5E5E.toInt(),
    )
    private val dark = CardWaveRoles(
        card = 0xFF1A2630.toInt(),
        primary = 0xFF53DBC9.toInt(),
        primaryContainer = 0xFF00574D.toInt(),
        tertiaryContainer = 0xFF2D4961.toInt(),
        tertiary = 0xFFADCAE6.toInt(),
    )
    private val yellowDark = CardWaveRoles(
        card = 0xFF2A2820.toInt(),
        primary = 0xFFFFE600.toInt(),
        primaryContainer = 0xFF4F4800.toInt(),
        tertiaryContainer = 0xFF3A4A30.toInt(),
        tertiary = 0xFFA5D395.toInt(),
    )
    private val blueDark = CardWaveRoles(
        card = 0xFF1F2128.toInt(),
        primary = 0xFFB4C5FF.toInt(),
        primaryContainer = 0xFF2F4578.toInt(),
        tertiaryContainer = 0xFF583D59.toInt(),
        tertiary = 0xFFDDBCE0.toInt(),
    )
    private val redDark = CardWaveRoles(
        card = 0xFF2B2120.toInt(),
        primary = 0xFFFFB4AB.toInt(),
        primaryContainer = 0xFF8C1D18.toInt(),
        tertiaryContainer = 0xFF5E4100.toInt(),
        tertiary = 0xFFE6C08D.toInt(),
    )
    private val monoDark = CardWaveRoles(
        card = 0xFF262626.toInt(),
        primary = 0xFFC6C6C6.toInt(),
        primaryContainer = 0xFF474747.toInt(),
        tertiaryContainer = 0xFF474747.toInt(),
        tertiary = 0xFFC6C6C6.toInt(),
    )
    private val schemes = listOf(
        light to false,
        redLight to false,
        monoLight to false,
        dark to true,
        yellowDark to true,
        blueDark to true,
        redDark to true,
        monoDark to true,
    )

    /** Every (x, y) point of a generated path (the generator writes only M, L and Z). */
    private fun points(d: String): List<Pair<Float, Float>> {
        val matches = pointPattern.findAll(d).toList()
        return matches.map { it.groupValues[1].toFloat() to it.groupValues[2].toFloat() }
    }

    private val pointPattern = Regex("(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)")

    /** Viewport row where the app's wave layers start (the top of the band's water). */
    private val waterTopRow = CARD_BAND_VIEWPORT_HEIGHT * (1f - CARD_BAND_WATER_FRACTION)

    @Test
    fun bandHeightScalesWithTheCardWidthWithinItsRange() {
        assertEquals(46f, cardBandHeightDp(328f), 0f)
        assertEquals(49.4f, cardBandHeightDp(380f), 0.01f)
        assertEquals(60f, cardBandHeightDp(568f), 0f)
        assertEquals(60f, cardBandHeightDp(Float.POSITIVE_INFINITY), 0f)
        // Taller than the plain stats wave: the figure needs the room.
        assertTrue(cardBandHeightDp(380f) > cardWaveHeightDp(380f, CardWaveSize.Stats))
        assertEquals(
            cardBandHeightDp(380f) * CARD_BAND_WATER_FRACTION,
            cardBandWaterDp(380f),
            0.001f,
        )
    }

    @Test
    fun generatedTopMatchesTheShapesAndStaysInTheSky() {
        SportBandKind.entries.forEach { kind ->
            val ys = cardBandArt(kind).layers.flatMap { layer -> points(layer.d).map { it.second } }
            val top = ys.min()
            assertTrue("$kind top $top", top >= 0f)
            // The inset is computed from cardBandArtTop: it must not claim a lower top than drawn.
            assertTrue("$kind ${cardBandArtTop(kind)} vs $top", cardBandArtTop(kind) <= top + 0.06f)
            assertTrue("$kind bottom", ys.max() <= CARD_BAND_VIEWPORT_HEIGHT + 2.5f)
            // The figure reaches above the water: there is a picture, not only waves.
            assertTrue("$kind top $top", cardBandArtTop(kind) < waterTopRow)
        }
    }

    @Test
    fun accentShapesStayOverThePlainCardAboveTheWater() {
        SportBandKind.entries.forEach { kind ->
            cardBandArt(kind).layers.filter { it.role == BandRole.Accent }.forEach { layer ->
                val bottom = points(layer.d).maxOf { it.second }
                assertTrue("$kind accent bottom $bottom", bottom < waterTopRow)
            }
        }
    }

    @Test
    fun contentNeverOverlapsTheScene() {
        // The stats card's content padding is 8 dp; also check none and a roomy 16 dp.
        listOf(0f, 8f, 16f).forEach { padding ->
            SportBandKind.entries.forEach { kind ->
                var width = 280f
                while (width <= 900f) {
                    val band = cardBandHeightDp(width)
                    val sceneTopFromBottom =
                        band * (1f - cardBandArtTop(kind) / CARD_BAND_VIEWPORT_HEIGHT)
                    val contentBottom = padding + cardBandInsetDp(width, kind, padding)
                    assertTrue(
                        "$kind at $width dp: content $contentBottom vs scene $sceneTopFromBottom",
                        contentBottom >= sceneTopFromBottom + CARD_WAVE_CLEARANCE_DP - 0.001f,
                    )
                    // The wave layers sit lower than the scene's top, so they are clear too.
                    assertTrue(sceneTopFromBottom >= cardBandWaterDp(width) - 0.001f)
                    width += 4f
                }
            }
        }
    }

    @Test
    fun theGroupIsCentredAndStaysInsideTheCard() {
        // Boat, rope and rider (and the kite, the wake crest) are one group,
        // centred on the card, never cut by an edge.
        listOf(300f, 328f, 380f, 568f, 900f).forEach { width ->
            SportBandKind.entries.forEach { kind ->
                val art = cardBandArt(kind)
                val s = cardBandHeightDp(width) / CARD_BAND_VIEWPORT_HEIGHT
                val left = cardBandLeftDp(width, kind)
                val g0 = left + art.groupLeft * s
                val g1 = left + art.groupRight * s
                val what = "$kind at $width: group $g0..$g1"
                assertTrue(what, g0 >= CARD_BAND_SIDE_DP - 0.01f)
                assertTrue(what, g1 <= width - CARD_BAND_SIDE_DP + 0.01f)
                val centre = cardBandGroupCenterDp(width, kind)
                assertEquals("$kind at $width", width / 2f, centre, width * 0.08f)
            }
        }
    }

    @Test
    fun figureInkHasGraphicContrastOnTheWaterAndTheCard() {
        // WCAG 1.4.11: a graphic object needs 3:1 against what it stands on: the card (sky) and
        // the three wave tones. The foam is a thin line next to it, kept visibly apart (2.4:1).
        schemes.forEach { (roles, isDark) ->
            val c = cardBandColors(roles, isDark)
            val ink = c[BandRole.Ink.ordinal]
            val under = listOf(roles.card) +
                listOf(BandRole.Back, BandRole.Middle, BandRole.Front).map { c[it.ordinal] }
            under.forEach { bg ->
                val ratio = contrastRatio(ink, bg)
                assertTrue(
                    "ink ${Integer.toHexString(ink)} on ${Integer.toHexString(bg)}: $ratio",
                    ratio >= 3.0,
                )
            }
            assertTrue(contrastRatio(ink, c[BandRole.Foam.ordinal]) >= 2.4)
        }
    }

    @Test
    fun inkIsACalmShadeOfTheWaterNotAStrongAccent() {
        // The primary ink at 5.6:1 / 7.0:1 is too strong. The ink sits
        // just past 3:1 on the front wave and is never more than 6:1 against the card.
        schemes.forEach { (roles, isDark) ->
            val c = cardBandColors(roles, isDark)
            val ink = c[BandRole.Ink.ordinal]
            val onFront = contrastRatio(ink, c[BandRole.Front.ordinal])
            assertEquals(CARD_BAND_INK_ON_FRONT.toDouble(), onFront, 0.15)
            assertTrue("ink on card", contrastRatio(ink, roles.card) <= 6.0)
            // Dark ink on a light card, light ink on a dark card.
            assertEquals(isDark, relativeLuminance(ink) > relativeLuminance(roles.card))
        }
        // Calmer than the scheme's primary: less saturated in the fallback schemes.
        listOf(light to false, dark to true).forEach { (roles, isDark) ->
            val ink = cardBandColors(roles, isDark)[BandRole.Ink.ordinal]
            assertTrue(saturation(ink) < saturation(roles.primary))
        }
    }

    /** HSV saturation (0..1) of an ARGB colour. */
    private fun saturation(argb: Int): Double {
        val c = listOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
        val max = c.max()
        return if (max == 0) 0.0 else (max - c.min()).toDouble() / max
    }

    @Test
    fun accentHasGraphicContrastOnTheCard() {
        schemes.forEach { (roles, isDark) ->
            val accent = cardBandColors(roles, isDark)[BandRole.Accent.ordinal]
            assertTrue(contrastRatio(accent, roles.card) >= 3.0)
        }
    }

    @Test
    fun bandWaterUsesTheCardWaveColours() {
        schemes.forEach { (roles, isDark) ->
            assertEquals(cardWaveColors(roles, isDark), cardBandColors(roles, isDark).take(4))
        }
        assertEquals(6, BandRole.entries.size)
    }

    @Test
    fun reachContrastFallsBackWhenToningStalls() {
        // Pure red can only reach a luminance of 0.21 by scaling: blending finishes the job.
        val red = 0xFFFF0000.toInt()
        val c = reachContrast(red, dark.card, 7f, lighter = true, fallback = dark.primary)
        assertTrue(contrastRatio(c, dark.card) >= 7.0)
    }
}
