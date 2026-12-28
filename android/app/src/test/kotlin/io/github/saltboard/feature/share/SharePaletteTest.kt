// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import io.github.saltboard.core.ui.art.SceneLight
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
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

    private val looks = ShareLook.entries

    @Test
    fun everyLookHasASkyWavesAndInk() {
        looks.forEach { look ->
            val p = SharePalette.of(look)
            assertEquals("$look sky", 3, p.sky.size)
            assertEquals("$look waves", 5, p.waves.size)
            assertTrue(p.ink != p.inkSecondary)
        }
        looks.forEach { look ->
            assertEquals(look.light, SharePalette.of(look).light)
            assertEquals("$look", look == ShareLook.Night, SharePalette.of(look).darkMap)
        }
    }

    @Test
    fun matchThemeUsesSunsetOrNight() {
        SceneLight.entries.forEach { light ->
            assertEquals(ShareLook.Night, ShareStyle.MatchTheme.look(darkTheme = true, light))
            assertEquals(ShareLook.Sunset, ShareStyle.MatchTheme.look(darkTheme = false, light))
        }
    }

    @Test
    fun timeOfDayFollowsTheLightWhateverTheTheme() {
        listOf(true, false).forEach { dark ->
            fun look(light: SceneLight) = ShareStyle.TimeOfDay.look(dark, light)
            assertEquals(ShareLook.Day, look(SceneLight.HighSun))
            assertEquals(ShareLook.Sunset, look(SceneLight.LowSun))
            assertEquals(ShareLook.Night, look(SceneLight.Moon))
        }
    }

    @Test
    fun aStyleChosenByHandIsAlwaysTheSame() {
        val byHand = mapOf(
            ShareStyle.Sunset to ShareLook.Sunset,
            ShareStyle.Night to ShareLook.Night,
            ShareStyle.Lagoon to ShareLook.Lagoon,
        )
        byHand.forEach { (style, look) ->
            SceneLight.entries.forEach { light ->
                listOf(true, false).forEach { assertEquals(look, style.look(it, light)) }
            }
        }
    }

    /** The parts of joined sessions: bars on the panel, tracks on their halo, numbers on both. */
    @Test
    fun everyPartIsVisibleAndItsNumberReadable() {
        looks.forEach { look ->
            val p = SharePalette.of(look)
            assertEquals("$look", p.parts.all.size, p.parts.all.toSet().size)
            p.parts.all.forEach { part ->
                assertTrue("$look number", contrast(p.parts.ink, part) >= 4.5)
                (p.sky + p.waves).forEach { behind ->
                    val panel = p.panel.compositeOver(behind)
                    assertTrue("$look bar", contrast(part, panel) >= 3.0)
                }
            }
        }
    }

    /** A sport scene of any colour may lie behind the panel: black and white are the extremes. */
    @Test
    fun panelTextIsReadableOverAnyColor() {
        looks.forEach { look ->
            val p = SharePalette.of(look)
            listOf(Color.Black, Color.White).forEach { behind ->
                val panel = p.panel.compositeOver(behind)
                assertTrue("$look ink", contrast(p.ink, panel) >= 4.5)
                assertTrue("$look secondary ink", contrast(p.inkSecondary, panel) >= 4.5)
            }
        }
    }
}
