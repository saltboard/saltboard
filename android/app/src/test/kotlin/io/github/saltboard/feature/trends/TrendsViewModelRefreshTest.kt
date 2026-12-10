// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.PeriodSnapshot
import io.github.saltboard.data.repository.SyncStatus
import io.github.saltboard.testing.FakeGarminRepository
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Week/Month: the quiet refresh on return (a new week moves on, stale data reloads), a failed
 * automatic refresh keeps the numbers, and a pull answered from the cache says why.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModelRefreshTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-03") // Thursday
    private var now = today

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** The fake repository whose daily summaries can be switched to fail (offline). */
    private class FlakyRepository(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var failing = false

        override suspend fun period(range: DateRange, refresh: Boolean): PeriodSnapshot {
            val snapshot = fake.period(range, refresh)
            if (!failing) return snapshot
            return snapshot.copy(
                days = Part.Failed(GarminException.Network(IOException("offline"))),
            )
        }
    }

    private fun TestScope.viewModel(
        repo: GarminRepository,
        period: TrendsPeriod = TrendsPeriod.Week,
    ) = TrendsViewModel(
        period,
        repo,
        clock = { now },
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
