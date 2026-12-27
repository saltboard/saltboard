// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.SyncStatus
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.MainDispatcherRule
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
import org.junit.Rule
import org.junit.Test

/**
 * Today: moving between days, the quiet refresh on return (stale-while-revalidate, midnight), a
 * failed automatic refresh that keeps the numbers, and the "latest activity" lookup.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelNavigationTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-03")

    /** The fake repository whose daily summary can be switched to fail (offline). */
    private class FlakyRepository(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var failing = false

        override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? {
            if (failing) throw GarminException.Network(IOException("offline"))
            return fake.dailySummary(date, refresh)
        }
    }

    private var now = today

    private fun TestScope.viewModel(repo: GarminRepository, initial: LocalDate? = null) =
        TodayViewModel(
            repo,
            FakeOutings(),
            initialDate = initial,
            clock = FakeClock({ now }),
            compute = dispatcher,
        )

    @Test
    fun previousNextAndBackToToday() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository())
        advanceUntilIdle()
        assertTrue(vm.state.value.isToday)
        assertFalse(vm.state.value.canGoForward)

        vm.previousDay()
        vm.previousDay()
        advanceUntilIdle()
        assertEquals(today.minusDays(2), vm.state.value.date)
        assertTrue(vm.state.value.canGoForward)
        assertNotNull(vm.state.value.content.data)

        vm.nextDay()
        advanceUntilIdle()
        assertEquals(today.minusDays(1), vm.state.value.date)

        vm.goToToday()
        advanceUntilIdle()
        assertEquals(today, vm.state.value.date)
    }

    /** ‹ on the oldest day of the pager stays there, however it is reached. */
    @Test
    fun theArrowsEndAtTheOldestDay() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository())
        vm.showPage(MAX_DAYS_BACK - 1)
        assertTrue(vm.state.value.canGoBack)
        vm.previousDay()
        val oldest = today.minusDays(MAX_DAYS_BACK.toLong())
        assertEquals(oldest, vm.state.value.date)
        assertEquals(oldest, vm.state.value.oldest)
        assertFalse(vm.state.value.canGoBack)
        vm.previousDay()
        assertEquals(oldest, vm.state.value.date)
    }

    /** An arrow after a swipe takes the swiped-to day over and leaves it: nothing is asked for it. */
    @Test
    fun aDayTakenOverAndLeftAtOnceCostsNoRequests() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.network.clear()
        vm.showPage(1)
        vm.previousDay()
        advanceUntilIdle()
        assertEquals(today.minusDays(2), vm.state.value.date)
        val passed = repo.network.filter { "${today.minusDays(1)}" in it }
        assertEquals("the day passed over", emptyList<String>(), passed)
        assertTrue("the day it leads to", repo.network.any { "${today.minusDays(2)}" in it })
    }

    @Test
    fun aFutureDayOpensToday() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository(), initial = today.plusDays(3))
        assertEquals(today, vm.state.value.date)
    }

    @Test
    fun afterMidnightTodayMovesOn() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository())
        advanceUntilIdle()
        now = today.plusDays(1)
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(today.plusDays(1), vm.state.value.date)
        assertEquals(today.plusDays(1), vm.state.value.today)
        assertTrue(vm.state.value.isToday)
    }

    /** Past midnight on an earlier day: that day stays, and "today" is the new day. */
    @Test
    fun afterMidnightAnEarlierDayStaysAndTodayIsTheNewDay() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository(), initial = today.minusDays(2))
        advanceUntilIdle()
        now = today.plusDays(1)
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(today.minusDays(2), vm.state.value.date)

        vm.goToToday()
        advanceUntilIdle()
        assertEquals(today.plusDays(1), vm.state.value.date)
        assertTrue(vm.state.value.isToday)
        assertFalse(vm.state.value.canGoForward)
    }

    @Test
    fun staleDataIsRefreshedQuietly() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val shown = vm.state.value.content.data
        assertNotNull(shown)

        repo.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        assertNotNull(vm.state.value.content.data)
        assertNull(vm.state.value.content.error)

        // Fresh data: nothing to do.
        repo.stale = false
        vm.refreshIfStale()
        advanceUntilIdle()
        assertFalse(vm.state.value.content.isRefreshing)
    }

    @Test
    fun aFailedAutomaticRefreshKeepsTheNumbers() = runTest(dispatcher) {
        val repo = FlakyRepository()
        val vm = viewModel(repo, initial = today.minusDays(5))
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
    fun todayWithoutActivitiesLooksUpTheLatestOne() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue(repo.network.any { it.startsWith("activities/0/1/") })
        // The fake account has no activity at all.
        assertEquals(false, vm.state.value.anyActivityEver)
        assertNull(vm.state.value.latestActivity)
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
        assertNotNull(vm.state.value.content.data)
    }

    @Test
    fun neighbourPageStartsClean() {
        val model = TodayModelBuilder.unknown(today, GarminException.Network(IOException("x")))
        val state = TodayUiState(
            date = today,
            today = today,
            anyActivityEver = true,
            stepsSyncingDate = today,
        )
        assertTrue(state.stepsSyncing)
        val page = state.neighbourPage(today.minusDays(1), model)
        assertEquals(today.minusDays(1), page.date)
        assertEquals(model, page.content.data)
        assertNull(page.anyActivityEver)
        assertFalse(page.stepsSyncing)
        assertTrue(page.neighbours.isEmpty())
    }
}
