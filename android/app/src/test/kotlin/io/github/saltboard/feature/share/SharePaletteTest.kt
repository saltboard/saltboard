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

    private val lights = SceneLight.entries

    @Test
    fun everyLightHasASkyWavesAndInk() {
        lights.forEach { light ->
            val p = SharePalette.of(light)
            assertEquals("$light sky", 3, p.sky.size)
            assertEquals("$light waves", 5, p.waves.size)
            assertTrue(p.ink != p.inkSecondary)
        }
        lights.forEach { light ->
            assertEquals(light, SharePalette.of(light).light)
            assertEquals("$light", light == SceneLight.Moon, SharePalette.of(light).darkMap)
        }
    }

    @Test
    fun matchThemeUsesSunsetOrNight() {
        SceneLight.entries.forEach { light ->
            assertEquals(SceneLight.Moon, ShareStyle.MatchTheme.light(darkTheme = true, light))
            assertEquals(SceneLight.LowSun, ShareStyle.MatchTheme.light(darkTheme = false, light))
        }
    }

    @Test
    fun timeOfDayFollowsTheActivityAndAStyleChosenByHandIsAlwaysTheSame() {
        val byHand = mapOf(
            ShareStyle.Day to SceneLight.HighSun,
            ShareStyle.Sunset to SceneLight.LowSun,
            ShareStyle.Night to SceneLight.Moon,
        )
        SceneLight.entries.forEach { light ->
            listOf(true, false).forEach { dark ->
                assertEquals(light, ShareStyle.TimeOfDay.light(dark, light))
                byHand.forEach { (style, own) -> assertEquals(own, style.light(dark, light)) }
            }
        }
    }

    /** The parts of joined sessions: bars on the panel, tracks on their halo, numbers on both. */
    @Test
    fun everyPartIsVisibleAndItsNumberReadable() {
        lights.forEach { light ->
            val p = SharePalette.of(light)
            assertEquals("$light", p.parts.all.size, p.parts.all.toSet().size)
            p.parts.all.forEach { part ->
                assertTrue("$light number", contrast(p.parts.ink, part) >= 4.5)
                (p.sky + p.waves).forEach { behind ->
                    val panel = p.panel.compositeOver(behind)
                    assertTrue("$light bar", contrast(part, panel) >= 3.0)
                }
            }
        }
    }

    /** A sport scene of any colour may lie behind the panel: black and white are the extremes. */
    @Test
    fun panelTextIsReadableOverAnyColor() {
        lights.forEach { light ->
            val p = SharePalette.of(light)
            listOf(Color.Black, Color.White).forEach { behind ->
                val panel = p.panel.compositeOver(behind)
                assertTrue("$light ink", contrast(p.ink, panel) >= 4.5)
                assertTrue("$light secondary ink", contrast(p.inkSecondary, panel) >= 4.5)
            }
        }
    }
}
