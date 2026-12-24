// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.ActivityIndex
import io.github.saltboard.data.activities.IndexedActivity
import io.github.saltboard.data.activities.PastSport
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.missIfCacheOnly
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Not recently" on Me ([pastSports]): only what the phone knows for sure, and no request. */
class PastSportsTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val lastRide = LocalDate.of(2025, 8, 14)

    /** The days in the cache with their activities; any other call is a miss. */
    private class Repo(val days: Map<LocalDate, List<ActivityListItem>>) :
        GarminRepository by FakeGarminRepository() {
        override suspend fun activitiesIn(
            range: DateRange,
            refresh: Boolean,
        ): List<ActivityListItem> {
            days[range.start]?.let { return it }
            missIfCacheOnly()
            error("Me asked Garmin for $range")
        }
    }

    private fun entry(id: Long, type: String, day: LocalDate) =
        IndexedActivity(id, type, "$day", durationS = 3_600.0)

    private fun index(readOn: LocalDate, complete: Boolean = true) = ActivityIndex(
        complete = complete,
        entries = listOf(
            entry(4, "running", readOn),
            entry(3, "ice_climbing", lastRide),
            entry(2, "road_biking", lastRide),
            entry(1, "road_biking", lastRide.minusYears(1)),
        ),
        readOn = "$readOn",
    )

    private val ride = listOf(PastSport(ActivityGroup.Bike, lastRide))

    @Test
    fun anIndexOfTodayNamesTheSportsThatAreOver() = runTest {
        assertEquals(ride, Repo(emptyMap()).pastSports(index(today), today))
    }

    /** The first ride in over a year, recorded after the index was read this morning. */
    @Test
    fun aSportThatCameBackTodayIsNotOver() = runTest {
        val back = ActivityListItem(
            activityId = 5,
            activityType = ActivityType(typeKey = "road_biking"),
            startTimeLocal = "$today 09:00:00",
        )
        assertTrue(Repo(mapOf(today to listOf(back))).pastSports(index(today), today).isEmpty())
    }

    @Test
    fun anIndexThatIsMissingOrUnfinishedSaysNothing() = runTest {
        val repo = Repo(emptyMap())
        assertTrue(repo.pastSports(null, today).isEmpty())
        assertTrue(repo.pastSports(index(today, complete = false), today).isEmpty())
    }

    /** The days since the index was read must all be known: the sport could be back in one. */
    @Test
    fun theDaysSinceTheIndexWasReadAreLookedAt() = runTest {
        val index = index(today.minusDays(2))
        val empty = (0L..2L).associate { today.minusDays(it) to emptyList<ActivityListItem>() }
        assertEquals(ride, Repo(empty).pastSports(index, today))
        assertTrue(Repo(empty - today.minusDays(1)).pastSports(index, today).isEmpty())

        val back = ActivityListItem(
            activityId = 5,
            activityType = ActivityType(typeKey = "road_biking"),
            startTimeLocal = "${today.minusDays(1)} 09:00:00",
        )
        val resumed = Repo(empty + (today.minusDays(1) to listOf(back)))
        assertTrue(resumed.pastSports(index, today).isEmpty())
    }

    @Test
    fun anOldIndexSaysNothing() = runTest {
        val read = today.minusDays(MAX_DAYS_SINCE + 1)
        val days = DateRange(read, today).days().associateWith { emptyList<ActivityListItem>() }
        assertTrue(Repo(days).pastSports(index(read), today).isEmpty())
    }
}
