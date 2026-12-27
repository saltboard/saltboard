// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fixed share palettes (docs/ux-activity-extras.md 3.2): the same image on every phone, and the
 * panel text readable (WCAG AA, 4.5:1) whatever lies behind the frosted panel.
 */
class SharePaletteTest {
    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return max(la, lb).toDouble() / min(la, lb)
    }

    private val styles = listOf(ShareStyle.Sunset, ShareStyle.Night, ShareStyle.Lagoon)

    @Test
    fun everyStyleHasASkyWavesAndInk() {
        styles.forEach { style ->
            val p = SharePalette.of(style)
            assertEquals("$style sky", 3, p.sky.size)
            assertEquals("$style waves", 5, p.waves.size)
            assertTrue(p.ink != p.inkSecondary)
        }
        val night = SharePalette.of(ShareStyle.Night)
        assertTrue(night.stars)
        assertTrue(night.darkMap)
        assertFalse(SharePalette.of(ShareStyle.Sunset).darkMap)
        assertFalse(SharePalette.of(ShareStyle.Lagoon).stars)
    }

    @Test
    fun matchThemeUsesSunsetOrNight() {
        assertEquals(SharePalette.of(ShareStyle.Sunset), SharePalette.of(ShareStyle.MatchTheme))
        assertEquals(ShareStyle.Night, ShareStyle.MatchTheme.resolve(darkTheme = true))
        assertEquals(ShareStyle.Sunset, ShareStyle.MatchTheme.resolve(darkTheme = false))
        assertEquals(ShareStyle.Lagoon, ShareStyle.Lagoon.resolve(darkTheme = true))
    }

    /** The parts of joined sessions: bars on the panel, tracks on their halo, numbers on both. */
    @Test
    fun everyPartIsVisibleAndItsNumberReadable() {
        styles.forEach { style ->
            val p = SharePalette.of(style)
            assertEquals("$style", p.parts.all.size, p.parts.all.toSet().size)
            p.parts.all.forEach { part ->
                assertTrue("$style number", contrast(p.parts.ink, part) >= 4.5)
                (p.sky + p.waves).forEach { behind ->
                    val panel = p.panel.compositeOver(behind)
                    assertTrue("$style bar", contrast(part, panel) >= 3.0)
                }
            }
        }
    }

    /** A sport scene of any colour may lie behind the panel: black and white are the extremes. */
    @Test
    fun panelTextIsReadableOverAnyColor() {
        styles.forEach { style ->
            val p = SharePalette.of(style)
            listOf(Color.Black, Color.White).forEach { behind ->
                val panel = p.panel.compositeOver(behind)
                assertTrue("$style ink", contrast(p.ink, panel) >= 4.5)
                assertTrue("$style secondary ink", contrast(p.inkSecondary, panel) >= 4.5)
            }
        }
    }
}
