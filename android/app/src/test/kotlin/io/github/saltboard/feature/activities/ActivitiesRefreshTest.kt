// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.ActivityIndexStore
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.repository.GarminLimits
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.SyncStatus
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Activities refresh-on-return (leave the app for an hour, come back, the new activity
 * is there): by the cache policy, quietly at the top of the list, and never for a list of settled
 * days.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivitiesRefreshTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")
    private lateinit var dir: File
    private var now = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        dir = Files.createTempDirectory("saltboard-activities").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        dir.deleteRecursively()
    }

    /** First list pages come from [list]; index pages (limit 100) are empty. */
    private class ListRepository(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var list = listOf(item(1))
        var listCalls = 0

        override suspend fun activities(
            start: Int,
            limit: Int,
            range: DateRange?,
            activityType: String?,
            refresh: Boolean,
        ): List<ActivityListItem> {
            if (limit != GarminLimits.ACTIVITY_PAGE) return emptyList()
            listCalls++
            return if (start == 0) list else emptyList()
        }
    }

    private fun TestScope.viewModel(repo: ListRepository, filter: ActivityFilter) =
        ActivitiesViewModel(
            repo,
            ActivityIndexStore(repo, File(dir, "index.json"), SessionFence(), dispatcher),
            FakeOutings(),
            initialFilter = filter,
            clock = FakeClock({ today }, { now }),
            compute = dispatcher,
        )

    @Test
    fun theOpenEndedListGetsNewActivitiesAfterFiveMinutes() = runTest(dispatcher) {
        val repo = ListRepository()
        val vm = viewModel(repo, ActivityFilter())
        advanceUntilIdle()
        val calls = repo.listCalls
        val states = mutableListOf<ActivitiesUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }

        repo.list = listOf(item(2), item(1))
        now = 60_000L
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(calls, repo.listCalls)

        now = 6 * 60_000L
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(listOf(2L, 1L), vm.state.value.items.map { it.activityId })
        assertTrue(states.none { it.isRefreshing || it.isLoading })
        assertTrue(states.any { it.revalidating })
        assertFalse(vm.state.value.revalidating)
    }

    @Test
    fun aListOfSettledDaysIsNeverCheckedAgain() = runTest(dispatcher) {
        val repo = ListRepository()
        val past = DateRange(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31"))
        val vm = viewModel(repo, ActivityFilter(null, past))
        advanceUntilIdle()
        val calls = repo.listCalls
        now = 24 * 60 * 60_000L
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(calls, repo.listCalls)
    }

    @Test
    fun aLiveRangeIsCheckedWhenTheCachePolicyCallsItStale() = runTest(dispatcher) {
        val repo = ListRepository()
        val vm = viewModel(repo, ActivityFilter(null, DateRange.isoWeek(today)))
        advanceUntilIdle()
        val calls = repo.listCalls
        repo.fake.stale = true
        repo.list = listOf(item(2), item(1))
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(calls + 1, repo.listCalls)
        assertEquals(listOf(2L, 1L), vm.state.value.items.map { it.activityId })
    }

    @Test
    fun theLineUnderTheTitleKnowsTheAgeOfTheListAndTheConnection() = runTest(dispatcher) {
        val repo = ListRepository()
        now = 7L
        val open = viewModel(repo, ActivityFilter())
        val past = DateRange(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-10-31"))
        val settled = viewModel(repo, ActivityFilter(null, past))
        advanceUntilIdle()
        assertEquals(7L, open.state.value.updatedAtMillis)
        // Settled days do not change any more: no age.
        assertNull(settled.state.value.updatedAtMillis)
        assertFalse(open.state.value.offline)
        repo.fake.syncStatus.value = SyncStatus(offline = true)
        advanceUntilIdle()
        assertTrue(open.state.value.offline)
    }

    private companion object {
        fun item(id: Long) =
            ActivityListItem(activityId = id, startTimeLocal = "2026-12-0$id 08:00:00")
    }
}
