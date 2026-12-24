// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.prefetch.PrefetchConditions
import io.github.saltboard.data.prefetch.PrefetchGate
import io.github.saltboard.data.prefetch.PrefetchPlanner
import io.github.saltboard.data.prefetch.PrefetchRules
import io.github.saltboard.data.prefetch.PrefetchState
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.prefetch.RepositoryPrefetchTarget
import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
 * Regression: a swiped-to week that is prefetched, or was shown before, is
 * shown at once, never as a skeleton first.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModelPrefetchTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-03")
    private val thisWeek = DateRange.isoWeek(today)
    private val lastWeek = PrefetchPlanner.shift(thisWeek, PeriodKind.Week, -1)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(repo: FakeGarminRepository, prefetcher: Prefetcher? = null) =
        TrendsViewModel(
            TrendsPeriod.Week,
            repo,
            clock = FakeClock({ today }),
            prefetcher = prefetcher,
            compute = dispatcher,
        )

    /** No foreground request in flight (or [busy] ones). */
    private class FakeGate(busy: Int = 0, private val coolingDown: Boolean = false) :
        PrefetchGate {
        override val foregroundInFlight = MutableStateFlow(busy)

        override fun isCoolingDown() = coolingDown
    }

    /** The real prefetcher over [repo], on Wi-Fi, in virtual time. */
    private fun TestScope.prefetcher(
        repo: FakeGarminRepository,
        gate: PrefetchGate = FakeGate(),
        rules: PrefetchRules = PrefetchRules.App,
    ) = Prefetcher(
        target = RepositoryPrefetchTarget(repo, FakeClock({ today })),
        gate = gate,
        conditions = PrefetchConditions { PrefetchState(allowed = true, metered = false) },
        scope = backgroundScope,
        dispatcher = dispatcher,
        clock = FakeClock({ today }, { testScheduler.currentTime }),
        rules = rules,
    )

    /**
     * Garmin names a weigh-in before every range, so the Weight card needs no backwards search
     * (#143, TrendsWeighInSearchTest) and only the periods' own requests count.
     */
    private fun repositoryWithWeighIn() = FakeGarminRepository().apply {
        weightPrevious = WeightEntry(calendarDate = "2026-06-01", date = 1L, weight = 80_000.0)
    }

    /** Lets the prefetch worker (backgroundScope, ignored by advanceUntilIdle) run for a while. */
    private fun TestScope.settle() {
        testScheduler.advanceTimeBy(10 * 60_000L)
        testScheduler.runCurrent()
    }

    /** Every state [TrendsViewModel.state] emits from now on. */
    private fun TestScope.record(vm: TrendsViewModel): List<TrendsUiState> {
        val states = mutableListOf<TrendsUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }
        return states
    }

    @Test
    fun prefetchedPreviousWeekIsShownWithoutSkeleton() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        // What the real prefetcher does for the previous week (with its own comparison week).
        val weekBefore = PrefetchPlanner.shift(lastWeek, PeriodKind.Week, -1)
        val item = PrefetchItem.Period(lastWeek, weekBefore)
        RepositoryPrefetchTarget(repo, FakeClock({ today })).parts(item).forEach { it.fetch() }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(setOf(lastWeek), vm.state.value.neighbours.keys)
        val networkBefore = repo.network.size
        val states = record(vm)
        vm.showContaining(lastWeek.start)
        val first = states.first { it.range == lastWeek }
        assertNotNull(first.content.data)
        assertFalse(first.content.isLoading)
        advanceUntilIdle()
        assertTrue(states.filter { it.range == lastWeek }.none { it.content.isLoading })
        // Everything the page needs was prefetched: no request at all (the fitness age included).
        assertEquals(networkBefore, repo.network.size)
    }

    @Test
    fun swipingBackToASeenWeekShowsItAtOnce() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        // A week with nothing cached (last week's parts are this week's comparison: cached).
        vm.showContaining(today.minusWeeks(3))
        assertTrue(vm.state.value.content.isLoading)
        advanceUntilIdle()
        val states = record(vm)
        vm.showContaining(today)
        val first = states.first { it.range == thisWeek }
        assertNotNull(first.content.data)
        assertFalse(first.content.isLoading)
    }

    /**
     * When the app opens, everything is loaded before the first swipe: after Today's warm-up Trends
     * opens from the cache in both lengths, with the previous period ready for the swipe, and sends
     * no request for any of it.
     */
    @Test
    fun bothLengthsOpenFromTheCacheAfterToday() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val prefetcher = prefetcher(repo)
        prefetcher.focus(PrefetchFocus.Day(today))
        settle()
        val networkBefore = repo.network.size
        val week = viewModel(repo, prefetcher)
        val month = TrendsViewModel(
            TrendsPeriod.Month,
            repo,
            clock = FakeClock({ today }),
            compute = dispatcher,
        )
        runCurrent()
        // Read from the cache before any request: the period, not the skeleton.
        assertNotNull(week.state.value.content.data)
        assertNotNull(month.state.value.content.data)
        assertEquals(thisWeek, week.state.value.range)
        advanceUntilIdle()
        assertEquals(setOf(lastWeek), week.state.value.neighbours.keys)
        val lastMonth = DateRange.month(LocalDate.parse("2026-11-01"))
        assertEquals(setOf(lastMonth), month.state.value.neighbours.keys)
        val warmed = listOf(thisWeek, lastWeek, DateRange.month(today), lastMonth)
            .map { it.toString() } + "fitnessage/"
        val sent = repo.network.drop(networkBefore)
        assertTrue(
            "no request for the warmed periods: $sent",
            sent.none { k ->
                warmed.any { it in k }
            },
        )
    }

    /**
     * Regression: with session budgets switched on, Week still gets its neighbours after day
     * prefetches have spent the whole session budget (days and periods are budgeted separately),
     * so swiping does not show a skeleton.
     */
    @Test
    fun previousWeekIsPrefetchedAndPublishedAfterDayPrefetch() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val prefetcher =
            prefetcher(repo, rules = BUDGETED.copy(warmPeriods = emptySet()))
        prefetcher.focus(PrefetchFocus.Day(LocalDate.parse("2026-06-10")))
        settle()
        prefetcher.focus(PrefetchFocus.Day(LocalDate.parse("2026-05-10")))
        settle()
        assertEquals(BUDGETED.sessionBudget, prefetcher.requestsThisSession)
        val vm = viewModel(repo, prefetcher)
        settle()
        assertEquals(setOf(lastWeek), vm.state.value.neighbours.keys)
    }

    /**
     * Swiping through 10 weeks (or months) in a second loads only the period the user
     * stops on and its neighbours, none of the periods passed over.
     */
    @Test
    fun fastSwipeLoadsOnlyTheSettledPeriodAndItsNeighbours() = runTest(dispatcher) {
        for (period in TrendsPeriod.entries) {
            val repo = FakeGarminRepository()
            val vm = TrendsViewModel(
                period,
                repo,
                clock = FakeClock({ today }),
                prefetcher = prefetcher(repo),
                compute = dispatcher,
            )
            advanceUntilIdle()
            settle()
            for (page in 1..10) {
                vm.showPage(page)
                testScheduler.advanceTimeBy(100)
                runCurrent()
            }
            settle()
            val stop = period.rangeForPage(10, today)
            assertEquals(stop, vm.state.value.range)
            assertNotNull(vm.state.value.content.data)
            // Passed over and not next to the first or the last period (or their comparison periods).
            val passed = (3..8).map { period.rangeForPage(it, today).toString() }
            val asked = repo.network.filter { k -> passed.any { it in k } }
            assertTrue("$period swiped past were fetched: $asked", asked.isEmpty())
            // The settled period, its comparison period and both neighbours were.
            for (page in listOf(10, 11, 12, 9)) {
                val range = period.rangeForPage(page, today).toString()
                assertTrue("$period page $page", repo.network.any { range in it })
            }
        }
    }

    /** After Today's warm-up a change of the length, both ways, shows data at once for free. */
    @Test
    fun changingTheLengthAfterTodayCostsNothing() = runTest(dispatcher) {
        val repo = repositoryWithWeighIn()
        val prefetcher = prefetcher(repo)
        prefetcher.focus(PrefetchFocus.Day(today))
        settle()
        val vm = viewModel(repo, prefetcher)
        settle()
        val networkBefore = repo.network.size
        val states = record(vm)
        for (length in listOf(TrendsPeriod.Month, TrendsPeriod.Week, TrendsPeriod.Month)) {
            vm.showLength(length)
            assertEquals(length.rangeContaining(today), vm.state.value.range)
            assertEquals(length, vm.state.value.period)
            assertNotNull(vm.state.value.content.data)
            settle()
        }
        assertTrue(states.none { it.content.isLoading })
        assertEquals(emptyList<String>(), repo.network.drop(networkBefore))
    }

    /**
     * The month of an older week is prefetched after the week's neighbours, so the change shows it
     * at once and asks for none of it again; back again is the week that was shown.
     */
    @Test
    fun theOtherLengthOfAnOlderWeekIsPrefetchedLast() = runTest(dispatcher) {
        val repo = repositoryWithWeighIn()
        val vm = viewModel(repo, prefetcher(repo))
        settle()
        val before = repo.network.size
        val week = DateRange.isoWeek(LocalDate.parse("2026-08-12"))
        val month = DateRange.month(LocalDate.parse("2026-08-12"))
        vm.showContaining(week.start)
        settle()
        val asked = repo.network.drop(before)
        val firstOfMonth = asked.indexOfFirst { "$month" in it }
        val next = PrefetchPlanner.shift(week, PeriodKind.Week, 1)
        assertTrue("$asked", firstOfMonth > asked.indexOfFirst { "$next" in it })
        val networkBefore = repo.network.size
        vm.showLength(TrendsPeriod.Month)
        assertEquals(month, vm.state.value.range)
        assertNotNull(vm.state.value.content.data)
        settle()
        assertTrue(repo.network.drop(networkBefore).none { "$month" in it })
        vm.showLength(TrendsPeriod.Week)
        assertEquals(week, vm.state.value.range)
        assertNotNull(vm.state.value.content.data)
    }

    /** During a 429 cool-down the other length is not prefetched either. */
    @Test
    fun theOtherLengthRespectsTheCooldown() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo, prefetcher(repo, FakeGate(coolingDown = true)))
        settle()
        val month = DateRange.month(today)
        assertTrue("${repo.network}", repo.network.none { "$month" in it })
        assertEquals(TrendsPeriod.Week, vm.state.value.period)
    }

    /**
     * A length that is not in the cache keeps the rules of a swipe: its skeletons at once, no
     * request before it has stayed, and none at all for one passed over.
     */
    @Test
    fun anUncachedLengthLoadsOnceItStays() = runTest(dispatcher) {
        val repo = repositoryWithWeighIn()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val before = repo.network.size
        vm.showLength(TrendsPeriod.Month)
        assertTrue(vm.state.value.content.isLoading)
        testScheduler.advanceTimeBy(100)
        vm.showLength(TrendsPeriod.Week)
        assertNotNull(vm.state.value.content.data)
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repo.network.drop(before))
        vm.showLength(TrendsPeriod.Month)
        advanceUntilIdle()
        assertNotNull(vm.state.value.content.data)
        assertTrue(repo.network.drop(before).any { "${DateRange.month(today)}" in it })
    }

    /** The arrows, the pager and "Go to this month" act on the chosen length. */
    @Test
    fun steppingFollowsTheChosenLength() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository())
        vm.showLength(TrendsPeriod.Month)
        vm.previous()
        assertEquals(DateRange.month(LocalDate.parse("2026-11-01")), vm.state.value.range)
        vm.showPage(4)
        assertEquals(DateRange.month(LocalDate.parse("2026-08-01")), vm.state.value.range)
        vm.next()
        assertEquals(DateRange.month(LocalDate.parse("2026-09-01")), vm.state.value.range)
        assertEquals(TrendsPeriod.Month.maxPage(today), vm.state.value.maxPage)
        vm.showToday()
        assertEquals(DateRange.month(today), vm.state.value.range)
        vm.showLength(TrendsPeriod.Week)
        assertEquals(thisWeek, vm.state.value.range)
    }

    /** A swipe drops the prefetch queue around the period being left at once. */
    @Test
    fun swipeDropsThePrefetchQueue() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val prefetcher = prefetcher(repo, FakeGate(busy = 1))
        val vm = viewModel(repo, prefetcher)
        advanceUntilIdle()
        assertTrue(prefetcher.queuedKeys.isNotEmpty())
        vm.showPage(3)
        assertTrue(prefetcher.queuedKeys.isEmpty())
    }

    /** A load that ends after the user left the tab must not take the prefetch focus of the shown screen. */
    @Test
    fun hiddenScreenDoesNotTakeThePrefetchFocus() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        // A foreground request keeps the worker waiting, so the queue shows who has the focus.
        val prefetcher = prefetcher(
            repo,
            FakeGate(busy = 1),
            PrefetchRules.App.copy(warmPeriods = emptySet()),
        )
        val vm = viewModel(repo, prefetcher)
        vm.onHidden()
        prefetcher.focus(PrefetchFocus.Day(LocalDate.parse("2026-11-20")))
        advanceUntilIdle()
        assertTrue(prefetcher.queuedKeys.isNotEmpty())
        assertTrue(prefetcher.queuedKeys.all { it.startsWith("day/") })
        vm.onVisible()
        assertTrue(prefetcher.queuedKeys.isNotEmpty())
        assertTrue(prefetcher.queuedKeys.all { it.startsWith("period/") })
    }

    private companion object {
        /** The app's rules with the optional budgets switched on (the app has none). */
        val BUDGETED = PrefetchRules.App.copy(sessionBudget = 60, perMinuteBudget = 20)
    }
}
