// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SportMotifTest {
    @Test
    fun waterSportsMapToTheirOwnScene() {
        assertEquals(SportMotif.Wakesurf, SportMotif.fromTypeKey("wakesurfing"))
        assertEquals(SportMotif.Wakeboard, SportMotif.fromTypeKey("wakeboarding_v2"))
        assertEquals(SportMotif.Surf, SportMotif.fromTypeKey("surfing_v2"))
        assertEquals(SportMotif.Kitesurf, SportMotif.fromTypeKey("kiteboarding_v2"))
        assertEquals(SportMotif.Kitesurf, SportMotif.fromTypeKey("kitesurfing"))
        assertEquals(SportMotif.Windsurf, SportMotif.fromTypeKey("windsurfing_v2"))
        assertEquals(SportMotif.Wingfoil, SportMotif.fromTypeKey("wingfoil_v2"))
        assertEquals(SportMotif.Wingfoil, SportMotif.fromTypeKey("wing_foiling"))
        assertEquals(SportMotif.Foil, SportMotif.fromTypeKey("hydrofoil"))
        assertEquals(SportMotif.Foil, SportMotif.fromTypeKey("e_foil"))
        assertEquals(SportMotif.Foil, SportMotif.fromTypeKey("surf_foiling"))
        assertEquals(SportMotif.Sup, SportMotif.fromTypeKey("stand_up_paddleboarding_v2"))
        assertEquals(SportMotif.Waterski, SportMotif.fromTypeKey("water_skiing"))
    }

    @Test
    fun otherSportsAndIndoorVariants() {
        assertEquals(SportMotif.Run, SportMotif.fromTypeKey("running"))
        assertEquals(SportMotif.Trail, SportMotif.fromTypeKey("trail_running"))
        assertEquals(SportMotif.Treadmill, SportMotif.fromTypeKey("treadmill_running"))
        assertEquals(SportMotif.Walk, SportMotif.fromTypeKey("walking"))
        assertEquals(SportMotif.Hike, SportMotif.fromTypeKey("hiking"))
        assertEquals(SportMotif.Hike, SportMotif.fromTypeKey("mountaineering"))
        assertEquals(SportMotif.OpenWater, SportMotif.fromTypeKey("open_water_swimming"))
        assertEquals(SportMotif.PoolSwim, SportMotif.fromTypeKey("lap_swimming"))
        assertEquals(SportMotif.Bike, SportMotif.fromTypeKey("cycling"))
        assertEquals(SportMotif.IndoorBike, SportMotif.fromTypeKey("indoor_cycling"))
        assertEquals(SportMotif.Strength, SportMotif.fromTypeKey("strength_training"))
        assertEquals(SportMotif.Cardio, SportMotif.fromTypeKey("indoor_cardio"))
        assertEquals(SportMotif.Rowing, SportMotif.fromTypeKey("indoor_rowing"))
        assertEquals(SportMotif.Cardio, SportMotif.fromTypeKey("hiit"))
    }

    @Test
    fun boatsGymMachinesAndMatsMapToTheirOwnScene() {
        val boats = mapOf(
            "rowing" to SportMotif.Scull,
            "rowing_v2" to SportMotif.Scull,
            "kayaking" to SportMotif.Kayak,
            "kayaking_v2" to SportMotif.Kayak,
            "sailing" to SportMotif.Sailing,
            "sailing_v2" to SportMotif.Sailing,
            "sailing_race" to SportMotif.Sailing,
        )
        val gym = mapOf(
            "elliptical" to SportMotif.Elliptical,
            "stair_climbing" to SportMotif.Stairs,
            "yoga" to SportMotif.Yoga,
            "pilates" to SportMotif.Pilates,
        )
        (boats + gym).forEach { (key, motif) ->
            assertEquals(key, motif, SportMotif.fromTypeKey(key))
        }
        assertTrue(boats.values.all { it.isWater })
        assertTrue(gym.values.all { it.isIndoor })
    }

    /** The app knows no list of these keys: the words decide, in every form of the key. */
    @Test
    fun ballGamesAndClimbingAreFoundByTheirWord() {
        val cases = mapOf(
            "basketball" to SportMotif.Basketball,
            "soccer" to SportMotif.Football,
            "football" to SportMotif.Football,
            "football_v2" to SportMotif.Football,
            "golf" to SportMotif.Golf,
            "bouldering" to SportMotif.Climbing,
            "indoor_climbing" to SportMotif.Climbing,
        )
        cases.forEach { (key, motif) -> assertEquals(key, motif, SportMotif.fromTypeKey(key)) }
        assertTrue(SportMotif.Climbing.isIndoor)
        listOf(SportMotif.Basketball, SportMotif.Football, SportMotif.Golf).forEach {
            assertFalse(it.name, it.isIndoor || it.isWater || it.isWinter)
        }
    }

    @Test
    fun aWordOfAnotherSportCatchesNoKeyByAccident() {
        listOf("padel", "paddelball", "paddle_tennis", "platform_tennis").forEach {
            assertEquals(it, SportMotif.Padel, SportMotif.fromTypeKey(it))
        }
        assertEquals(SportMotif.Sup, SportMotif.fromTypeKey("stand_up_paddleboarding"))
        assertEquals(SportMotif.Rowing, SportMotif.fromTypeKey("indoor_rowing"))
        assertEquals(SportMotif.Windsurf, SportMotif.fromTypeKey("windsurfing"))
        assertEquals(SportMotif.Hike, SportMotif.fromTypeKey("mountaineering"))
        assertEquals(SportMotif.InlineSkate, SportMotif.fromTypeKey("inline_hockey"))
        assertEquals(SportMotif.Run, SportMotif.fromTypeKey("stair_running"))
        listOf(
            "paddling",
            "rafting",
            "whitewater_rafting_kayaking",
            "throwing",
            "ice_hockey",
            "parasailing",
            "american_football",
            "flag_football",
            "disc_golf",
            "ice_climbing",
            "floor_climbing",
            "outdoor_climbing",
            "mountain_climbing",
        ).forEach { assertNull(it, SportMotif.fromTypeKey(it)) }
    }

    @Test
    fun unknownTypesHaveNoArt() {
        assertNull(SportMotif.fromTypeKey(null))
        assertNull(SportMotif.fromTypeKey(""))
        assertNull(SportMotif.fromTypeKey("other"))
        assertNull(SportMotif.fromTypeKey("roller_skiing"))
    }

    @Test
    fun boardAndBoatSportsAreWaterSwimmingIsNot() {
        val water = setOf(
            SportMotif.Wakesurf,
            SportMotif.Wakeboard,
            SportMotif.Surf,
            SportMotif.Kitesurf,
            SportMotif.Windsurf,
            SportMotif.Wingfoil,
            SportMotif.Foil,
            SportMotif.Sup,
            SportMotif.Waterski,
            SportMotif.Scull,
            SportMotif.Kayak,
            SportMotif.Sailing,
        )
        SportMotif.entries.forEach { assertEquals(it.name, it in water, it.isWater) }
        assertFalse(SportMotif.OpenWater.isWater)
        assertFalse(SportMotif.PoolSwim.isWater)
    }

    @Test
    fun winterSportsMapToTheirOwnSnowScene() {
        val cases = mapOf(
            "resort_skiing" to SportMotif.AlpineSki,
            "resort_skiing_snowboarding" to SportMotif.AlpineSki,
            "resort_skiing_snowboarding_ws" to SportMotif.AlpineSki,
            "resort_snowboarding" to SportMotif.Snowboard,
            "backcountry_snowboarding" to SportMotif.Snowboard,
            "backcountry_skiing" to SportMotif.SkiTouring,
            "backcountry_skiing_snowboarding_ws" to SportMotif.SkiTouring,
            "cross_country_skiing_ws" to SportMotif.XcClassic,
            "cross_country_skiing" to SportMotif.XcClassic,
            "skate_skiing_ws" to SportMotif.XcSkate,
            "snow_shoe_ws" to SportMotif.Snowshoe,
            "skating_ws" to SportMotif.IceSkate,
            "ice_skating" to SportMotif.IceSkate,
            // not snow: water skiing keeps the boat
            "waterskiing" to SportMotif.Waterski,
            "water_skiing" to SportMotif.Waterski,
        )
        cases.forEach { (key, motif) -> assertEquals(key, motif, SportMotif.fromTypeKey(key)) }
        cases.values.filter {
            it != SportMotif.Waterski
        }.forEach { assertTrue(it.name, it.isWinter) }
        assertFalse(SportMotif.Waterski.isWinter)
    }

    @Test
    fun theWholeBoardFamilyHasAScene() {
        val cases = mapOf(
            "skate_boarding" to SportMotif.Skateboard,
            "skateboarding" to SportMotif.Skateboard,
            "longboarding" to SportMotif.Skateboard,
            "inline_skating" to SportMotif.InlineSkate,
            "roller_skating" to SportMotif.InlineSkate,
            "scooter" to SportMotif.Scooter,
            "e_scooter" to SportMotif.Scooter,
            "resort_snowboarding" to SportMotif.Snowboard,
            "kiteboarding_v2" to SportMotif.Kitesurf,
            "kite_foiling" to SportMotif.Kitesurf,
            "windsurfing_v2" to SportMotif.Windsurf,
            "stand_up_paddleboarding_v2" to SportMotif.Sup,
            "wakeboarding" to SportMotif.Wakeboard,
            "wakesurfing" to SportMotif.Wakesurf,
            "surfing_v2" to SportMotif.Surf,
        )
        cases.forEach { (key, motif) -> assertEquals(key, motif, SportMotif.fromTypeKey(key)) }
        listOf(SportMotif.Skateboard, SportMotif.InlineSkate, SportMotif.Scooter).forEach {
            assertFalse(it.name, it.isWater || it.isWinter)
        }
    }

    @Test
    fun racketSportsMapToTheirCourts() {
        val cases = mapOf(
            "tennis" to SportMotif.Tennis,
            "tennis_v2" to SportMotif.Tennis,
            "padel" to SportMotif.Padel,
            "paddelball" to SportMotif.Padel,
            "platform_tennis" to SportMotif.Padel,
            "pickleball" to SportMotif.Pickleball,
            "badminton" to SportMotif.Badminton,
            "table_tennis" to SportMotif.TableTennis,
            "squash" to SportMotif.Squash,
            "racquetball" to SportMotif.Squash,
        )
        cases.forEach { (key, motif) -> assertEquals(key, motif, SportMotif.fromTypeKey(key)) }
        val indoor = setOf(SportMotif.Badminton, SportMotif.TableTennis, SportMotif.Squash)
        cases.values.forEach { assertEquals(it.name, it in indoor, it.isIndoor) }
    }

    @Test
    fun runningAndCyclingVariantsGetTheirOwnScenes() {
        val cases = mapOf(
            "running" to SportMotif.Run,
            "street_running" to SportMotif.Run,
            "track_running" to SportMotif.Track,
            "trail_running" to SportMotif.Trail,
            "ultra_run" to SportMotif.Trail,
            "obstacle_run" to SportMotif.Trail,
            "treadmill_running" to SportMotif.Treadmill,
            "indoor_running" to SportMotif.Treadmill,
            "virtual_run" to SportMotif.Treadmill,
            "road_biking" to SportMotif.Bike,
            "cycling" to SportMotif.Bike,
            "e_bike_fitness" to SportMotif.Bike,
            "mountain_biking" to SportMotif.Mtb,
            "e_bike_mountain" to SportMotif.Mtb,
            "gravel_cycling" to SportMotif.Gravel,
            "cyclocross" to SportMotif.Gravel,
            "indoor_cycling" to SportMotif.IndoorBike,
            "virtual_ride" to SportMotif.IndoorBike,
        )
        cases.forEach { (key, motif) -> assertEquals(key, motif, SportMotif.fromTypeKey(key)) }
        assertTrue(SportMotif.Treadmill.isIndoor && SportMotif.IndoorBike.isIndoor)
        assertFalse(
            SportMotif.Mtb.isIndoor || SportMotif.Gravel.isIndoor || SportMotif.Track.isIndoor,
        )
    }
}
