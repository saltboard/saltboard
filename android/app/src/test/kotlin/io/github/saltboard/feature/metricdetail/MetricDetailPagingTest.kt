// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.data.prefetch.PrefetchConditions
import io.github.saltboard.data.prefetch.PrefetchGate
import io.github.saltboard.data.prefetch.PrefetchState
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.prefetch.RepositoryPrefetchTarget
import io.github.saltboard.data.repository.DayCall
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Paging between days on the metric details with a Day card or a day sample (#142), for each of
 * them: a day in memory or the cache is shown at once without its Day card's placeholder and is
 * not fetched again when it is settled; a day not cached shows only its Day card's placeholder and
 * loads after the settle delay; days swiped past cost no requests; the days next to the shown one
 * are read from the cache for the pager (also when prefetch finishes one); prefetch gets the
 * focus on the settled day's request only. Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(Parameterized::class)
class MetricDetailPagingTest(private val metric: DetailMetric) {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")

    /** The request of a day this metric's page needs. */
    private val call: DayCall<*> = checkNotNull(MetricDetailViewModel.dayCall(metric))

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(
        repo: FakeGarminRepository,
        date: LocalDate = today,
        prefetcher: Prefetcher? = null,
        prefetched: Flow<PrefetchItem> = prefetcher?.completed ?: emptyFlow(),
    ) = MetricDetailViewModel(
        metric,
        date,
        metric.defaultRange,
        repo,
        clock = FakeClock({ today }),
        prefetcher = prefetcher,
        prefetched = prefetched,
    )

    /** The fake's key of [call] on [day] (what it records when the request goes out). */
    private fun keyOf(day: LocalDate): String = FakeGarminRepository().let { fresh ->
        runBlocking { call.load(fresh, day) }
        fresh.network.single()
    }

    /** Puts [day]'s request in [repo]'s cache, as prefetch or an earlier visit does. */
    private fun cache(repo: FakeGarminRepository, day: LocalDate) {
        repo.cached += keyOf(day)
    }

    /** Every state from now on. */
    private fun TestScope.record(vm: MetricDetailViewModel): List<MetricDetailUiState> {
        val states = mutableListOf<MetricDetailUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }
        return states
    }

    /** The Day card waits for its data (fitness age has none: its sample is in the history). */
    private val MetricDetailUiState.waitsForTheDay: Boolean
        get() = dayLoading

    @Test
    fun aCachedDayIsShownAtOnceAndASettledOneIsNotFetchedAgain() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val day = today.minusDays(1)
        cache(repo, day)
        val vm = viewModel(repo)
        advanceUntilIdle()
        val states = record(vm)

        vm.showDate(day)
        runCurrent()
        assertEquals(day, vm.state.value.date)
        assertTrue(
            "no Day card placeholder for a cached day",
            states.none { it.date == day && it.waitsForTheDay },
        )
        advanceUntilIdle()
        assertFalse(keyOf(day) in repo.network)
    }

    @Test
    fun aDayNotCachedLoadsOnlyAfterTheSettleDelay() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val day = today.minusDays(5)

        vm.showDate(day)
        runCurrent()
        assertEquals(MetricDetailViewModel.hasDayChart(metric), vm.state.value.waitsForTheDay)
        advanceTimeBy(PrefetchFocusSink.SETTLE_MILLIS - 1)
        runCurrent()
        assertFalse("loaded before the settle", keyOf(day) in repo.network)
        advanceUntilIdle()
        assertTrue(keyOf(day) in repo.network)
        assertFalse(vm.state.value.waitsForTheDay)
    }

    @Test
    fun daysSwipedPastCostNoRequests() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        for (i in 1..6) {
            vm.showDate(today.minusDays(i.toLong()))
            advanceTimeBy(100)
            runCurrent()
        }
        advanceUntilIdle()
        val passed = (2..5).map {
            keyOf(today.minusDays(it.toLong()))
        }.filter { it in repo.network }
        assertTrue("days swiped past were fetched: $passed", passed.isEmpty())
        assertTrue(keyOf(today.minusDays(6)) in repo.network)
    }

    @Test
    fun theNeighbouringDaysAreReadFromTheCacheOnly() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val day = today.minusDays(3)
        cache(repo, day.minusDays(1))
        val vm = viewModel(repo, date = day)
        advanceUntilIdle()
        val before = vm.state.value.page(day.minusDays(1))
        val after = vm.state.value.page(day.plusDays(1))
        assertEquals(day.minusDays(1), before.date)
        assertFalse("the cached day before is drawn", before.waitsForTheDay)
        assertEquals(MetricDetailViewModel.hasDayChart(metric), after.waitsForTheDay)
        // The day after is not cached: only looked up, never asked for.
        assertFalse(keyOf(day.plusDays(1)) in repo.network)
        assertTrue(keyOf(day.plusDays(1)) in repo.misses)
    }

    @Test
    fun aPrefetchedNeighbourIsReadFromTheCacheWhenPrefetchFinishesIt() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val day = today.minusDays(3)
        val prefetched = MutableSharedFlow<PrefetchItem>()
        val vm = viewModel(repo, date = day, prefetched = prefetched)
        advanceUntilIdle()
        val next = day.plusDays(1)
        if (MetricDetailViewModel.hasDayChart(metric)) {
            assertTrue(vm.state.value.page(next).waitsForTheDay)
        }

        cache(repo, next)
        prefetched.emit(PrefetchItem.DayPart(next, call))
        advanceUntilIdle()
        assertFalse(vm.state.value.page(next).waitsForTheDay)
        if (metric == DetailMetric.FitnessAge) {
            assertTrue("the sample is looked up", keyOf(next) !in repo.network)
        }
    }

    @Test
    fun prefetchGetsTheFocusOnTheSettledDayRequestOnly() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val prefetcher = prefetcher(repo)
        val day = today.minusDays(3)
        val vm = viewModel(repo, date = day, prefetcher = prefetcher)
        advanceUntilIdle()
        assertEquals(
            listOf(day.minusDays(1), day.plusDays(1)).map { "day/$it/${call.name}" },
            prefetcher.queuedKeys,
        )

        vm.showDate(day.minusDays(1))
        assertTrue("a swipe drops the queue", prefetcher.queuedKeys.isEmpty())
        advanceUntilIdle()
        assertEquals(
            listOf(day.minusDays(2), day).map { "day/$it/${call.name}" },
            prefetcher.queuedKeys,
        )

        vm.onHidden()
        assertTrue("nothing from the background", prefetcher.queuedKeys.isEmpty())
    }

    /**
     * The real prefetcher over [repo] in virtual time; a foreground request in flight keeps it
     * waiting, so its queue shows what was planned.
     */
    private fun TestScope.prefetcher(repo: FakeGarminRepository) = Prefetcher(
        target = RepositoryPrefetchTarget(repo, FakeClock({ today })),
        gate = object : PrefetchGate {
            override val foregroundInFlight = MutableStateFlow(1)

            override fun isCoolingDown() = false
        },
        conditions = PrefetchConditions { PrefetchState(allowed = true, metered = false) },
        scope = backgroundScope,
        dispatcher = dispatcher,
        clock = FakeClock({ today }, { testScheduler.currentTime }),
    )

    companion object {
        /** The metrics whose page needs a request of its own day. */
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun metrics(): List<DetailMetric> =
            DetailMetric.entries.filter { MetricDetailViewModel.dayCall(it) != null }
    }
}
