// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.repository.GarminLimits
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.cachedActivitiesOn
import io.github.saltboard.testing.FakeActivityExtras
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** What an activity can be joined with, known from the phone alone. Made up. */
@OptIn(ExperimentalCoroutinesApi::class)
class DetailSessionsTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val day = LocalDate.of(2026, 12, 5)

    private fun session(
        id: Long,
        start: String,
        type: String = "wakesurfing",
        on: String = "$day",
    ) = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = type),
        startTimeLocal = "$on $start:00",
        startTimeGMT = "$on $start:00",
        duration = 1_800.0,
        elapsedDuration = 1_800.0,
    )

    private val sameDay = listOf(
        session(9, "16:00"),
        session(8, "09:00"),
        session(7, "08:00"),
        session(5, "07:00", type = "running"),
    )

    private fun of(joins: Outings) = detailSessions(7, sameDay, joins)

    @Test
    fun theOfferTakesShortBreaksAndTheMenuAnyBreak() {
        val alone = of(Outings())
        assertEquals(listOf(7L, 8L), alone.offer)
        assertEquals(1_800.0, alone.breakSeconds!!, 0.0)
        assertEquals("in recorded order", listOf(8L, 9L), alone.addable.map { it.activityId })
        assertEquals(emptyList<Long>(), alone.joined)
    }

    @Test
    fun whatIsJoinedOrKeptSeparateIsNotOffered() {
        val joined = of(Outings().join(listOf(7, 8)))
        assertEquals(emptyList<Long>(), joined.offer)
        assertEquals(listOf(9L), joined.addable.map { it.activityId })
        assertEquals(listOf(7L, 8L), joined.joined)
        val apart = of(Outings().keepApart(listOf(7, 8)))
        assertEquals(emptyList<Long>(), apart.offer)
        assertNull(apart.breakSeconds)
        assertEquals("by hand it still works", 2, apart.addable.size)
    }

    /** The list in the pages the activity index reads. */
    private class Repo(val list: List<ActivityListItem>, val fake: FakeGarminRepository) :
        GarminRepository by fake {
        override suspend fun activities(
            start: Int,
            limit: Int,
            range: DateRange?,
            activityType: String?,
            refresh: Boolean,
        ): List<ActivityListItem> {
            fake.activities(start, limit, range, activityType, refresh)
            return list.drop(start).take(limit)
        }
    }

    @Test
    fun theDayIsFoundInTheCachedPagesAndNeverAskedFor() = runTest(dispatcher) {
        val newer = List(GarminLimits.ACTIVITY_SWEEP_PAGE - 1) {
            session(1_000L + it, "10:00", on = "2026-12-20")
        }
        val fake = FakeGarminRepository()
        val repo = Repo(newer + sameDay + session(1, "10:00", on = "2026-12-01"), fake)
        assertEquals(emptyList<ActivityListItem>(), repo.cachedActivitiesOn(day))
        assertEquals("nothing cached, nothing asked for", emptyList<String>(), fake.network)

        val size = GarminLimits.ACTIVITY_SWEEP_PAGE
        repo.activities(0, size)
        assertEquals("the page border", listOf(9L), repo.found())
        repo.activities(size, size)
        val requests = fake.network.size
        assertEquals(listOf(9L, 8L, 7L, 5L), repo.found())
        assertEquals(requests, fake.network.size)
    }

    private suspend fun GarminRepository.found() = cachedActivitiesOn(day).map { it.activityId }

    private fun TestScope.open(repo: DetailRepository, outings: FakeOutings) =
        ActivityDetailViewModel(7L, repo, outings, FakeActivityExtras { error("no file") })
            .also { advanceUntilIdle() }

    /** A sport without the wakesurf session count: its day is only looked up on the phone. */
    @Test
    fun anotherSportAsksGarminForNothingMore() = runTest(dispatcher) {
        val repo = DetailRepository()
        repo.activity = repo.activity!!.copy(activityTypeDTO = ActivityType(typeKey = "running"))
        open(repo, FakeOutings())
        assertTrue("looked up on the phone", repo.fake.misses.isNotEmpty())
        assertEquals(emptyList<String>(), repo.fake.network)
    }

    /** Joined on another screen, the open detail knows it too. */
    @Test
    fun theDetailFollowsTheJoins() = runTest(dispatcher) {
        val outings = FakeOutings()
        val vm = open(DetailRepository(), outings)
        assertEquals(emptyList<Long>(), vm.sessions.first().joined)
        outings.stored = Outings().join(listOf(7, 8))
        assertEquals(listOf(7L, 8L), vm.sessions.first { it.joined.isNotEmpty() }.joined)
    }
}
