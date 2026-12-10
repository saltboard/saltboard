// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The illustrated header card of a water sport without GPS (docs/ux-art.md §6.3). */
class SportHeaderTest {
    private val water = SportMotif.entries.filter { it.isWater }

    @Test
    fun inkKeepsSevenToOneOnTheScrimOverTheSeaForEveryWaterSceneAndTheme() {
        assertTrue(water.isNotEmpty())
        water.forEach { motif ->
            listOf(false, true).forEach { dark ->
                val background = sportHeaderTextBackground(dark)
                val secondary = contrastRatio(SPORT_HEADER_INK_SECONDARY, background)
                val title = contrastRatio(SPORT_HEADER_INK, background)
                assertTrue("$motif dark=$dark secondary $secondary", secondary >= 7.0)
                assertTrue("$motif dark=$dark title $title", title >= secondary)
            }
        }
    }

    @Test
    fun largeFontStillMeetsTheWcagMinimum() {
        // At 200 % the text area is about twice as tall; even the bare sea keeps ≥ 4.5:1.
        listOf(false, true).forEach { dark ->
            val tall = sportHeaderTextBackground(dark, textDp = 2 * SPORT_HEADER_TEXT_DP)
            assertTrue(contrastRatio(SPORT_HEADER_INK_SECONDARY, tall) >= 4.5)
            assertTrue(contrastRatio(SPORT_HEADER_INK_SECONDARY, sportHeaderSea(dark)) >= 4.5)
        }
    }

    @Test
    fun scrimRampsFromClearToSeventyTwoPercent() {
        assertEquals(0f, sportHeaderScrimAlpha(0f), 0f)
        assertEquals(0.504f, sportHeaderScrimAlpha(SPORT_HEADER_SCRIM_KNEE), 0.001f)
        assertEquals(SPORT_HEADER_SCRIM_ALPHA, sportHeaderScrimAlpha(1f), 0.0001f)
        assertEquals(SPORT_HEADER_SCRIM_ALPHA, sportHeaderScrimAlpha(2f), 0.0001f)
        // The default card: the 104 dp scrim covers the 72 dp text area and 32 dp of the scene.
        assertEquals(104f, SPORT_HEADER_TEXT_DP + SPORT_HEADER_SCRIM_LEAD_DP, 0f)
        assertEquals(208f, SPORT_HEADER_SCENE_DP + SPORT_HEADER_TEXT_DP, 0f)
    }

    @Test
    fun kiteSailAndWingAreNeverCut() {
        assertEquals(0f, sportHeaderCropTop(SportMotif.Kitesurf), 0f)
        assertEquals(0f, sportHeaderCropTop(SportMotif.Windsurf), 0f)
        assertEquals(0f, sportHeaderCropTop(SportMotif.Wingfoil), 0f)
        assertEquals(SPORT_HEADER_SKY_CROP, sportHeaderCropTop(SportMotif.Wakesurf), 0f)
        assertEquals(20f, sportHeaderNudgeX(SportMotif.Wakeboard), 0f)
        assertEquals(0f, sportHeaderNudgeX(SportMotif.Sup), 0f)
    }

    @Test
    fun seaIsTheScenesFrontWave() {
        assertEquals(0xFF0A5A86.toInt(), sportHeaderSea(dark = false))
        assertEquals(0xFF052B4E.toInt(), sportHeaderSea(dark = true))
        assertFalse(sportHeaderSea(dark = false) == sportHeaderScrim(dark = false))
    }
}
