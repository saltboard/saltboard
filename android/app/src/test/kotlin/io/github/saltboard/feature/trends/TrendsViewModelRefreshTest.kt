// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.request.SyncStatus
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Trends: the quiet refresh on return (a new week moves on, stale data reloads), a failed
 * automatic refresh keeps the numbers, and a pull answered from the cache says why.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModelRefreshTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-03") // Thursday
    private var now = today

    /** The fake repository whose daily summaries can be switched to fail (offline). */
    private class FlakyRepository(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var failing = false

        override suspend fun dailySummaries(
            range: DateRange,
            refresh: Boolean,
        ): List<DailySummaryV2> {
            if (failing) throw GarminException.Network(IOException("offline"))
            return fake.dailySummaries(range, refresh)
        }
    }

    private fun TestScope.viewModel(
        repo: GarminRepository,
        period: TrendsPeriod = TrendsPeriod.Week,
    ) = TrendsViewModel(
        period,
        repo,
        clock = FakeClock({ now }),
        compute = dispatcher,
    )

    @Test
    fun aNewWeekMovesTheCurrentWeekOn() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository())
        advanceUntilIdle()
        assertTrue(vm.state.value.isCurrent)
        assertFalse(vm.state.value.canGoForward)

        now = today.plusDays(7)
        vm.refreshIfStale()
        advanceUntilIdle()
        assertTrue(now in vm.state.value.range)
    }

    @Test
    fun staleDataReloadsAndFreshDataStays() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo, TrendsPeriod.Month)
        advanceUntilIdle()
        assertNotNull(vm.state.value.content.data)

        repo.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        assertNotNull(vm.state.value.content.data)
        assertNull(vm.state.value.content.error)

        repo.stale = false
        vm.refreshIfStale()
        advanceUntilIdle()
        assertFalse(vm.state.value.content.isRefreshing)
    }

    @Test
    fun aFailedAutomaticRefreshKeepsTheNumbers() = runTest(dispatcher) {
        val repo = FlakyRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertNotNull(vm.state.value.content.data)

        repo.failing = true
        repo.fake.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        val content = vm.state.value.content
        assertNotNull(content.data)
        assertFalse(content.isRefreshing)
        assertNull(content.error)
    }

    @Test
    fun aPullWhileOfflineSaysWhy() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.syncStatus.value = SyncStatus(offline = true)
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.state.value.content.error is GarminException.Network)

        repo.syncStatus.value = SyncStatus(rateLimitedUntilMillis = Long.MAX_VALUE)
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.state.value.content.error is GarminException.RateLimited)
    }

    /** The screen shows the user's refresh with another indicator than the app's own. */
    @Test
    fun aRefreshIsTheUsersUntilItEndsOrThePeriodChanges() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val slow = "summaries/${vm.state.value.range}"
        repo.stale = true
        repo.held[slow] = CompletableDeferred()
        vm.refreshIfStale()
        assertTrue(vm.state.value.content.isRefreshing)
        assertFalse(vm.state.value.isUserRefresh)
        vm.refresh()
        advanceUntilIdle()
        vm.refreshIfStale()
        assertTrue(vm.state.value.content.isRefreshing && vm.state.value.isUserRefresh)
        repo.held.remove(slow)!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.state.value.content.isRefreshing || vm.state.value.isUserRefresh)

        repo.held[slow] = CompletableDeferred()
        vm.refresh()
        assertTrue(vm.state.value.isUserRefresh)
        vm.previous()
        assertFalse(vm.state.value.isUserRefresh)
    }

    @Test
    fun neighbourPageShowsItsOwnSummary() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository())
        advanceUntilIdle()
        val state = vm.state.value
        val previous = TrendsPeriod.Week.rangeContaining(today.minusDays(7))
        val page = state.neighbourPage(previous, state.content.data!!)
        assertEquals(previous, page.range)
        assertNull(page.updatedAtMillis)
        assertTrue(page.neighbours.isEmpty())
        assertTrue(page.canGoForward)
    }
}
