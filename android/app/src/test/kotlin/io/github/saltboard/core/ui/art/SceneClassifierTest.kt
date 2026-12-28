// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import java.time.LocalDate
import java.util.Locale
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
        // The ski fields above Queenstown, New Zealand: July is deep winter, January is summer.
        val slopes = 1600.0
        assertEquals(
            SceneSetting.Winter,
            classify(-45.03, 168.66, "2026-07-10", elevation = slopes),
        )
        assertEquals(
            SceneSetting.Mountains,
            classify(-45.03, 168.66, "2027-01-10", elevation = slopes),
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

    private class Place(val name: String, val lat: Double, val lon: Double, val elevation: Double)

    private val paris = Place("Paris", 48.86, 2.35, 35.0)
    private val copenhagen = Place("Copenhagen", 55.68, 12.57, 5.0)
    private val edinburgh = Place("Edinburgh", 55.95, -3.19, 50.0)
    private val hamburg = Place("Hamburg", 53.55, 10.0, 10.0)
    private val berlin = Place("Berlin", 52.52, 13.4, 35.0)
    private val milan = Place("Milan", 45.46, 9.19, 120.0)
    private val vancouver = Place("Vancouver", 49.28, -123.12, 5.0)
    private val newYork = Place("New York", 40.71, -74.0, 10.0)
    private val beijing = Place("Beijing", 39.9, 116.4, 45.0)
    private val oslo = Place("Oslo", 59.91, 10.75, 20.0)
    private val helsinki = Place("Helsinki", 60.17, 24.94, 10.0)
    private val warsaw = Place("Warsaw", 52.23, 21.01, 100.0)
    private val moscow = Place("Moscow", 55.75, 37.62, 150.0)
    private val montreal = Place("Montreal", 45.5, -73.57, 30.0)
    private val minneapolis = Place("Minneapolis", 44.98, -93.27, 250.0)
    private val denver = Place("Denver", 39.74, -104.99, 1600.0)
    private val sapporo = Place("Sapporo", 43.06, 141.35, 20.0)
    private val chamonix = Place("Chamonix", 45.92, 6.87, 1035.0)
    private val zakopane = Place("Zakopane", 49.3, 19.95, 850.0)
    private val highAlps = Place("the Alps at 2000 m", 46.5, 8.0, 2000.0)
    private val tromso = Place("Tromso", 69.65, 18.96, 10.0)
    private val kiruna = Place("Kiruna", 67.86, 20.23, 430.0)
    private val rovaniemi = Place("Rovaniemi", 66.5, 25.73, 80.0)
    private val lisbon = Place("Lisbon", 38.72, -9.14, 10.0)

    private fun assertSnow(date: String, snowy: List<Place>, bare: List<Place>) {
        fun isWinter(place: Place) =
            classify(place.lat, place.lon, date, place.elevation) == SceneSetting.Winter
        val missing = snowy.filterNot(::isWinter).map { it.name }
        val wrong = bare.filter(::isWinter).map { it.name }
        assertEquals("$date: no snow in $missing, snow in $wrong", 0, missing.size + wrong.size)
    }

    @Test
    fun inDeepWinterSnowLiesBehindLandAndInTheNorthNotBehindTheOcean() = assertSnow(
        "2027-01-15",
        snowy = listOf(
            oslo, helsinki, warsaw, moscow, montreal, minneapolis, denver, sapporo, chamonix,
            zakopane, highAlps, tromso, kiruna, rovaniemi,
        ),
        bare = listOf(
            paris, copenhagen, edinburgh, hamburg, berlin, milan, vancouver, newYork, beijing,
            lisbon,
        ),
    )

    @Test
    fun inNovemberSnowHasComeOnlyToTheFarNorthTheColdInlandAndTheHighMountains() = assertSnow(
        "2026-11-15",
        snowy = listOf(moscow, highAlps, tromso, kiruna, rovaniemi),
        bare = listOf(
            oslo, helsinki, warsaw, zakopane, montreal, minneapolis, denver, sapporo, chamonix,
            paris, copenhagen, edinburgh, berlin,
        ),
    )

    @Test
    fun inMarchMoreSnowIsLeftThanNovemberBrings() = assertSnow(
        "2027-03-10",
        snowy = listOf(
            moscow, warsaw, zakopane, denver, highAlps, tromso, kiruna, rovaniemi, oslo,
            helsinki, montreal, minneapolis,
        ),
        bare = listOf(
            sapporo, paris, copenhagen, edinburgh, hamburg, berlin, milan, chamonix,
            vancouver, newYork, beijing, lisbon,
        ),
    )

    @Test
    fun inAprilOnlyLaplandAndTheHighAlpsAreWhite() {
        assertSnow(
            "2027-04-15",
            snowy = listOf(highAlps, tromso, kiruna, rovaniemi),
            bare = listOf(moscow, oslo, helsinki, zakopane, chamonix, montreal),
        )
        assertSnow("2027-05-15", snowy = emptyList(), bare = listOf(highAlps, tromso, kiruna))
    }

    @Test
    fun inAntarcticaSnowLiesAllYear() {
        // The South Shetland Islands, the coast of the Ross Sea and the South Pole.
        val south = listOf(
            Place("King George Island", -62.2, -58.96, 10.0),
            Place("McMurdo", -77.85, 166.67, 10.0),
            Place("the South Pole", -90.0, 0.0, 2835.0),
        )
        (1..12).forEach { month ->
            assertSnow("2026-%02d-15".format(Locale.ROOT, month), snowy = south, bare = emptyList())
        }
        south.forEach {
            assertEquals(it.name, SceneSetting.Winter, classify(it.lat, it.lon, null, it.elevation))
        }
        // The tip of South America has a summer, and so has the far north.
        assertSnow(
            "2027-01-15",
            snowy = emptyList(),
            bare = listOf(Place("Ushuaia", -54.8, -68.3, 20.0)),
        )
        assertSnow("2026-07-15", snowy = emptyList(), bare = listOf(tromso))
    }

    @Test
    fun theSnowLineFallsFromTheEquatorToThePoles() {
        val date = LocalDate.parse("2027-01-15")
        // Down the Atlantic, where the air comes from the sea, and across Asia, where it does not.
        listOf(-20.0, 90.0).forEach { lon ->
            val lines = (0..80).map {
                checkNotNull(SceneClassifier.snowLine(it.toDouble(), lon, date))
            }
            assertTrue("$lon: $lines", lines.zipWithNext().all { (a, b) -> b <= a })
            assertEquals(0.0, lines.last(), 0.0)
            assertTrue(lines.first() > 5000.0)
        }
        assertEquals(null, SceneClassifier.snowLine(70.0, 90.0, LocalDate.parse("2027-07-15")))
    }

    @Test
    fun waterToTheWestIsHighBehindAnOceanAndLowBehindLand() {
        fun share(place: Place) =
            SceneRegions.waterToTheWest(place.lat, place.lon, SceneClassifier.AIR_KM)
        assertTrue(share(paris) > 0.7)
        assertTrue(share(warsaw) < 0.2)
        assertEquals(1.0, SceneRegions.waterToTheWest(30.0, -40.0, 500.0), 0.0) // mid-Atlantic
        // From the Chatham Islands across the date line to New Zealand and the sea behind it.
        assertTrue(SceneRegions.waterToTheWest(-44.0, -176.5, SceneClassifier.AIR_KM) in 0.7..0.95)
        // Around the poles: the sea in the north, land in the south.
        assertEquals(1.0, SceneRegions.waterToTheWest(90.0, 0.0, SceneClassifier.AIR_KM), 0.0)
        assertEquals(0.0, SceneRegions.waterToTheWest(-90.0, 0.0, SceneClassifier.AIR_KM), 0.0)
    }

    @Test
    fun aCoastInWinterIsTheOpenSeaForWaterSportsAndSnowForTheOthers() {
        val january = "2027-01-15"
        fun at(place: Place, motif: SportMotif) =
            classify(place.lat, place.lon, january, place.elevation, motif)
        // Helsinki is on the coast, Moscow far from it.
        listOf(SportMotif.Surf, SportMotif.Sup, SportMotif.OpenWater).forEach { motif ->
            assertEquals(motif.name, SceneSetting.WinterCoast, at(helsinki, motif))
            assertEquals(motif.name, SceneSetting.Winter, at(moscow, motif))
            assertEquals(motif.name, SceneSetting.Coast, at(copenhagen, motif))
        }
        listOf(SportMotif.Run, SportMotif.Hike, SportMotif.XcClassic).forEach { motif ->
            assertEquals(motif.name, SceneSetting.Winter, at(helsinki, motif))
        }
        assertFalse(SceneSetting.WinterCoast.isLake)
        assertTrue(SceneSetting.Winter.isLake)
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
