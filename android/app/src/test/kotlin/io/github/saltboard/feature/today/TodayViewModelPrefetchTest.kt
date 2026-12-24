// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.prefetch.PrefetchConditions
import io.github.saltboard.data.prefetch.PrefetchGate
import io.github.saltboard.data.prefetch.PrefetchRules
import io.github.saltboard.data.prefetch.PrefetchState
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.prefetch.RepositoryPrefetchTarget
import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Regression: a swiped-to day that is prefetched or cached is shown at once,
 * never as a skeleton first.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelPrefetchTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-03")
    private val day = LocalDate.parse("2026-11-20")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        repo: FakeGarminRepository,
        prefetched: Flow<PrefetchItem> = emptyFlow(),
    ) = TodayViewModel(
        repo,
        FakeOutings(),
        initialDate = day,
        clock = FakeClock({ today }),
        prefetched = prefetched,
        compute = dispatcher,
    )

    /** What the real prefetcher does for [date]: the same calls through the repository. */
    private suspend fun prefetch(repo: FakeGarminRepository, date: LocalDate) {
        val parts =
            RepositoryPrefetchTarget(repo, FakeClock({ today })).parts(PrefetchItem.Day(date))
        parts.forEach { it.fetch() }
    }

    /** Every state [TodayViewModel.state] emits from now on. */
    private fun TestScope.record(vm: TodayViewModel): List<TodayUiState> {
        val states = mutableListOf<TodayUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }
        return states
    }

    @Test
    fun prefetchedNeighbourIsShownWithoutSkeleton() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val previous = day.minusDays(1)
        prefetch(repo, previous)
        val vm = viewModel(repo)
        advanceUntilIdle()
        // The pager can draw the prefetched day during the swipe; the next day is not cached.
        assertEquals(setOf(previous), vm.state.value.neighbours.keys)
        val states = record(vm)
        vm.showDate(previous)
        val shown = states.filter { it.date == previous }
        assertNotNull(shown.first().content.data)
        assertFalse(shown.first().content.isLoading)
        advanceUntilIdle()
        val all = states.filter { it.date == previous }
        assertTrue(all.none { it.content.isLoading })
        // Fresh data needs no refresh indicator either.
        assertTrue(all.none { it.content.isRefreshing })
    }

    @Test
    fun prefetchCompletionPreloadsTheNeighbour() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val prefetched = MutableSharedFlow<PrefetchItem>(extraBufferCapacity = 4)
        val vm = viewModel(repo, prefetched)
        advanceUntilIdle()
        assertTrue(vm.state.value.neighbours.isEmpty())
        val next = day.plusDays(1)
        prefetch(repo, next)
        prefetched.tryEmit(PrefetchItem.Day(next))
        advanceUntilIdle()
        assertEquals(setOf(next), vm.state.value.neighbours.keys)
    }

    @Test
    fun cachedDayIsReadBeforeTheDebounce() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val far = day.minusDays(10)
        prefetch(repo, far)
        val vm = viewModel(repo)
        advanceUntilIdle()
        vm.showDate(far)
        // Not a neighbour: the first state loads, but the cache answers without waiting 300 ms.
        assertTrue(vm.state.value.content.isLoading)
        runCurrent()
        assertNotNull(vm.state.value.content.data)
    }

    @Test
    fun uncachedDayLoadsFromTheNetwork() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val far = day.minusDays(10)
        vm.showDate(far)
        assertTrue(vm.state.value.content.isLoading)
        advanceUntilIdle()
        assertNotNull(vm.state.value.content.data)
        assertTrue(repo.network.contains("summary/$far"))
    }

    /** The real prefetcher over [repo], in virtual time ([busy] foreground requests keep it waiting). */
    private fun TestScope.prefetcher(
        repo: FakeGarminRepository,
        busy: Int = 0,
        rules: PrefetchRules = PrefetchRules.App,
    ) = Prefetcher(
        target = RepositoryPrefetchTarget(repo, FakeClock({ today })),
        gate = object : PrefetchGate {
            override val foregroundInFlight = MutableStateFlow(busy)

            override fun isCoolingDown() = false
        },
        conditions = PrefetchConditions { PrefetchState(allowed = true, metered = false) },
        scope = backgroundScope,
        dispatcher = dispatcher,
        clock = FakeClock({ today }, { testScheduler.currentTime }),
        rules = rules,
    )

    private fun TestScope.viewModel(repo: FakeGarminRepository, prefetcher: Prefetcher) =
        TodayViewModel(
            repo,
            FakeOutings(),
            initialDate = day,
            clock = FakeClock({ today }),
            prefetcher = prefetcher,
            compute = dispatcher,
        )

    /** Lets the prefetch worker (backgroundScope, ignored by advanceUntilIdle) run for a while. */
    private fun TestScope.settle() {
        testScheduler.advanceTimeBy(10 * 60_000L)
        testScheduler.runCurrent()
    }

    /**
     * Limits apply when someone scrolls fast: swiping through 10 days in a
     * second loads only the day the user stops on and its neighbours, none of the days passed over.
     */
    @Test
    fun fastSwipeLoadsOnlyTheSettledDayAndItsNeighbours() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val prefetcher = prefetcher(repo)
        val vm = viewModel(repo, prefetcher)
        advanceUntilIdle()
        settle()
        for (i in 1..10) {
            vm.showDate(day.minusDays(i.toLong()))
            testScheduler.advanceTimeBy(100)
            runCurrent()
        }
        settle()
        val stop = day.minusDays(10)
        assertEquals(stop, vm.state.value.date)
        assertNotNull(vm.state.value.content.data)
        // Passed over and not next to the first or the last day: never asked for.
        val passed = (4..6).map { day.minusDays(it.toLong()) }
        val asked = passed.flatMap { d -> listOf("summary/$d", "sleep/$d", "hrv/$d", "hr/$d") }
            .filter { it in repo.network }
        assertTrue("days swiped past were fetched: $asked", asked.isEmpty())
        // The settled day and its neighbours were.
        for (d in listOf(stop, stop.minusDays(3), stop.plusDays(3))) {
            assertTrue("summary/$d" in repo.network)
        }
    }

    /** A swipe drops the prefetch queue around the day being left at once. */
    @Test
    fun swipeDropsThePrefetchQueue() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val prefetcher = prefetcher(repo, busy = 1)
        val vm = viewModel(repo, prefetcher)
        advanceUntilIdle()
        assertTrue(prefetcher.queuedKeys.isNotEmpty())
        vm.showDate(day.minusDays(1))
        assertTrue(prefetcher.queuedKeys.isEmpty())
    }

    /** A day load that ends after the user switched to Week must not take Week's prefetch focus. */
    @Test
    fun hiddenScreenDoesNotTakeThePrefetchFocus() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        // A foreground request keeps the worker waiting, so the queue shows who has the focus.
        val gate = object : PrefetchGate {
            override val foregroundInFlight = MutableStateFlow(1)

            override fun isCoolingDown() = false
        }
        val prefetcher = Prefetcher(
            target = RepositoryPrefetchTarget(repo, FakeClock({ today })),
            gate = gate,
            conditions = PrefetchConditions { PrefetchState(allowed = true, metered = false) },
            scope = backgroundScope,
            dispatcher = dispatcher,
            clock = FakeClock({ today }, { testScheduler.currentTime }),
            // No warm-up: the Day focus below queues days only.
            rules = PrefetchRules.App.copy(warmPeriods = emptySet()),
        )
        val vm = TodayViewModel(
            repo,
            FakeOutings(),
            initialDate = day,
            clock = FakeClock({ today }),
            prefetcher = prefetcher,
            compute = dispatcher,
        )
        vm.onHidden()
        prefetcher.focus(PrefetchFocus.Period(DateRange.isoWeek(day), PeriodKind.Week))
        advanceUntilIdle()
        assertTrue(prefetcher.queuedKeys.isNotEmpty())
        assertTrue(prefetcher.queuedKeys.all { it.startsWith("period/") })
        vm.onVisible()
        assertTrue(prefetcher.queuedKeys.isNotEmpty())
        assertTrue(prefetcher.queuedKeys.all { it.startsWith("day/") })
    }
}
