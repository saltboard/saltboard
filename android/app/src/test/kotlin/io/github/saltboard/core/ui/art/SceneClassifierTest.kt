// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Local scenes (docs/ux-art.md §7.2): the offline region grid and the setting rules. */
class SceneClassifierTest {
    private fun classify(
        lat: Double?,
        lon: Double?,
        date: String?,
        elevation: Double? = null,
        motif: SportMotif? = SportMotif.Walk,
    ) = SceneClassifier.classify(lat, lon, date?.let(LocalDate::parse), elevation, motif)

    @Test
    fun regionGridKnowsSeaCoastInlandAndDesert() {
        assertEquals(SceneRegion.Water, SceneRegions.at(30.0, -40.0)) // mid-Atlantic
        assertEquals(SceneRegion.Coast, SceneRegions.at(38.72, -9.14)) // Lisbon
        assertEquals(SceneRegion.Coast, SceneRegions.at(25.20, 55.27)) // Dubai
        assertEquals(SceneRegion.Inland, SceneRegions.at(52.23, 21.01)) // Warsaw
        assertEquals(SceneRegion.Desert, SceneRegions.at(23.0, 10.0)) // Sahara
        assertEquals(SceneRegion.Desert, SceneRegions.at(24.71, 46.68)) // Riyadh, arid interior
    }

    @Test
    fun regionGridWrapsLongitudeAndClampsThePoles() {
        assertEquals(SceneRegions.at(10.0, -170.0), SceneRegions.at(10.0, 190.0))
        SceneRegions.at(90.0, 0.0)
        SceneRegions.at(-90.0, 179.999)
    }

    @Test
    fun dubaiInDecemberIsTheTropicalCoast() {
        assertEquals(SceneSetting.Tropical, classify(25.20, 55.27, "2026-12-03"))
    }

    @Test
    fun osloInJanuaryIsWinter() {
        assertEquals(SceneSetting.Winter, classify(59.91, 10.75, "2027-01-15", elevation = 20.0))
    }

    @Test
    fun zakopaneAtAThousandMetresInFebruaryIsWinter() {
        assertEquals(SceneSetting.Winter, classify(49.30, 19.95, "2027-02-10", elevation = 1000.0))
    }

    @Test
    fun lisbonInJulyIsATemperateCoast() {
        assertEquals(SceneSetting.Coast, classify(38.72, -9.14, "2026-07-20", elevation = 10.0))
    }

    @Test
    fun chamonixAt2500MetresInAugustIsTheMountains() {
        assertEquals(
            SceneSetting.Mountains,
            classify(45.92, 6.87, "2026-08-12", elevation = 2500.0),
        )
    }

    @Test
    fun southernHemisphereSeasonsFlip() {
        // Queenstown, New Zealand: July is deep winter, January is summer.
        assertEquals(SceneSetting.Winter, classify(-45.03, 168.66, "2026-07-10", elevation = 330.0))
        assertEquals(
            SceneSetting.Countryside,
            classify(-45.03, 168.66, "2027-01-10", elevation = 330.0),
        )
        // Oslo in July is no winter.
        assertEquals(
            SceneSetting.Countryside,
            classify(59.91, 10.75, "2026-07-10", elevation = 20.0),
        )
    }

    @Test
    fun noGpsKeepsTheDefaultScene() {
        assertEquals(SceneSetting.Tropical, classify(null, null, "2027-01-15"))
        assertEquals(SceneSetting.Tropical, classify(59.91, null, "2027-01-15"))
        assertEquals(SceneSetting.Tropical, classify(0.0, 0.0, "2027-01-15"))
        assertEquals(SceneSetting.Tropical, classify(Double.NaN, 10.0, "2027-01-15"))
    }

    @Test
    fun withoutADateThereIsNoSeasonButStillAPlace() {
        assertEquals(SceneSetting.Countryside, classify(59.91, 10.75, null))
        assertEquals(SceneSetting.Desert, classify(23.0, 10.0, null))
    }

    @Test
    fun inlandPlacesAreCountrysideOrDesert() {
        assertEquals(SceneSetting.Countryside, classify(52.23, 21.01, "2026-06-01")) // Warsaw
        assertEquals(SceneSetting.Desert, classify(24.71, 46.68, "2026-12-01")) // Riyadh
    }

    @Test
    fun waterSportsRideOnALakeInlandAndOnTheSeaAtACoast() {
        fun onLake(lat: Double, lon: Double) =
            classify(lat, lon, "2026-06-01", motif = SportMotif.Wakesurf).isLake
        assertTrue(onLake(52.23, 21.01)) // Warsaw, countryside
        assertTrue(onLake(24.71, 46.68)) // Riyadh, desert
        assertFalse(onLake(38.72, -9.14)) // Lisbon
        assertFalse(onLake(25.20, 55.27)) // Dubai
    }

    @Test
    fun hikesStartInTheMountainsLower() {
        val date = "2026-08-01"
        assertEquals(
            SceneSetting.Mountains,
            classify(46.5, 8.0, date, elevation = 1100.0, motif = SportMotif.Hike),
        )
        assertEquals(
            SceneSetting.Countryside,
            classify(46.5, 8.0, date, elevation = 1100.0, motif = SportMotif.Run),
        )
    }

    @Test
    fun snowLineFallsTowardsThePoles() {
        assertEquals(0.0, SceneClassifier.snowLine(60.0), 0.0)
        assertEquals(1500.0, SceneClassifier.snowLine(35.0), 0.0)
        assertTrue(SceneClassifier.snowLine(45.0) < SceneClassifier.snowLine(40.0))
        assertTrue(SceneClassifier.snowLine(10.0) > 5000.0)
    }

    @Test
    fun onlyScenesThatChangeOfferTheSwitch() {
        assertFalse(sceneChanges(SportMotif.Walk, SceneSetting.Tropical))
        assertTrue(sceneChanges(SportMotif.Walk, SceneSetting.Winter))
        assertTrue(sceneChanges(SportMotif.Wakesurf, SceneSetting.Coast))
        assertTrue(sceneChanges(SportMotif.Wakesurf, SceneSetting.Desert))
        assertTrue(sceneChanges(SportMotif.OpenWater, SceneSetting.Winter))
        assertFalse(sceneChanges(SportMotif.PoolSwim, SceneSetting.Winter))
    }

    @Test
    fun surfModeAlwaysPicksTheTropicalScene() {
        SceneSetting.entries.forEach { auto ->
            assertEquals(SceneSetting.Tropical, effectiveSceneSetting(auto, surfMode = true))
            assertEquals(auto, effectiveSceneSetting(auto, surfMode = false))
        }
    }

    @Test
    fun snowSportsAreAlwaysWinterUntilSurfMode() {
        val winter = SportMotif.entries.filter { it.isWinter }
        winter.forEach { motif ->
            // Dubai in July and no GPS at all: still snow for a ski day (an indoor slope, or
            // no fix).
            assertEquals(
                SceneSetting.Winter,
                SceneClassifier.classify(25.1, 55.2, null, 0.0, motif),
            )
            assertEquals(
                SceneSetting.Winter,
                SceneClassifier.classify(null, null, null, null, motif),
            )
            assertTrue(sceneChanges(motif, SceneSetting.Winter))
            assertEquals(
                SceneSetting.Tropical,
                effectiveSceneSetting(SceneSetting.Winter, surfMode = true),
            )
        }
    }
}
