// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.prefetch.PrefetchPlanner
import io.github.saltboard.data.prefetch.RepositoryPrefetchTarget
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
 * Week and Month load, refresh and fail per card (android/docs/architecture.md section 3
 * "Per-card loading"): a slow or failing request holds only its own card. Virtual time, fake
 * repository, synthetic values.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModelPerCardTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-03") // Thursday
    private val thisWeek = DateRange.isoWeek(today)
    private val lastWeek = PrefetchPlanner.shift(thisWeek, PeriodKind.Week, -1)
    private val weekBefore = PrefetchPlanner.shift(lastWeek, PeriodKind.Week, -1)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * The fake repository with scriptable steps and HRV, and requests that can be held until
     * released ([sleepGate] for the sleep of [heldRange], [daysGate] for the daily summaries of
     * [heldRange]). Every call still goes through the fake, so the cache and the request log
     * ([FakeGarminRepository.network]) stay real.
     */
    private inner class ScriptedRepository(
        val fake: FakeGarminRepository = FakeGarminRepository(),
    ) : GarminRepository by fake {
        var steps = 6_000.0
        var hrvLastNight = 40
        var hrvError: GarminException? = null
        var daysError: GarminException? = null
        var heldRange: DateRange = thisWeek
        var sleepGate: CompletableDeferred<Unit>? = null
        var daysGate: CompletableDeferred<Unit>? = null

        /** Only a request to Garmin waits; a cache read answers at once. */
        private suspend fun hold(gate: CompletableDeferred<Unit>?, range: DateRange) {
            val network = currentCoroutineContext()[CacheOnlyRequest] == null
            if (network && range == heldRange) gate?.await()
        }

        override suspend fun dailySummaries(
            range: DateRange,
            refresh: Boolean,
        ): List<DailySummaryV2> {
            hold(daysGate, range)
            if (range == thisWeek) daysError?.let { throw it }
            fake.dailySummaries(range, refresh)
            return range.days().filter { !it.isAfter(today) }.map { day ->
                DailySummaryV2(
                    calendarDate = "$day",
                    movement = MovementV2(steps = GoalValueV2(value = steps, goal = GOAL)),
                    includesWellnessData = true,
                )
            }
        }

        override suspend fun hrvSummaries(range: DateRange, refresh: Boolean): List<HrvSummary> {
            if (range == thisWeek) hrvError?.let { throw it }
            fake.hrvSummaries(range, refresh)
            return range.days().filter { !it.isAfter(today) }.map { day ->
                HrvSummary(calendarDate = "$day", lastNightAvg = hrvLastNight)
            }
        }

        override suspend fun sleepSummaries(range: DateRange, refresh: Boolean): List<DailySleep> {
            hold(sleepGate, range)
            return fake.sleepSummaries(range, refresh)
        }
    }

    private fun viewModel(repo: GarminRepository) = TrendsViewModel(
        TrendsPeriod.Week,
        repo,
        clock = FakeClock({ today }),
        compute = dispatcher,
    )

    private val shown: TrendsViewModel.() -> TrendsSummary = { state.value.content.data!! }

    /**
     * Garmin names a weigh-in before every range, so the Weight card needs no backwards search
     * (#143, TrendsWeighInSearchTest) and the request counts here are the period's parts alone.
     */
    private fun FakeGarminRepository.withWeighInBefore() = apply {
        weightPrevious = WeightEntry(calendarDate = "2026-11-01", date = 1L, weight = 80_000.0)
    }

    /** Caches every prefetch part of [range] (and its comparison week) except those in [except]. */
    private suspend fun prefetchExcept(
        repo: GarminRepository,
        range: DateRange,
        vararg except: String,
    ) {
        val item = PrefetchItem.Period(range, PrefetchPlanner.shift(range, PeriodKind.Week, -1))
        RepositoryPrefetchTarget(repo, FakeClock({ today })).parts(item)
            .filter { it.key !in except }
            .forEach { it.fetch() }
    }

    /** Every state [TrendsViewModel.state] emits from now on. */
    private fun TestScope.record(vm: TrendsViewModel): List<TrendsUiState> {
        val states = mutableListOf<TrendsUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }
        return states
    }

    @Test
    fun aPartThatNeverReturnsLeavesTheOtherCardsRendered() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply { sleepGate = CompletableDeferred() }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val content = vm.state.value.content
        assertFalse(content.isLoading)
        val summary = vm.shown()
        // Only the sleep card waits; the others are rendered.
        assertEquals(setOf(TrendsInput.Sleep), summary.pending)
        assertTrue(summary.loading(TrendsInput.Sleep))
        assertFalse(summary.loading(TrendsInput.Days, TrendsInput.Activities, TrendsInput.Hrv))
        assertEquals(6_000.0, summary.steps.dailyAverage!!, EPS)
        assertEquals(40.0, summary.hrv.mean!!, EPS)
        // No hint card is decided while a part of the period is missing (it would flash).
        assertFalse(summary.hintReady)
        // The insights read the nights: they wait too.
        assertTrue(summary.insights.isEmpty())

        repo.sleepGate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.shown().pending.isEmpty())
        assertTrue(vm.shown().hintReady)
        assertFalse(vm.state.value.content.isRefreshing)
    }

    @Test
    fun aComparisonLineFillsInWhenThePreviousWeekArrives() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply {
            heldRange = lastWeek
            daysGate = CompletableDeferred()
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val waiting = vm.shown()
        // The steps card is drawn; its change line keeps its place.
        assertFalse(waiting.loading(TrendsInput.Days))
        assertNotNull(waiting.steps.dailyAverage)
        assertNull(waiting.steps.change)
        assertTrue(waiting.steps.changePending)
        // A card without readings ("—") has no change line to wait for.
        assertFalse(waiting.restingHr.changePending)
        // A running week shows no intensity change: nothing waits for one.
        assertFalse(waiting.intensity.changePending)

        repo.steps = 3_000.0
        repo.daysGate?.complete(Unit)
        advanceUntilIdle()
        val filled = vm.shown()
        assertFalse(filled.steps.changePending)
        assertNotNull(filled.steps.change)
    }

    /** Regression (#77): a failing part never holds back the other cards on an auto-refresh. */
    @Test
    fun aFailedPartOnAutoRefreshKeepsItsCachedValueWhileTheOthersUpdate() = runTest(dispatcher) {
        val repo = ScriptedRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(6_000.0, vm.shown().steps.dailyAverage!!, EPS)
        assertEquals(40.0, vm.shown().hrv.mean!!, EPS)

        repo.steps = 9_000.0
        repo.hrvLastNight = 55
        repo.hrvError = GarminException.Http(500, "/hrv")
        repo.fake.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        val summary = vm.shown()
        // The steps updated, the failed HRV kept its cached value, and nothing is reported.
        assertEquals(9_000.0, summary.steps.dailyAverage!!, EPS)
        assertEquals(40.0, summary.hrv.mean!!, EPS)
        assertFalse(summary.failed.any)
        assertNull(vm.state.value.content.error)
        assertFalse(vm.state.value.content.isRefreshing)
    }

    @Test
    fun aPullReportsTheFailureButKeepsTheCachedValue() = runTest(dispatcher) {
        val repo = ScriptedRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val error = GarminException.Http(500, "/hrv")
        repo.hrvError = error
        repo.steps = 2_000.0
        vm.refresh()
        advanceUntilIdle()
        assertEquals(error, vm.state.value.content.error)
        assertEquals(40.0, vm.shown().hrv.mean!!, EPS)
        assertEquals(2_000.0, vm.shown().steps.dailyAverage!!, EPS)
    }

    @Test
    fun aPartlyCachedWeekShowsEveryCachedCardFirst() = runTest(dispatcher) {
        val repo = FakeGarminRepository().withWeighInBefore()
        prefetchExcept(repo, thisWeek, "period/$thisWeek/sleep")
        val prefetched = repo.network.size
        val vm = viewModel(repo)
        val states = record(vm)
        advanceUntilIdle()
        // The first page drawn is read from the cache: every card but sleep, no page skeleton.
        val first = states.first { it.content.data != null }
        assertEquals(setOf(TrendsInput.Sleep), first.content.data!!.pending)
        assertFalse(first.content.isLoading)
        assertTrue(vm.shown().pending.isEmpty())
        // Only the missing part went to Garmin (and the new-user lookup of an empty week).
        val asked = repo.network.drop(prefetched).filterNot { it.startsWith("activities/0/1/") }
        assertEquals(listOf("sleeps/$thisWeek"), asked)
    }

    @Test
    fun aPartlyCachedNeighbourIsDrawnAndOpensWithoutThePageSkeleton() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        // The week's own parts are also this week's comparison: leave out one of its own
        // comparison week's instead.
        prefetchExcept(repo, lastWeek, "period/$weekBefore/sleep")
        val vm = viewModel(repo)
        advanceUntilIdle()
        val neighbour = vm.state.value.neighbours[lastWeek]
        assertNotNull(neighbour)
        assertEquals(setOf(TrendsInput.PreviousSleep), neighbour!!.pending)

        val states = record(vm)
        vm.showContaining(lastWeek.start)
        val first = states.first { it.range == lastWeek }
        assertNotNull(first.content.data)
        assertFalse(first.content.isLoading)
        advanceUntilIdle()
        assertTrue(states.filter { it.range == lastWeek }.none { it.content.data == null })
        assertTrue(vm.shown().pending.isEmpty())
    }

    /** The parts are the shared PeriodCalls, as prefetch makes them: each asked for once. */
    @Test
    fun everyPartIsRequestedOnce() = runTest(dispatcher) {
        val repo = FakeGarminRepository().withWeighInBefore()
        viewModel(repo)
        advanceUntilIdle()
        val own = { r: DateRange ->
            listOf(
                "summaries/$r",
                "sleeps/$r",
                "hrvs/$r",
                "activities/0/$ACTIVITY_PAGE/$r/null",
                "maxmet/$r",
                "weight/$r",
            )
        }
        val expected = own(thisWeek) + own(lastWeek) +
            "summaries/${ScreenRequests.periodBaseline(thisWeek)}" +
            "fitnessage/${ScreenRequests.periodFitnessDate(thisWeek, today)}"
        for (key in expected) assertEquals(key, 1, repo.network.count { it == key })
        // 14 parts and the new-user lookup of an empty week, nothing else.
        assertEquals(expected.size + 1, repo.network.size)
        assertEquals(repo.network.distinct(), repo.network)

        // A prefetched week costs no request for its parts.
        val other = DateRange.isoWeek(today.minusWeeks(10))
        prefetchExcept(repo, other)
        val before = repo.network.size
        viewModel(repo).showContaining(other.start)
        advanceUntilIdle()
        val asked = repo.network.drop(before).filter { other.toString() in it }
        assertTrue("week parts asked again: $asked", asked.isEmpty())
    }

    @Test
    fun aCardThatFailedWithNothingCachedIsRetriedQuietly() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply { hrvError = GarminException.Http(500, "/hrv") }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(listOf(TrendsInput.Hrv), vm.shown().failed.inputs)
        assertNull(vm.shown().hrv.mean)

        repo.hrvError = null
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(40.0, vm.shown().hrv.mean!!, EPS)
        assertFalse(vm.shown().failed.any)
        assertNull(vm.state.value.content.error)
        // Nothing failed any more and nothing is stale: no further refresh.
        val asked = repo.fake.network.size
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(asked, repo.fake.network.size)
    }

    @Test
    fun aFirstLoadReportsTheErrorOfACardWithNothingCached() = runTest(dispatcher) {
        val error = GarminException.Http(500, "/summaries")
        val repo = ScriptedRepository().apply { daysError = error }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(error, vm.state.value.content.error)
        assertEquals(error, vm.shown().failed.error)
        // The other cards are rendered.
        assertEquals(40.0, vm.shown().hrv.mean!!, EPS)
    }

    @Test
    fun aLostLoginStopsTheLoadWithoutAnErrorCard() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply { daysError = GarminException.InvalidApiKey(401) }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertNull(vm.state.value.content.error)
    }

    private companion object {
        /** Page size of the fake's `activitiesIn`. */
        const val ACTIVITY_PAGE = 100

        /** A synthetic daily step goal. */
        const val GOAL = 8_000.0

        const val EPS = 1e-9
    }
}
