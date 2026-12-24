// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Joined sessions on Today: one row, and the same totals and counts as before. Made up. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayJoinedTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.of(2031, 3, 5)
    private val sessions = listOf(session(1, "08:00"), session(2, "09:15"), session(3, "16:00"))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun session(id: Long, start: String) = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = "wakesurfing"),
        startTimeLocal = "$today $start:00",
        startTimeGMT = "$today $start:00",
        beginTimestamp = id,
        duration = 2_400.0,
        elapsedDuration = 2_700.0,
        distance = 6_000.0,
    )

    private inner class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        override suspend fun activitiesIn(
            range: DateRange,
            refresh: Boolean,
        ): List<ActivityListItem> {
            fake.activitiesIn(range, refresh)
            return sessions.takeIf { today in range.start..range.endInclusive }.orEmpty()
        }
    }

    private fun rows(model: TodayModel) = (model.activities as Section.Shown).value

    @Test
    fun joinedSessionsAreOneRowUnderTheNewestWithTheirTotals() {
        val rows = activityRows(sessions, Outings().join(listOf(1, 2)))
        assertEquals(listOf(3L, 2L), rows.map { it.id })
        assertEquals(listOf(1, 2), rows.map { it.parts })
        val joined = rows.last()
        assertEquals("the start of the first", "08:00", "${joined.start?.toLocalTime()}")
        assertEquals(4_800.0, joined.durationSeconds!!, 0.0)
        assertEquals(12_000.0, joined.distanceMeters!!, 0.0)
    }

    /** Garmin deleted a part: the row is the session that is left, with its own detail. */
    @Test
    fun aDeletedPartIsNotCounted() {
        val rows = activityRows(sessions.drop(1), Outings().join(listOf(1, 2)))
        assertEquals(listOf(3L to 1, 2L to 1), rows.map { it.id to it.parts })
        assertEquals(2_400.0, rows.last().durationSeconds!!, 0.0)
    }

    /** The line under the title counts Garmin's activities, joined or not. */
    @Test
    fun aJoinChangesNoTotal() {
        val parts = TodayParts(date = today, activities = Part.Loaded(sessions))
        val before = TodayModelBuilder.build(parts, ZoneOffset.UTC)
        val after = TodayModelBuilder.build(parts, ZoneOffset.UTC, Outings().join(listOf(1, 2)))
        assertEquals(3, rows(before).size)
        assertEquals(2, rows(after).size)
        assertNotNull(before.activityTotals)
        assertEquals(before.activityTotals, after.activityTotals)
        assertEquals(before.insights, after.insights)
    }

    @Test
    fun anEditOnAnotherScreenChangesTheRowsWithoutARequest() = runTest(dispatcher) {
        val repo = Repo()
        val outings = FakeOutings()
        val vm = TodayViewModel(
            repo,
            outings,
            initialDate = today,
            clock = FakeClock({ today }),
            compute = dispatcher,
        )
        advanceUntilIdle()
        val shown = { rows(vm.state.value.content.data!!).map { it.id to it.parts } }
        assertEquals(listOf(3L to 1, 2L to 1, 1L to 1), shown())
        val requests = repo.fake.network.size
        outings.stored = Outings().join(listOf(1, 2))
        advanceUntilIdle()
        assertEquals(listOf(3L to 1, 2L to 2), shown())
        outings.stored = Outings()
        advanceUntilIdle()
        assertEquals(listOf(3L to 1, 2L to 1, 1L to 1), shown())
        assertEquals(requests, repo.fake.network.size)
    }

    /** "Latest activity" of an earlier day: joined when the phone has that day, else alone. */
    @Test
    fun theLatestActivityIsItsWholeOuting() = runTest(dispatcher) {
        val repo = Repo()
        val joins = Outings().join(listOf(2, 3))
        val alone = repo.latestActivity(sessions.last(), joins)
        assertEquals(1, alone.row.parts)
        assertEquals(emptyList<String>(), repo.fake.network)
        repo.activitiesIn(DateRange.day(today))
        val joined = repo.latestActivity(sessions.last(), joins)
        assertEquals(2, joined.row.parts)
        assertEquals(3L, joined.row.id)
        assertNull(joined.row.name)
    }
}
