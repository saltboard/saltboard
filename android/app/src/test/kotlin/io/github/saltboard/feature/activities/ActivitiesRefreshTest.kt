// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.ActivityIndexStore
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.repository.GarminLimits
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.request.SyncStatus
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.MainDispatcherRule
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Activities refresh-on-return (leave the app for an hour, come back, the new activity
 * is there): by the cache policy, quietly at the top of the list, and never for a list of settled
 * days. The list of a sport that is over ends at its last activity, and still gets the next one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivitiesRefreshTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.parse("2026-12-05")
    private val dir get() = folder.root
    private var now = 0L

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

    /** The user's refresh shows the pull-to-refresh indicator, one of another filter does not. */
    @Test
    fun onlyAPullIsTheUsersRefresh() = runTest(dispatcher) {
        val repo = ListRepository()
        val vm = viewModel(repo, ActivityFilter())
        advanceUntilIdle()
        val states = mutableListOf<ActivitiesUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }

        vm.refresh()
        advanceUntilIdle()
        assertTrue(states.any { it.isRefreshing })
        assertTrue(states.filter { it.isRefreshing }.all { it.isUserRefresh })
        assertFalse(vm.state.value.isUserRefresh)

        states.clear()
        vm.setPeriod(ActivityPeriod.Custom(DateRange.isoWeek(today)))
        advanceUntilIdle()
        assertTrue(states.none { it.isUserRefresh })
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

    /** The activity search over [all] (newest first) for the list and the index. */
    private class Search(var all: List<ActivityListItem>) :
        GarminRepository by FakeGarminRepository() {
        /** The ranges the list asked for. */
        val ranges = mutableListOf<DateRange?>()

        /** While set, the list's requests wait for it. */
        var listAnswers: CompletableDeferred<Unit>? = null

        override suspend fun activities(
            start: Int,
            limit: Int,
            range: DateRange?,
            activityType: String?,
            refresh: Boolean,
        ): List<ActivityListItem> {
            if (limit == GarminLimits.ACTIVITY_PAGE) {
                ranges += range
                listAnswers?.await()
            }
            return all.filter { range == null || it.startLocalDateTime!!.toLocalDate() in range }
                .drop(start).take(limit)
        }
    }

    /** Somebody whose last wakesurf was in 2025, as the index knows it. */
    private suspend fun afterTheLastSurf(): Pair<Search, ActivityIndexStore> {
        val search = Search(listOf(walk(2, "2026-12-04"), surf(1, "$LAST_SURF")))
        val index = ActivityIndexStore(search, File(dir, "surf.json"), SessionFence(), dispatcher)
        index.sync()
        return search to index
    }

    private fun surfs(search: Search, index: ActivityIndexStore) = ActivitiesViewModel(
        search,
        index,
        FakeOutings(),
        initialFilter = ActivityFilter(types = setOf(SURF)),
        clock = FakeClock({ today }, { now }),
        compute = dispatcher,
    )

    private val ActivitiesViewModel.ids get() = state.value.items.map { it.activityId }

    @Test
    fun aSportDoneAgainIsInTheListWhenTheIndexLearnsOfItDuringTheFirstLoad() = runTest(dispatcher) {
        val (search, index) = afterTheLastSurf()
        search.all = listOf(surf(3, "$today")) + search.all
        val answers = CompletableDeferred<Unit>()
        search.listAnswers = answers
        val vm = surfs(search, index)
        advanceUntilIdle()
        assertEquals(listOf(LAST_SURF), search.ranges.map { it?.endInclusive })
        answers.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(3L, 1L), vm.ids)
        assertEquals("one more request", 2, search.ranges.size)
    }

    @Test
    fun aPullShowsTheNextActivityOfASportThatWasOver() = checkNextSurf { vm -> vm.refresh() }

    @Test
    fun aReturnAfterFiveMinutesShowsTheNextActivityOfASportThatWasOver() = checkNextSurf { vm ->
        now = 6 * 60_000L
        vm.refreshIfStale()
    }

    private fun checkNextSurf(look: (ActivitiesViewModel) -> Unit) = runTest(dispatcher) {
        val (search, index) = afterTheLastSurf()
        val vm = surfs(search, index)
        advanceUntilIdle()
        assertEquals(listOf(1L), vm.ids)
        assertEquals("one request", listOf(LAST_SURF), search.ranges.map { it?.endInclusive })
        search.all = listOf(surf(3, "$today")) + search.all
        look(vm)
        advanceUntilIdle()
        assertEquals(listOf(3L, 1L), vm.ids)
    }

    private companion object {
        const val SURF = "wakesurfing"
        val LAST_SURF: LocalDate = LocalDate.parse("2025-08-01")

        fun surf(id: Long, day: String) = activity(id, day, SURF)

        fun walk(id: Long, day: String) = activity(id, day, "walking")

        private fun activity(id: Long, day: String, type: String) = ActivityListItem(
            activityId = id,
            startTimeLocal = "$day 08:00:00",
            activityType = ActivityType(typeKey = type),
        )

        fun item(id: Long) =
            ActivityListItem(activityId = id, startTimeLocal = "2026-12-0$id 08:00:00")
    }
}
