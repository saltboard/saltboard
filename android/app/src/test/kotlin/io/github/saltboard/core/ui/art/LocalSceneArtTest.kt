// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import io.github.saltboard.core.ui.theme.contrastRatio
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
    private val water = SportMotif.entries.filter { it.isWater } + SportMotif.OpenWater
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
    fun theOpenCoastRecoloursTheWaterScenesAndKeepsTheirGeometry() {
        water.forEach { motif ->
            val base = sportArtScene(motif)
            val coast = sportArtScene(motif, SceneSetting.Coast)
            assertEquals(motif.name, base.layers.map { it.d }, coast.layers.map { it.d })
            assertNotEquals(motif.name, base.layers.map { it.light }, coast.layers.map { it.light })
            assertEquals(motif.name, base.parts, coast.parts)
        }
    }

    @Test
    fun inlandWaterHasAFarShoreAcrossTheWholeHorizonAndTheSeaHasNone() {
        SceneSetting.entries.forEach { setting ->
            val shore = waterShore(setting)
            assertEquals("$setting", setting.isLake, shore.isNotEmpty())
            if (!setting.isLake) return@forEach
            // The land reaches past both sides and stands higher than the waterline.
            val points = shore.first().d.split('M', 'L', 'Z').filter { it.isNotEmpty() }
                .map { point -> point.split(',').map(String::toFloat) }
            assertTrue(
                "$setting",
                points.minOf { it[0] } <= -400f && points.maxOf { it[0] } >= 1000f,
            )
            assertTrue("$setting", points.minOf { it[1] } < 110f)
            water.forEach { motif ->
                val layers = sportArtScene(motif, setting).layers
                assertEquals(
                    "$motif $setting",
                    shore.map { it.d },
                    layers.drop(WATER_SHORE_AT).take(shore.size).map { it.d },
                )
            }
        }
    }

    @Test
    fun theSunOfALakeKeepsItsReflectionAndHasPlacesOverTheShore() {
        water.forEach { motif ->
            SceneSetting.entries.filter { it.isLake }.forEach { setting ->
                val scene = sportArtScene(motif, setting)
                val sun = scene.parts.single { it.kind == ScenePartKind.Sun }
                val (disc, glint) = sun.layers
                assertEquals("$motif $setting", 1, disc)
                assertEquals("$motif $setting", WATER_SHORE_AT + waterShore(setting).size, glint)
                assertTrue("$motif $setting", checkNotNull(sun.spans).isNotEmpty())
            }
        }
    }

    @Test
    fun surfInlandRidesASmallerWaveThanAtSea() {
        val sea = sportCore(SportMotif.Surf, SceneSetting.Coast)
        val river = sportCore(SportMotif.Surf, SceneSetting.Countryside)
        assertTrue(sea.reach.height > 1.5f * river.reach.height)
        (water - SportMotif.Surf).forEach { motif ->
            assertEquals(
                motif.name,
                sportCore(motif, SceneSetting.Coast),
                sportCore(motif, SceneSetting.Countryside),
            )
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
    fun figureInkKeepsThreeToOneOnTheRoadAndThePavingInEverySetting() {
        // A runner, cyclist or skater on the road or the paved path (#249): the ink, at its opacity,
        // over their colour must reach the 3:1 of a graphical object in both themes.
        SceneSetting.entries.forEach { setting ->
            listOf(false, true).forEach { dark ->
                val ink = sceneFigureInk(dark).toInt()
                val alpha = ((ink ushr 24) and 0xFF) / 255f
                sceneRoadColors(setting, dark).map(Long::toInt).forEach { road ->
                    val ratio = contrastRatio(blendArgb(road, ink, alpha), road)
                    assertTrue("$setting dark=$dark $ratio", ratio >= 3.0)
                }
            }
        }
    }
}
