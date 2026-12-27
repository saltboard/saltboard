// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import io.github.saltboard.core.ui.theme.contrastRatio
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfSceneLayoutTest {
    @Test
    fun palmShrinksToKeepItsLeavesInsideTheBox() {
        // A short band: horizon at 44.8 dp; a 44 dp palm would reach above the top.
        val palm = fitPalm(44f, 44.8f, motifTop = 1.3f)
        assertEquals((44.8f - PALM_TOP_GAP_DP) / 1.3f, palm, 0.001f)
        // Plenty of room: the spec's height.
        assertEquals(70f, fitPalm(70f, 400f, motifTop = 1.3f), 0f)
        // No room: hidden instead of a stub.
        assertEquals(0f, fitPalm(70f, 20f, motifTop = 1.3f), 0f)
    }

    @Test
    fun loginPalmStaysTwentyFourDpBelowTheTagline() {
        val horizon = 400f
        // Tall screen: the full 130 dp palm fits under the tagline.
        assertEquals(130f, loginPalmHeight(130f, horizon, textBottomDp = 200f, motifTop = 1.3f), 0f)
        // Large font: the tagline ends lower, the palm scales down (never up past the text).
        val palm = loginPalmHeight(130f, horizon, textBottomDp = 300f, motifTop = 1.3f)
        assertEquals((horizon - 300f - LOGIN_PALM_TEXT_GAP_DP) / 1.3f, palm, 0.001f)
        assertTrue(horizon - palm * 1.3f >= 300f + LOGIN_PALM_TEXT_GAP_DP - 0.001f)
        // Very short screen: no palm at all.
        assertEquals(0f, loginPalmHeight(130f, horizon, textBottomDp = 380f, motifTop = 1.3f), 0f)
    }

    @Test
    fun fallbackSchemeKeepsTheFullAlpha() {
        // design.md 2.1 fallback scheme: primary over surface, light and dark (ux-art.md §3).
        assertEquals(1f, tonalAlphaScale(0xFF006B5F.toInt(), 0xFFF7FAF9.toInt(), dark = false), 0f)
        val dark = tonalAlphaScale(0xFF53DBC9.toInt(), 0xFF0E1413.toInt(), dark = true)
        assertTrue("dark scale $dark", dark > 0.95f)
    }

    @Test
    fun strongPrimaryIsScaledDownToTheContrastLimit() {
        val primary = 0xFFFFFFFF.toInt()
        val surface = 0xFF000000.toInt()
        val scale = tonalAlphaScale(primary, surface, dark = true)
        assertTrue(scale < 1f)
        val strongest = blendArgb(surface, primary, TONAL_ALPHA_CAP * scale)
        assertTrue(contrastRatio(strongest, surface) <= TONAL_CONTRAST_LIMIT_DARK + 0.001)
    }

    @Test
    fun blendIsOpaqueSrgbMix() {
        assertEquals(0xFF808080.toInt(), blendArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0.5f))
        assertEquals(0xFFFFFFFF.toInt(), blendArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 1f))
        assertEquals(0xFF000000.toInt(), blendArgb(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0f))
        assertEquals(21.0, contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
    }

    @Test
    fun waveLineCoversTheWidthWithBleed() {
        val pts = waveLine(WaveBand(y = 100f, amp = 2f, lambda = 90f, phase = 0f), widthDp = 412f)
        assertEquals(-10f, pts[0], 0f)
        assertTrue(pts[pts.size - 2] >= 412f)
        for (i in 0 until pts.size / 2) assertTrue(pts[2 * i + 1] in 98f..102f)
    }

    @Test
    fun fullBandsRunFromTheHorizonDown() {
        val bands = fullWaveBands(horizonDp = 400f, heightDp = 508f)
        assertEquals(5, bands.size)
        assertEquals(400f, bands.first().y, 0f)
        assertTrue(bands.zipWithNext().all { (a, b) -> b.y > a.y })
        assertTrue(bands.last().y < 508f)
    }

    @Test
    fun tonalArtNeverExceedsTheAlphaCap() {
        val alphas = SurfMotifTonal.map { it.alpha } + SurfTonalSeaAlphas + SURF_TONAL_SUN_ALPHA
        assertTrue(alphas.all { it in 0f..TONAL_ALPHA_CAP })
        // The palm sits at the cap; the light fallback stays within 1.3:1 there (ux-art.md §3).
        val surface = 0xFFF7FAF9.toInt()
        val strongest = blendArgb(surface, 0xFF006B5F.toInt(), alphas.max())
        assertTrue(contrastRatio(strongest, surface) <= TONAL_CONTRAST_LIMIT_LIGHT)
    }

    @Test
    fun generatedMotifIsWellFormed() {
        assertTrue(SurfMotifFull.isNotEmpty() && SurfMotifTonal.isNotEmpty())
        (SurfMotifFull.map { it.d } + SurfMotifTonal.map { it.d }).forEach { d ->
            assertTrue(d.startsWith("M") && d.endsWith("Z"))
        }
        assertTrue(SURF_MOTIF_TOP in 1f..2f)
        assertEquals(3, SurfPaletteLight.sky.size)
        assertEquals(5, SurfPaletteDark.sea.size)
        assertTrue(SurfPaletteDark.stars && !SurfPaletteLight.stars)
    }

    @Test
    fun everyVariantHasItsSpecMode() {
        val full = setOf(
            SurfSceneVariant.Login,
            SurfSceneVariant.LoginCompact,
            SurfSceneVariant.Postcard,
            SurfSceneVariant.Hero,
        )
        SurfSceneVariant.entries.forEach { v ->
            assertEquals(if (v in full) SurfArtMode.Full else SurfArtMode.Tonal, v.mode)
            assertTrue(v.horizon in 0.5f..0.8f)
        }
    }
}
