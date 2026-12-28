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
    private val local = SceneSetting.entries - SceneSetting.Tropical

    @Test
    fun everyFamilySportHasASceneInEverySetting() {
        FAMILY_MOTIFS.forEach { motif ->
            SceneSetting.entries.forEach { setting ->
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
        SportMotif.entries.filter { it.isIndoor && it in FAMILY_MOTIFS }.forEach { motif ->
            val base = sportArtScene(motif, SceneSetting.Tropical).layers.map { it.d }
            SceneSetting.entries.forEach { setting ->
                assertEquals(
                    "$motif $setting",
                    base,
                    sportArtScene(motif, setting).layers.map {
                        it.d
                    },
                )
                assertTrue(!sceneChanges(motif, setting))
            }
        }
    }

    @Test
    fun outdoorCourtsMoveIntoTheHallInWinter() {
        val hall = sportArtScene(SportMotif.Badminton, SceneSetting.Coast).layers.first().d
        listOf(SportMotif.Tennis, SportMotif.Padel, SportMotif.Pickleball).forEach { motif ->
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
}
