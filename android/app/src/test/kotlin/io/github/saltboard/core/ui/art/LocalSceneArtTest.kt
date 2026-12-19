// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The scene of every sport in every setting (docs/ux-art.md §7.1, §7). */
class LocalSceneArtTest {
    private val land = listOf(
        SportMotif.Run,
        SportMotif.Trail,
        SportMotif.Walk,
        SportMotif.Hike,
        SportMotif.Bike,
        SportMotif.Strength,
        SportMotif.Cardio,
    )
    private val local = SceneSetting.entries - SceneSetting.Tropical

    @Test
    fun everyLandSportHasItsOwnSceneInEveryLocalSetting() {
        land.forEach { motif ->
            local.forEach { setting ->
                val scene = localLandScene(motif, setting)
                assertNotNull("$motif in $setting", scene)
                assertTrue(scene!!.layers.isNotEmpty())
                assertEquals(600f, scene.width)
                assertEquals(216f, scene.height)
            }
            assertNull(localLandScene(motif, SceneSetting.Tropical))
        }
    }

    @Test
    fun tropicalSettingKeepsTheSurfScenes() {
        SportMotif.entries.forEach { motif ->
            val scene = sportArtScene(motif, SceneSetting.Tropical)
            assertEquals(sportArtScene(motif).layers.map { it.d }, scene.layers.map { it.d })
        }
    }

    @Test
    fun waterSportsKeepTheirGeometryAndTakeTheWaterPalette() {
        val water = SportMotif.entries.filter { it.isWater } + SportMotif.OpenWater
        water.forEach { motif ->
            val base = sportArtScene(motif)
            SceneWater.entries.forEach { palette ->
                val paints = waterPaints(motif, palette)
                assertTrue("$motif $palette", paints.isNotEmpty())
                assertTrue(paints.keys.all { it in base.layers.indices })
            }
            local.forEach { setting ->
                val scene = sportArtScene(motif, setting)
                assertEquals(base.layers.map { it.d }, scene.layers.map { it.d })
                if (setting.water == null) {
                    assertEquals(base.layers.map { it.light }, scene.layers.map { it.light })
                } else {
                    assertNotEquals(base.layers.map { it.light }, scene.layers.map { it.light })
                }
            }
        }
    }

    @Test
    fun poolSwimLooksTheSameEverywhere() {
        local.forEach { setting ->
            assertSame(
                sportArtScene(SportMotif.PoolSwim).layers.size,
                sportArtScene(SportMotif.PoolSwim, setting).layers.size,
            )
        }
    }

    @Test
    fun shareTextPanelKeepsItsContrastOverEveryLocalGround() {
        // The frosted panels of the share image (SharePalette): Sunset white 88 % with #0B3550 ink,
        // Night #0E1C26 at 84 % with #F2F7F8 ink; their secondary inks must keep 4.5:1 too.
        local.forEach { setting ->
            sceneGroundColors(setting, dark = false).forEach { ground ->
                val panel = blendArgb(ground.toInt(), 0xFFFFFFFF.toInt(), 0.88f)
                assertTrue("$setting light", contrastRatio(0xFF0B3550.toInt(), panel) >= 4.5)
                assertTrue("$setting light 2nd", contrastRatio(0xFF3B5A6E.toInt(), panel) >= 4.5)
            }
            sceneGroundColors(setting, dark = true).forEach { ground ->
                val panel = blendArgb(ground.toInt(), 0xFF0E1C26.toInt(), 0.84f)
                assertTrue("$setting dark", contrastRatio(0xFFF2F7F8.toInt(), panel) >= 4.5)
                assertTrue("$setting dark 2nd", contrastRatio(0xFFB9C9D2.toInt(), panel) >= 4.5)
            }
        }
    }

    @Test
    fun figureInkKeepsThreeToOneOnTheRoadInEverySetting() {
        // A runner or cyclist on the road (#249): the ink, at its opacity, over the road colour
        // must reach the 3:1 of a graphical object in both themes.
        SceneSetting.entries.forEach { setting ->
            listOf(false, true).forEach { dark ->
                val road = sceneRoadColor(setting, dark).toInt()
                val ink = sceneFigureInk(dark).toInt()
                val alpha = ((ink ushr 24) and 0xFF) / 255f
                val painted = blendArgb(road, ink, alpha)
                val ratio = contrastRatio(painted, road)
                assertTrue("$setting dark=$dark $ratio", ratio >= 3.0)
            }
        }
    }

    @Test
    fun headerCardInkKeepsSevenToOneOnEveryWaterPalette() {
        SceneWater.entries.forEach { water ->
            listOf(false, true).forEach { dark ->
                val background = sportHeaderTextBackground(dark, water = water)
                val secondary = contrastRatio(SPORT_HEADER_INK_SECONDARY, background)
                assertTrue("$water dark=$dark $secondary", secondary >= 7.0)
                val bare = contrastRatio(SPORT_HEADER_INK_SECONDARY, sportHeaderSea(dark, water))
                assertTrue("$water dark=$dark bare $bare", bare >= 4.5)
            }
        }
    }
}
