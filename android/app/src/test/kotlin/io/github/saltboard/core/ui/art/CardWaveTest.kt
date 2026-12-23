// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The card wave in the Today hero and water-sport stats cards (docs/ux-art.md §6.1). */
class CardWaveTest {
    // The neutral card (theme/TopicColors.kt) and the app's own scheme (Color.kt); a list row lies
    // on surfaceContainer.
    private val light = CardWaveRoles(
        card = 0xFFFFFFFF.toInt(),
        primary = 0xFF006B5F.toInt(),
        primaryContainer = 0xFF74F8E5.toInt(),
        tertiaryContainer = 0xFFCCE5FF.toInt(),
    )
    private val lightRow = light.copy(card = 0xFFEBF0EF.toInt())
    private val lightOnSurface = 0xFF171D1C.toInt()
    private val lightOnSurfaceVariant = 0xFF3F4947.toInt()
    private val dark = CardWaveRoles(
        card = 0xFF1A2630.toInt(),
        primary = 0xFF53DBC9.toInt(),
        primaryContainer = 0xFF00574D.toInt(),
        tertiaryContainer = 0xFF2D4961.toInt(),
    )
    private val darkRow = dark.copy(card = 0xFF212B2A.toInt())
    private val darkOnSurface = 0xFFDEE4E2.toInt()
    private val darkOnSurfaceVariant = 0xFFBEC9C5.toInt()

    // Saturated or grey wallpaper schemes.
    private val redLight = CardWaveRoles(
        card = 0xFFFCEAE7.toInt(),
        primary = 0xFFB3261E.toInt(),
        primaryContainer = 0xFFFFDAD6.toInt(),
        tertiaryContainer = 0xFFFFDEA6.toInt(),
    )
    private val monoLight = CardWaveRoles(
        card = 0xFFEEEEEE.toInt(),
        primary = 0xFF5E5E5E.toInt(),
        primaryContainer = 0xFFE2E2E2.toInt(),
        tertiaryContainer = 0xFFE2E2E2.toInt(),
    )
    private val yellowDark = CardWaveRoles(
        card = 0xFF2A2820.toInt(),
        primary = 0xFFFFE600.toInt(),
        primaryContainer = 0xFF4F4800.toInt(),
        tertiaryContainer = 0xFF3A4A30.toInt(),
    )

    private val blueDark = CardWaveRoles(
        card = 0xFF1F2128.toInt(),
        primary = 0xFFB4C5FF.toInt(),
        primaryContainer = 0xFF2F4578.toInt(),
        tertiaryContainer = 0xFF583D59.toInt(),
    )
    private val redDark = CardWaveRoles(
        card = 0xFF2B2120.toInt(),
        primary = 0xFFFFB4AB.toInt(),
        primaryContainer = 0xFF8C1D18.toInt(),
        tertiaryContainer = 0xFF5E4100.toInt(),
    )
    private val monoDark = CardWaveRoles(
        card = 0xFF262626.toInt(),
        primary = 0xFFC6C6C6.toInt(),
        primaryContainer = 0xFF474747.toInt(),
        tertiaryContainer = 0xFF474747.toInt(),
    )
    private val darkSchemes = listOf(dark, darkRow, yellowDark, blueDark, redDark, monoDark)

    /** The three layers without the foam line. */
    private fun layers(roles: CardWaveRoles, isDark: Boolean) =
        cardWaveColors(roles, isDark).take(3)

    /** HSV saturation (0..1) of an ARGB colour. */
    private fun saturation(argb: Int): Double {
        val c = listOf((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)
        val max = c.max()
        return if (max == 0) 0.0 else (max - c.min()).toDouble() / max
    }

    private val schemes = listOf(
        light to false,
        lightRow to false,
        redLight to false,
        monoLight to false,
        dark to true,
        darkRow to true,
        yellowDark to true,
        blueDark to true,
        redDark to true,
        monoDark to true,
    )

    @Test
    fun everyLayerLandsOnItsTargetContrastInEveryScheme() {
        schemes.forEach { (roles, isDark) ->
            val targets = if (isDark) CardWaveTargetsDark else CardWaveTargetsLight
            layers(roles, isDark).forEachIndexed { i, c ->
                val ratio = contrastRatio(c, roles.card)
                val what = "layer $i on ${Integer.toHexString(roles.card)}"
                assertEquals(what, targets[i], ratio.toFloat(), 0.03f)
            }
        }
    }

    @Test
    fun layersGrowStrongerBackToFront() {
        assertEquals(3, CardWaveLayers.size)
        schemes.forEach { (roles, isDark) ->
            val ratios = layers(roles, isDark).map { contrastRatio(it, roles.card) }
            assertTrue("$ratios", ratios.zipWithNext().all { (a, b) -> a < b })
        }
        assertTrue(CardWaveTargetsLight.zipWithNext().all { (a, b) -> a < b })
        assertTrue(CardWaveTargetsDark.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun strongestLayerIsClearlyStrongerThanV1ButStaysCalm() {
        // The front layer is a visible step up from a faint foam line (1.3:1 light / 1.4:1 dark)
        // and still at most 2:1, a background decoration.
        assertTrue(CardWaveTargetsLight.last() in 1.5f..2.0f)
        assertTrue(CardWaveTargetsDark.last() in 1.5f..2.0f)
        assertTrue(CardWaveTargetsLight.last() > 1.3f + 0.3f)
        assertTrue(CardWaveTargetsDark.last() > 1.4f + 0.3f)
    }

    @Test
    fun textStillReadsOnEveryLayerIfTheFontScaleEverPushedItThere() {
        val lightLayers = layers(light, isDark = false)
        val darkLayers = layers(dark, isDark = true)
        lightLayers.forEach {
            assertTrue(contrastRatio(lightOnSurface, it) >= 7.0)
            assertTrue(contrastRatio(lightOnSurfaceVariant, it) >= 4.5)
        }
        darkLayers.forEach {
            assertTrue(contrastRatio(darkOnSurface, it) >= 4.5)
            assertTrue(contrastRatio(darkOnSurfaceVariant, it) >= 4.5)
        }
    }

    @Test
    fun darkIsNightWaterNotGreyMud() {
        // Deeper at the back, lighter towards the front, all lighter than the card.
        darkSchemes.forEach { roles ->
            val l = layers(roles, isDark = true)
            val lum = l.map { relativeLuminance(it) }
            assertTrue(lum.all { it > relativeLuminance(roles.card) })
            assertTrue(lum.zipWithNext().all { (a, b) -> a < b })
            // The front layer is visibly distinct from the card, and calm.
            val front = contrastRatio(l.last(), roles.card)
            assertTrue("front $front", front in 1.4..2.2)
        }
        // The roles' sea hue survives: the fallback scheme's layers stay saturated teal / blue.
        val night = layers(dark, isDark = true)
        assertTrue(saturation(night[0]) >= 0.4)
        assertTrue(saturation(night[1]) >= 0.8)
        assertTrue(saturation(night[2]) >= 0.8)
    }

    @Test
    fun darkFoamIsASlightlyLuminousLineNeverAGlow() {
        darkSchemes.forEach { roles ->
            val colors = cardWaveColors(roles, dark = true)
            val foam = colors.last()
            val onCard = contrastRatio(foam, roles.card)
            assertEquals(CARD_WAVE_FOAM_TARGET_DARK.toDouble(), onCard, 0.05)
            val onFront = contrastRatio(foam, colors[2])
            assertTrue("foam on front $onFront", onFront in 1.1..1.35)
            assertTrue(relativeLuminance(foam) > relativeLuminance(colors[2]))
        }
    }

    @Test
    fun lightFoamIsAPaleRimOnTheFrontCrest() {
        val colors = cardWaveColors(light, dark = false)
        assertTrue(relativeLuminance(colors.last()) > relativeLuminance(colors[2]))
        assertTrue(contrastRatio(colors.last(), light.card) < 1.3)
    }

    @Test
    fun toneKeepsTheHueAndFallsBackForBlack() {
        val teal = 0xFF00574D.toInt()
        val toned = toneToContrast(teal, dark.card, 1.6f, lighter = true, fallback = dark.primary)
        assertEquals(1.6, contrastRatio(toned, dark.card), 0.03)
        assertEquals(0, (toned shr 16) and 0xFF)
        val black = 0xFF000000.toInt()
        val fromBlack = toneToContrast(black, dark.card, 1.6f, lighter = true, fallback = teal)
        assertTrue(saturation(fromBlack) > 0.9)
    }

    @Test
    fun bandHeightScalesWithTheCardWidthWithinItsRange() {
        assertEquals(24f, cardWaveHeightDp(300f, CardWaveSize.Hero), 0f)
        assertEquals(28.5f, cardWaveHeightDp(380f, CardWaveSize.Hero), 0.01f)
        assertEquals(32f, cardWaveHeightDp(800f, CardWaveSize.Hero), 0f)
        assertEquals(32f, cardWaveHeightDp(Float.POSITIVE_INFINITY, CardWaveSize.Hero), 0f)
        assertEquals(20f, cardWaveHeightDp(300f, CardWaveSize.Stats), 0f)
        assertEquals(26f, cardWaveHeightDp(800f, CardWaveSize.Stats), 0f)
        val stats = cardWaveHeightDp(380f, CardWaveSize.Stats)
        assertTrue(stats < cardWaveHeightDp(380f, CardWaveSize.Hero))
    }

    @Test
    fun everyLayerStaysInsideTheBand() {
        listOf(320f, 380f, 600f).forEach { width ->
            CardWaveLayers.forEach { layer ->
                var x = -0.18f * width
                while (x <= 1.18f * width) {
                    val y = cardWaveY(layer, x, width)
                    assertTrue("y $y", y >= 0f && y <= 1f)
                    x += 1f
                }
            }
        }
        assertTrue(cardWaveHighestCrest() >= 0f)
    }

    @Test
    fun contentNeverOverlapsTheWaveBand() {
        // The hero's content padding is 16 dp, the stats card's 8 dp (the legend / last row sits
        // right above it). Content bottom + clearance must be at or above the highest crest.
        listOf(CardWaveSize.Hero to 16f, CardWaveSize.Stats to 8f).forEach { (size, padding) ->
            var width = 280f
            while (width <= 900f) {
                val band = cardWaveHeightDp(width, size)
                val crestFromBottom = band * (1f - cardWaveHighestCrest())
                val contentBottom = padding + cardWaveInsetDp(width, size, padding)
                assertTrue(
                    "$size at $width dp: content $contentBottom vs crest $crestFromBottom",
                    contentBottom >= crestFromBottom + CARD_WAVE_CLEARANCE_DP - 0.001f,
                )
                width += 4f
            }
        }
    }

    @Test
    fun heroInsetOnAPhoneCard() {
        // 412 dp phone, 16 dp gutters: a 380 dp hero with a 28.5 dp band.
        val inset = cardWaveInsetDp(380f, CardWaveSize.Hero, 16f)
        assertTrue("inset $inset", inset in 14f..20f)
        assertEquals(0f, cardWaveInsetDp(380f, CardWaveSize.Hero, 60f), 0f)
    }

    @Test
    fun rowWaveIsLowAndClearlyFainterThanTheStatsWave() {
        assertEquals(10f, cardWaveHeightDp(300f, CardWaveSize.Row), 0f)
        assertEquals(11.4f, cardWaveHeightDp(380f, CardWaveSize.Row), 0.01f)
        assertEquals(12f, cardWaveHeightDp(900f, CardWaveSize.Row), 0f)
        schemes.forEach { (roles, isDark) ->
            val (back, front) = cardWaveRowColors(roles, isDark)
            val overBack = blendArgb(roles.card, back.first, back.second)
            val overFront = blendArgb(overBack, front.first, front.second)
            val strongest = contrastRatio(overFront, roles.card)
            val cap = if (isDark) 1.35 else 1.25
            assertTrue("row wave $strongest", strongest <= cap)
            assertTrue("row wave $strongest", strongest >= 1.08)
            assertTrue(contrastRatio(overBack, roles.card) < strongest)
            // Clearly fainter than the stats card's front layer.
            val stats = contrastRatio(cardWaveColors(roles, isDark)[2], roles.card)
            assertTrue(strongest < stats - 0.3)
        }
        // Text that ends up in the strip still reads.
        val (lb, lf) = cardWaveRowColors(light, dark = false)
        val lightStrip = blendArgb(blendArgb(light.card, lb.first, lb.second), lf.first, lf.second)
        assertTrue(contrastRatio(lightOnSurfaceVariant, lightStrip) >= 4.5)
        val (db, df) = cardWaveRowColors(dark, dark = true)
        val darkStrip = blendArgb(blendArgb(dark.card, db.first, db.second), df.first, df.second)
        assertTrue(contrastRatio(darkOnSurfaceVariant, darkStrip) >= 4.5)
    }
}
