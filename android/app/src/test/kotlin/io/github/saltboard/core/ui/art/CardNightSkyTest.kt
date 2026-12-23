// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pure rules of the Sleep card's night sky (docs/ux-art.md §6.4): tonal limits in light, dark
 * and with a strong wallpaper colour, text contrast over it, where its shapes sit and that it
 * never changes the card's size.
 */
class CardNightSkyTest {
    private data class Scheme(
        val card: Int,
        val primary: Int,
        val onSurfaceVariant: Int,
        val dark: Boolean,
    )

    // The neutral card (theme/TopicColors.kt) with the app's own schemes' primary and onSurfaceVariant (theme/Color.kt).
    private val light = Scheme(0xFFFFFFFF.toInt(), 0xFF006B5F.toInt(), 0xFF3F4947.toInt(), false)
    private val dark = Scheme(0xFF1A2630.toInt(), 0xFF53DBC9.toInt(), 0xFFBEC9C5.toInt(), true)

    private fun limit(dark: Boolean) =
        if (dark) TONAL_CONTRAST_LIMIT_DARK else TONAL_CONTRAST_LIMIT_LIGHT

    private fun colors(s: Scheme) = nightSkyColors(s.card, s.primary, s.dark)

    @Test
    fun everyShapeStaysTonalInTheDefaultSchemes() {
        listOf(light, dark).forEach { s ->
            colors(s).forEach { c ->
                val ratio = contrastRatio(c, s.card)
                assertTrue("dark=${s.dark}: $ratio", ratio <= limit(s.dark))
                assertTrue("dark=${s.dark}: the shape is visible ($ratio)", ratio > 1.03)
            }
        }
    }

    @Test
    fun aStrongWallpaperColourIsScaledDown() {
        // Saturated primaries a wallpaper scheme could bring, on the fallback cards.
        val strong = listOf(0xFF0000FF, 0xFFFF0000, 0xFF000000, 0xFF00FFFF, 0xFFFFFFFF)
        strong.forEach { primary ->
            listOf(light, dark).forEach { s ->
                nightSkyColors(s.card, primary.toInt(), s.dark).forEach { c ->
                    val ratio = contrastRatio(c, s.card)
                    assertTrue(
                        "primary ${primary.toString(16)} dark=${s.dark}: $ratio",
                        ratio <= limit(s.dark) + 0.01,
                    )
                }
            }
        }
    }

    @Test
    fun textOverTheSkyKeepsSevenToOne() {
        listOf(light, dark).forEach { s ->
            colors(s).forEach { c ->
                val ratio = contrastRatio(s.onSurfaceVariant, c)
                assertTrue("dark=${s.dark}: $ratio", ratio >= 7.0)
            }
        }
    }

    @Test
    fun noShapePassesTheTonalCap() {
        NightSkyAlphas.forEach { assertTrue("$it", it <= TONAL_ALPHA_CAP) }
        // The moon and the stars are the strongest shapes; the far swell the faintest.
        assertEquals(NightSkyAlphas.max(), NightSkyAlphas[0])
        assertEquals(NightSkyAlphas.min(), NightSkyAlphas[2])
    }

    @Test
    fun theSkyStaysInTheHeaderBand() {
        // The card's 16 dp top padding and the header row (24 dp at 100 % font): the hero row
        // (duration and score) starts below it, so the moon never sits behind the numbers.
        assertTrue("${nightSkyBottomDp()}", nightSkyBottomDp() <= 16f + 24f)
        // Clear of the chevron (24 dp at the end, inside 16 dp of padding) below its top edge.
        (NightStars + NightMoon).forEach { mark ->
            val clearOfChevron = mark.endDp - mark.radiusDp >= 16f + 24f ||
                mark.topDp + mark.radiusDp <= 16f
            assertTrue("$mark", clearOfChevron)
        }
    }

    @Test
    fun theMoonIsACrescent() {
        // The shadow overlaps the disc but leaves its start side lit and never covers it all.
        val distance = hypot(
            NightMoon.endDp - NightMoonShadow.endDp,
            NightMoon.topDp - NightMoonShadow.topDp,
        )
        assertTrue(distance < NightMoon.radiusDp + NightMoonShadow.radiusDp)
        assertTrue(distance + NightMoonShadow.radiusDp > NightMoon.radiusDp)
        assertTrue(NightMoonShadow.endDp < NightMoon.endDp)
    }

    @Test
    fun theSwellFitsTheCardsBottomPadding() {
        // The Sleep card's content padding is 16 dp; the swell leaves a few dp under the text.
        listOf(320f, 360f, 412f, 600f, 840f).forEach { width ->
            assertTrue("$width", cardWaveHeightDp(width, CardWaveSize.Row) <= 16f - 4f)
        }
    }

    @Test
    fun theNightSkyAddsNoInset() {
        listOf(328f, 380f, 600f).forEach { width ->
            assertEquals(0f, CardDecoration.NightSky.bottomInsetDp(width, 16f))
        }
    }
}
