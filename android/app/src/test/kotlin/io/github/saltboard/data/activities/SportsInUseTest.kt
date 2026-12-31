// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.core.metric.ActivityGroup
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Which sports are over ([SportsInUse]): neutral, and never a word about a break in all of them.
 */
class SportsInUseTest {
    private val today = LocalDate.of(2026, 12, 24)
    private var nextId = 1L

    private fun activity(type: String, daysAgo: Long, minutes: Int = 60) =
        IndexedActivity(nextId++, type, "${today.minusDays(daysAgo)}", minutes * 60.0)

    @Test
    fun ninetyDaysWithoutAnActivityEndASport() {
        val sports = SportsInUse.of(
            listOf(
                activity("running", 0),
                activity("lap_swimming", 89),
                activity("road_biking", 90),
                activity("strength_training", 400),
            ),
            today,
        )
        assertEquals(listOf(ActivityGroup.Run, ActivityGroup.Swim), sports.now)
        assertEquals(
            listOf(
                PastSport(ActivityGroup.Bike, today.minusDays(90)),
                PastSport(ActivityGroup.StrengthCardio, today.minusDays(400)),
            ),
            sports.past,
        )
    }

    /** Years of runs do not put them before the sport of these weeks. */
    @Test
    fun theOrderIsTheTimeOfTheLastWeeks() {
        val runs = (100L..900L step 10).map { activity("running", it) } + activity("running", 5)
        val sports = SportsInUse.of(runs + activity("wakesurfing", 3, minutes = 90), today)
        assertEquals(listOf(ActivityGroup.WaterSports, ActivityGroup.Run), sports.now)
        assertTrue(sports.past.isEmpty())
    }

    @Test
    fun whoeverPausesEverythingHasNoPastSports() {
        val one = SportsInUse.of(listOf(activity("running", 300)), today)
        assertEquals(SportsInUse(now = listOf(ActivityGroup.Run)), one)
        val two = SportsInUse.of(listOf(activity("running", 300), activity("yoga", 200)), today)
        assertEquals(listOf(ActivityGroup.StrengthCardio, ActivityGroup.Run), two.now)
        assertTrue(two.past.isEmpty())
        assertEquals(SportsInUse(), SportsInUse.of(emptyList(), today))
    }

    @Test
    fun anActivityWithoutADayIsNoSport() {
        val undated = IndexedActivity(99, "road_biking", date = null, durationS = 60.0)
        val sports = SportsInUse.of(listOf(undated, activity("running", 1)), today)
        assertEquals(SportsInUse(now = listOf(ActivityGroup.Run)), sports)
    }
}
