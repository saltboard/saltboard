// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The family scenes (SportArtFamilyData.kt, docs/ux-art.md §8). */
class FamilySceneTest {
    private val local =
        SceneSetting.entries.filter { it.place == null && it != SceneSetting.Tropical }

    @Test
    fun everyFamilySportHasASceneInEverySetting() {
        FAMILY_MOTIFS.forEach { motif ->
            sceneSettings(motif).forEach { setting ->
                val scene = familyScene(motif, setting)
                assertNotNull("$motif $setting", scene)
                assertTrue(scene!!.layers.size > 4)
                assertEquals(600f, scene.width)
                assertEquals(216f, scene.height)
            }
            assertNotNull(familyCore(motif))
            SceneSetting.entries.forEach { setting ->
                assertEquals(familyCore(motif), sportCore(motif, setting))
            }
        }
        SportMotif.entries.filter { it !in FAMILY_MOTIFS }.forEach {
            assertNull(it.name, familyScene(it, SceneSetting.Tropical))
            assertNull(it.name, familyCore(it))
        }
    }

    @Test
    fun snowSportsAreSnowyEverywhereAndTwistedInSurfMode() {
        val winter = SportMotif.entries.filter { it.isWinter }
        assertTrue(winter.all { it in FAMILY_MOTIFS })
        winter.forEach { motif ->
            val snowy = sportArtScene(motif, SceneSetting.Winter).layers.map { it.d }
            local.forEach { setting ->
                assertEquals(
                    "$motif $setting",
                    snowy,
                    sportArtScene(motif, setting).layers.map {
                        it.d
                    },
                )
            }
            // Surf mode: the twist (a beach behind the snow) is a different picture.
            assertNotEquals(
                motif.name,
                snowy,
                sportArtScene(motif, SceneSetting.Tropical).layers.map {
                    it.d
                },
            )
        }
    }

    @Test
    fun theCoreSitsInsideTheViewport() {
        FAMILY_MOTIFS.forEach { motif ->
            val box = checkNotNull(familyCore(motif)).reach
            assertTrue(motif.name, box.top > 0f && box.bottom < 216f)
            assertTrue(motif.name, box.left > 60f && box.right < 540f)
            assertTrue(motif.name, box.width > 10f && box.height > 20f)
        }
    }

    @Test
    fun indoorSportsLookTheSameEverywhereAndOfferNoSwitch() {
        val indoor = SportMotif.entries.filter { it.isIndoor }
        assertTrue(indoor.all { it in FAMILY_MOTIFS })
        indoor.forEach { motif ->
            fun look(setting: SceneSetting) =
                sportArtScene(motif, setting).layers.map { Triple(it.d, it.light, it.dark) }

            val base = look(SceneSetting.Tropical)
            sceneSettings(motif).forEach { setting ->
                assertEquals("$motif $setting", base, look(setting))
                assertTrue(!sceneChanges(motif, setting))
            }
        }
    }

    @Test
    fun everyIndoorSceneShowsAPersonAndNoSunOverTheSea() {
        SportMotif.entries.filter { it.isIndoor }.forEach { motif ->
            assertNotNull(motif.name, checkNotNull(familyCore(motif)).person)
            val parts = sportArtScene(motif, SceneSetting.Tropical).parts
            assertTrue(motif.name, parts.none { it.kind == ScenePartKind.Sun })
        }
    }

    @Test
    fun theWallsOfTheSquashCourtEndUnderACeilingAcrossTheWholePicture() {
        // The share image stretches the scene's top row upwards: a wall in it would run up behind
        // the map.
        val top = sportArtScene(SportMotif.Squash, SceneSetting.Tropical).layers
            .map { layer -> layer.rings().flatten() }
            .last { points -> points.any { it.y <= 0f } }
        assertTrue(top.minOf { it.x } <= -400f && top.maxOf { it.x } >= 1000f)
        assertTrue(top.filter { it.x <= -400f || it.x >= 1000f }.maxOf { it.y } in 20f..100f)
    }

    @Test
    fun outdoorCourtsMoveIntoTheHallInWinter() {
        val hall = sportArtScene(SportMotif.Badminton, SceneSetting.Coast).layers.first().d
        listOf(
            SportMotif.Tennis,
            SportMotif.Padel,
            SportMotif.Pickleball,
            SportMotif.Basketball,
        ).forEach { motif ->
            assertEquals(
                motif.name,
                hall,
                sportArtScene(motif, SceneSetting.Winter).layers.first().d,
            )
            assertNotEquals(
                motif.name,
                hall,
                sportArtScene(motif, SceneSetting.Coast).layers.first().d,
            )
        }
    }

    @Test
    fun footballAndGolfStayOutdoorsInWinterOnBareGround() {
        val hall = sportArtScene(SportMotif.Badminton, SceneSetting.Winter).layers.first().d
        val bare = sportArtScene(SportMotif.Skateboard, SceneSetting.Winter).layers.first()
        listOf(SportMotif.Football, SportMotif.Golf).forEach { motif ->
            val sky = sportArtScene(motif, SceneSetting.Winter).layers.first()
            assertNotEquals(motif.name, hall, sky.d)
            assertEquals(motif.name, bare.light, sky.light)
        }
    }
}
