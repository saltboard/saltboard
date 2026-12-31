// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The places that a person can choose for the image (docs/ux-art.md §7.8). */
class ScenePlaceTest {
    private val automatic = SceneSetting.entries.filter { it.place == null }
    private val city = listOf(ScenePlace.City)
    private val forest = listOf(ScenePlace.Forest)
    private val all = ScenePlace.entries.toList()

    @Test
    fun eachSportHasThePlacesThatMakeSense() {
        fun places(vararg motifs: SportMotif, snow: Boolean = false) = motifs.map {
            choosablePlaces(it, if (snow) SceneSetting.Winter else SceneSetting.Coast)
        }.distinct().single()
        val built = listOf(ScenePlace.City, ScenePlace.Park)
        val green = listOf(ScenePlace.Forest, ScenePlace.Park)
        assertEquals(all, places(SportMotif.Run, SportMotif.Walk, SportMotif.Bike))
        assertEquals(all, places(SportMotif.Run, SportMotif.Walk, SportMotif.Bike, snow = true))
        assertEquals(forest, places(SportMotif.Trail, SportMotif.Hike, SportMotif.Mtb))
        assertEquals(green, places(SportMotif.Gravel))
        assertEquals(built, places(SportMotif.Skateboard, SportMotif.Tennis, SportMotif.Track))
        assertEquals(city + forest, places(SportMotif.Scull, SportMotif.Kayak, SportMotif.Sup))
        assertEquals(green, places(SportMotif.XcClassic, SportMotif.IceSkate, snow = true))
        // In snow the courts are in the hall, and nobody skates on a forest path or plays golf.
        assertEquals(emptyList<ScenePlace>(), places(SportMotif.Tennis, snow = true))
        assertEquals(emptyList<ScenePlace>(), places(SportMotif.Golf, snow = true))
        assertEquals(built, places(SportMotif.InlineSkate, snow = true))
        val none = SportMotif.entries.filter { it.isIndoor } +
            listOf(SportMotif.AlpineSki, SportMotif.Snowboard, SportMotif.SkiTouring) +
            SportMotif.Surf
        none.forEach { motif ->
            automatic.forEach { assertTrue("$motif", choosablePlaces(motif, it).isEmpty()) }
        }
        assertTrue(choosablePlaces(null, SceneSetting.Coast).isEmpty())
    }

    /**
     * The scene of [motif] with a choice of [place], for every setting and with Surf mode on and
     * off.
     */
    private fun checkChoice(motif: SportMotif, place: ScenePlace) = automatic.forEach { auto ->
        listOf(false to auto, true to SceneSetting.Tropical).forEach { (surfMode, without) ->
            val label = "$motif $auto surfMode=$surfMode $place"
            assertEquals(label, without, effectiveSceneSetting(motif, auto, surfMode, null))
            val setting = effectiveSceneSetting(motif, auto, surfMode, place)
            val has = place in choosablePlaces(motif, auto)
            assertEquals(label, if (has) place else null, setting.place)
            if (has) {
                assertEquals(label, auto.isSnowy, setting.isSnowy)
            } else {
                assertEquals(label, without, setting)
            }
            assertTrue(label, sportArtScene(motif, setting).layers.isNotEmpty())
        }
    }

    @Test
    fun theChosenPlaceWinsOverSurfModeAndTheAutomaticSetting() {
        SportMotif.entries.forEach { motif ->
            ScenePlace.entries.forEach { checkChoice(motif, it) }
        }
        // The generic backdrop, without the scene of a sport, knows no places.
        assertEquals(
            SceneSetting.Coast,
            effectiveSceneSetting(null, SceneSetting.Coast, false, ScenePlace.City),
        )
        assertNull(placeSetting(SportMotif.Run, SceneSetting.Coast, null))
    }

    @Test
    fun theAppNeverPicksAPlaceByItself() {
        val dates = listOf(null, LocalDate.of(2027, 1, 15), LocalDate.of(2026, 7, 1))
        val sports = listOf(SportMotif.Run, SportMotif.Kayak, SportMotif.XcClassic)
        val grid = (-90..90 step 15).flatMap { lat ->
            (-180..180 step 15).map { lon -> lat.toDouble() to lon.toDouble() }
        }
        val settings = grid.flatMap { (lat, lon) ->
            dates.flatMap { date ->
                sports.map { SceneClassifier.classify(lat, lon, date, 5.0, it) }
            }
        }
        assertTrue(settings.toSet().toString(), settings.all { it.place == null })
    }

    @Test
    fun everyPlaceIsAPictureOfItsOwnWithTheFigureOfTheSport() {
        SportMotif.entries.forEach { motif ->
            val auto = if (motif.isWinter) SceneSetting.Winter else SceneSetting.Countryside
            val looks = (scenePlaces(motif) + auto).map { setting ->
                assertEquals("$motif $setting", sportCore(motif, auto), sportCore(motif, setting))
                sportArtScene(motif, setting).layers.map { it.d to it.light }
            }
            assertEquals(motif.name, looks.size, looks.distinct().size)
        }
    }

    @Test
    fun aPathInTheCityAndTheParkHasLampsAndOneInTheForestAHeadlamp() {
        fun kinds(setting: SceneSetting) =
            sportArtScene(SportMotif.Run, setting).under(SceneLight.Moon).parts.map { it.kind }
        scenePlaces(SportMotif.Run).forEach { setting ->
            val lamps = ScenePartKind.Lamp in kinds(setting)
            assertEquals("$setting", setting.place != ScenePlace.Forest, lamps)
        }
        // In the forest it always shines, so it is no part that an image may leave out.
        assertTrue(ScenePartKind.Headlamp !in kinds(SceneSetting.Forest))
        assertNotEquals(
            sportArtScene(SportMotif.Run, SceneSetting.Forest).under(SceneLight.Moon).layers.size,
            sportArtScene(SportMotif.Run, SceneSetting.Forest).under(SceneLight.LowSun).layers.size,
        )
    }
}
