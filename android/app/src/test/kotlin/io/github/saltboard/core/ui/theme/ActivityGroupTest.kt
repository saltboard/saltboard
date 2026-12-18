// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Rowing
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material.icons.filled.Surfing
import io.github.saltboard.core.metric.ActivityGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Garmin `typeKey` → activity group and type icon (#170): indoor cardio machines are matched by
 * their exact keys, so a rowing machine or an elliptical is indoor cardio, while rowing on the
 * water stays a water sport, like kite, foil and water ski sports. Both rowing types show the
 * rower, never the surfer.
 */
class ActivityGroupTest {
    private fun group(key: String?) = ActivityGroup.fromTypeKey(key)

    @Test
    fun indoorCardioMachinesAreStrengthAndCardio() {
        listOf("indoor_rowing", "INDOOR_ROWING", "indoor_rowing_v2", "elliptical", "stair_climbing")
            .forEach { assertEquals(it, ActivityGroup.StrengthCardio, group(it)) }
    }

    @Test
    fun rowingOnTheWaterStaysAWaterSport() {
        assertEquals(ActivityGroup.WaterSports, group("rowing"))
        assertEquals(ActivityGroup.WaterSports, group("rowing_v2"))
    }

    @Test
    fun otherMachinesKeepTheirSportsGroup() {
        // Treadmill and indoor bike keep their sport's icon and colour.
        assertEquals(ActivityGroup.Run, group("treadmill_running"))
        assertEquals(ActivityGroup.Run, group("indoor_running"))
        assertEquals(ActivityGroup.Bike, group("indoor_cycling"))
        assertEquals(ActivityGroup.Bike, group("virtual_ride"))
        assertEquals(ActivityGroup.StrengthCardio, group("indoor_cardio"))
        assertEquals(ActivityGroup.StrengthCardio, group("strength_training"))
        assertEquals(ActivityGroup.StrengthCardio, group("hiit"))
        assertEquals(ActivityGroup.StrengthCardio, group("fitness_equipment"))
    }

    @Test
    fun waterSportsByTheirKeys() {
        listOf(
            "wakesurfing",
            "surfing_v2",
            "kiteboarding_v2",
            "windsurfing",
            "wing_foiling",
            "hydrofoil",
            "water_skiing",
            "waterskiing",
            "stand_up_paddleboarding",
            "sup",
            "sup_v2",
            "kayaking",
            "whitewater_rafting_kayaking",
            "sailing",
        ).forEach { assertEquals(it, ActivityGroup.WaterSports, group(it)) }
    }

    @Test
    fun paddleTennisIsNoWaterSport() {
        // "paddl" names the paddle sports on the water, not the racket sport.
        assertEquals(ActivityGroup.Other, group("paddle_tennis"))
        assertEquals(ActivityGroup.Other, group("paddelball"))
    }

    @Test
    fun theRestByTheirWords() {
        assertEquals(ActivityGroup.Run, group("trail_running"))
        assertEquals(ActivityGroup.Bike, group("mountain_biking"))
        assertEquals(ActivityGroup.Bike, group("e_bike_fitness"))
        assertEquals(ActivityGroup.Swim, group("open_water_swimming"))
        assertEquals(ActivityGroup.Swim, group("lap_swimming"))
        assertEquals(ActivityGroup.Walk, group("speed_walking"))
        assertEquals(ActivityGroup.Walk, group("hiking"))
        assertEquals(ActivityGroup.Other, group("resort_skiing"))
        assertEquals(ActivityGroup.Other, group("backcountry_skiing"))
        assertEquals(ActivityGroup.Other, group("other"))
        assertEquals(ActivityGroup.Other, group(""))
        assertEquals(ActivityGroup.Other, group(null))
    }

    @Test
    fun rowingShowsTheRowerInAnyGroup() {
        assertEquals(Icons.Filled.Rowing, activityTypeIcon("indoor_rowing"))
        assertEquals(Icons.Filled.Rowing, activityTypeIcon("rowing_v2"))
        assertNotEquals(Icons.Filled.Surfing, activityTypeIcon("indoor_rowing"))
        assertNotEquals(Icons.Filled.FitnessCenter, activityTypeIcon("indoor_rowing"))
    }

    @Test
    fun otherTypesShowTheirGroupIcon() {
        assertEquals(Icons.Filled.FitnessCenter, activityTypeIcon("elliptical"))
        assertEquals(Icons.Filled.FitnessCenter, activityTypeIcon("stair_climbing"))
        assertEquals(Icons.Filled.Surfing, activityTypeIcon("kayaking"))
        assertEquals(ActivityGroup.Run.icon(), activityTypeIcon("running"))
        assertEquals(Icons.Filled.SportsScore, activityTypeIcon(null))
    }
}
