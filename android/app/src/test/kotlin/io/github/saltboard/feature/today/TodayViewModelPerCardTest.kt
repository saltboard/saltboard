// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.prefetch.RepositoryPrefetchTarget
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import java.time.LocalDate
import java.time.LocalTime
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
import kotlinx.coroutines.test.runCurrent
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
 * Today loads, refreshes and fails per card (android/docs/architecture.md section 3 "Per-card
 * loading"): a slow or failing request holds only its own card. Virtual time, fake repository,
 * synthetic values.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelPerCardTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-03")
    private val day = LocalDate.parse("2026-11-20")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * The fake repository with a scriptable summary and HRV value, and requests that can be held
     * until released ([sleepGate], [latestGate]). Every call still goes through the fake, so the
     * cache and the request log ([FakeGarminRepository.network]) stay real.
     */
    private class ScriptedRepository(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var steps = 1_000
        var hrvLastNight = 40
        var hrvError: GarminException? = null
        var summaryError: GarminException? = null
        var sleepGate: CompletableDeferred<Unit>? = null
        var latestGate: CompletableDeferred<Unit>? = null

        override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? {
            summaryError?.let { throw it }
            fake.dailySummary(date, refresh)
            return DailySummary(totalSteps = steps, includesWellnessData = true)
        }

        override suspend fun hrv(date: LocalDate, refresh: Boolean): HrvDay? {
            hrvError?.let { throw it }
            fake.hrv(date, refresh)
            return HrvDay(hrvSummary = HrvSummary(lastNightAvg = hrvLastNight))
        }

        override suspend fun sleep(date: LocalDate, refresh: Boolean): DailySleep? {
            // Only the request to Garmin hangs; a cache read answers at once.
            if (currentCoroutineContext()[CacheOnlyRequest] == null) sleepGate?.await()
            return fake.sleep(date, refresh)
        }

        override suspend fun activities(
            start: Int,
            limit: Int,
            range: DateRange?,
            activityType: String?,
            refresh: Boolean,
        ): List<ActivityListItem> {
            if (range == null && currentCoroutineContext()[CacheOnlyRequest] == null) {
                latestGate?.await()
            }
            return fake.activities(start, limit, range, activityType, refresh)
        }

        override suspend fun activitiesIn(range: DateRange, refresh: Boolean) =
            activities(0, ACTIVITY_PAGE, range, null, refresh)

        /** A VO2max estimate on [vo2Date] (none when null), so the Fitness card has something. */
        var vo2Date: LocalDate? = null

        /** Thrown by the VO2max requests (the Fitness card) while set. */
        var vo2Error: GarminException? = null

        /** Holds the VO2max requests that go to Garmin (a cache read answers at once). */
        var vo2Gate: CompletableDeferred<Unit>? = null

        override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> {
            if (currentCoroutineContext()[CacheOnlyRequest] == null) vo2Gate?.await()
            vo2Error?.let { throw it }
            fake.maxMetrics(range, refresh)
            val date = vo2Date?.takeIf { it in range.start..range.endInclusive }
                ?: return emptyList()
            return listOf(
                MaxMetDay(MaxMetValue(calendarDate = "$date", vo2MaxPreciseValue = VO2)),
            )
        }
    }

    private fun viewModel(repo: GarminRepository, initial: LocalDate = day) = TodayViewModel(
        repo,
        FakeOutings(),
        initialDate = initial,
        clock = FakeClock({ today }),
        compute = dispatcher,
    )

    private val shown: TodayViewModel.() -> TodayModel = { state.value.content.data!! }

    /** Caches every part of [date] except the prefetch parts named in [except]. */
    private suspend fun prefetchExcept(
        repo: GarminRepository,
        date: LocalDate,
        vararg except: String,
    ) {
        RepositoryPrefetchTarget(repo, FakeClock({ today })).parts(PrefetchItem.Day(date))
            .filter { it.key !in except }
            .forEach { it.fetch() }
    }

    /** Every state [TodayViewModel.state] emits from now on. */
    private fun TestScope.record(vm: TodayViewModel): List<TodayUiState> {
        val states = mutableListOf<TodayUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }
        return states
    }

    @Test
    fun aPartThatNeverCompletesHoldsOnlyItsOwnCard() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply { sleepGate = CompletableDeferred() }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val content = vm.state.value.content
        assertFalse(content.isLoading)
        val model = vm.shown()
        // Only the sleep card waits; every other card is rendered.
        assertEquals(Section.Loading, model.sleep)
        assertFalse(DayTile.Steps in model.loading)
        assertFalse(DayTile.Vitals in model.loading)
        assertEquals(1_000, model.steps.count)
        assertEquals(40, model.vitals.hrv?.lastNight)
        assertEquals(Section.Hidden, model.activities)
        assertEquals(Section.Hidden, model.weight)
        assertEquals(Section.Hidden, model.heartRate)
        // No hint card is decided while sleep is missing (it would flash).
        assertNull(vm.state.value.dayState(LocalTime.NOON).hint)

        repo.sleepGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(Section.Hidden, vm.shown().sleep)
        assertFalse(vm.state.value.content.isRefreshing)
    }

    /** Regression (#75): a failing part never holds back the other cards on an auto-refresh. */
    @Test
    fun aFailedPartOnAutoRefreshKeepsItsCachedValueWhileTheOthersUpdate() = runTest(dispatcher) {
        val repo = ScriptedRepository()
        val vm = viewModel(repo, initial = today)
        advanceUntilIdle()
        assertEquals(1_000, vm.shown().steps.count)
        assertEquals(40, vm.shown().vitals.hrv?.lastNight)

        repo.steps = 5_000
        repo.hrvLastNight = 55
        repo.hrvError = GarminException.Http(500, "/hrv")
        repo.fake.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        val model = vm.shown()
        // The summary updated, the failed HRV kept its cached value, and nothing is reported.
        assertEquals(5_000, model.steps.count)
        assertEquals(40, model.vitals.hrv?.lastNight)
        assertFalse(model.vitals.failed)
        assertNull(vm.state.value.content.error)
        assertFalse(vm.state.value.content.isRefreshing)
    }

    @Test
    fun aPullReportsTheFailureButKeepsTheCachedValue() = runTest(dispatcher) {
        val repo = ScriptedRepository()
        val vm = viewModel(repo, initial = today)
        advanceUntilIdle()
        val error = GarminException.Http(500, "/hrv")
        repo.hrvError = error
        repo.steps = 2_000
        vm.refresh()
        advanceUntilIdle()
        assertEquals(error, vm.state.value.content.error)
        assertEquals(40, vm.shown().vitals.hrv?.lastNight)
        assertEquals(2_000, vm.shown().steps.count)
    }

    @Test
    fun aPartlyCachedDayOpensWithoutThePageSkeleton() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        prefetchExcept(repo, day, "day/$day/weight")
        val prefetched = repo.network.size
        val vm = viewModel(repo)
        // Read from the cache before the debounce, before any request.
        runCurrent()
        val model = vm.shown()
        assertEquals(Section.Loading, model.weight)
        assertFalse(DayTile.Steps in model.loading)
        assertFalse(DayTile.Vitals in model.loading)
        assertTrue(model.sleep !is Section.Loading)
        assertEquals(prefetched, repo.network.size)

        advanceUntilIdle()
        assertEquals(Section.Hidden, vm.shown().weight)
        // Only the missing part went to Garmin; the cached ones were not asked for again.
        // (The Fitness card's requests and the Weight card's search aside: prefetch does not
        // make them.)
        val asked = repo.network.drop(prefetched).filterNot { notADayPart(it) }
        assertEquals(listOf("weight/${DateRange.day(day)}"), asked)
    }

    @Test
    fun aPartlyCachedNeighbourIsDrawnAndOpensWithoutThePageSkeleton() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val previous = day.minusDays(1)
        prefetchExcept(repo, previous, "day/$previous/sleep")
        val vm = viewModel(repo)
        advanceUntilIdle()
        val neighbour = vm.state.value.neighbours[previous]
        assertNotNull(neighbour)
        assertEquals(Section.Loading, neighbour!!.sleep)
        assertFalse(DayTile.Vitals in neighbour.loading)
        // The fake day has no watch data: its steps wait for the hint's parts (sleep).
        assertTrue(DayTile.Steps in neighbour.loading)

        val states = record(vm)
        vm.showDate(previous)
        val first = states.first { it.date == previous }
        assertNotNull(first.content.data)
        assertFalse(first.content.isLoading)
        advanceUntilIdle()
        assertTrue(states.filter { it.date == previous }.none { it.content.data == null })
        assertTrue(vm.shown().sleep !is Section.Loading)
    }

    /** The parts are the shared DayCalls, as prefetch makes them: each asked for once. */
    @Test
    fun everyPartIsRequestedOnce() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        viewModel(repo)
        advanceUntilIdle()
        val range = DateRange.day(day)
        val context = ScreenRequests.dayContext(day)
        val expected = listOf(
            "summary/$day",
            "sleep/$day",
            "hrv/$day",
            "hr/$day",
            "bb/$range",
            "activities/0/$ACTIVITY_PAGE/$range/null",
            "weight/$range",
            "summaries/$context",
            "sleeps/$context",
        )
        for (key in expected) assertEquals(key, 1, repo.network.count { it == key })
        assertEquals(repo.network.distinct(), repo.network)

        // A prefetched day costs no request for its parts.
        val other = day.minusDays(10)
        prefetchExcept(repo, other)
        val before = repo.network.size
        viewModel(repo, initial = other)
        advanceUntilIdle()
        // Only the Fitness card's requests and the Weight card's search, which prefetch does not
        // make.
        val asked = repo.network.drop(before).filterNot { notADayPart(it) }
        assertTrue("day parts asked again: $asked", asked.isEmpty())
    }

    @Test
    fun aLostLoginStopsTheLoadWithoutAnErrorCard() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply { summaryError = GarminException.InvalidApiKey(401) }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertNull(vm.state.value.content.error)
        assertNull(vm.state.value.content.data)
    }

    @Test
    fun fitnessDoesNotWaitForTheLatestActivityLookup() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply {
            latestGate = CompletableDeferred()
            vo2Date = today
        }
        val vm = viewModel(repo, initial = today)
        advanceUntilIdle()
        // Today has no activity: the lookup runs (held here), and the Fitness card is shown
        // meanwhile.
        assertNull(vm.state.value.anyActivityEver)
        assertTrue(vm.state.value.fitness is Section.Shown)
        repo.latestGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(false, vm.state.value.anyActivityEver)
    }

    /** The Fitness card shows every day, also with an estimate from days before (#107). */
    @Test
    fun theFitnessCardShowsOnADayWithoutANewEstimate() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply { vo2Date = day.minusDays(12) }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val card = (vm.state.value.fitness as Section.Shown).value
        assertEquals(day.minusDays(12), card.vo2!!.estimate.date)
    }

    @Test
    fun theFitnessCardComesFromTheCacheBeforeAnyRequest() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply { vo2Date = day.minusDays(2) }
        viewModel(repo)
        advanceUntilIdle()
        val asked = repo.fake.network.size
        val again = viewModel(repo)
        // Before the swipe debounce: read from the cache, nothing asked from Garmin.
        runCurrent()
        assertTrue(again.state.value.fitness is Section.Shown)
        assertEquals(asked, repo.fake.network.size)
    }

    @Test
    fun aRateLimitNeverBlanksTheFitnessCard() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply { vo2Date = today }
        val vm = viewModel(repo, initial = today)
        advanceUntilIdle()
        val shown = vm.state.value.fitness
        assertTrue(shown is Section.Shown)

        repo.vo2Error = GarminException.RateLimited(60)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(shown, vm.state.value.fitness)
    }

    @Test
    fun aFailedFitnessCardWithNothingCachedOffersRetry() = runTest(dispatcher) {
        val error = GarminException.Http(500, "/maxmet")
        val repo = ScriptedRepository().apply { vo2Error = error }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(Section.Failed(error), vm.state.value.fitness)
        // Only its own card: the day's cards are there.
        assertEquals(1_000, vm.shown().steps.count)
    }

    @Test
    fun aFailedFitnessCardIsRetriedByTheNextAutomaticRefresh() = runTest(dispatcher) {
        // A settled day: nothing else is stale or failed, only the Fitness card.
        val repo = ScriptedRepository().apply {
            vo2Date = day.minusDays(5)
            vo2Error = GarminException.Http(500, "/maxmet")
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.state.value.fitness is Section.Failed)

        repo.vo2Error = null
        vm.refreshIfStale()
        advanceUntilIdle()
        val card = (vm.state.value.fitness as Section.Shown).value
        assertEquals(day.minusDays(5), card.vo2!!.estimate.date)
        // Nothing failed any more: no further refresh.
        val asked = repo.fake.network.size
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(asked, repo.fake.network.size)
    }

    @Test
    fun aFitnessCardThatNeverLoadsHoldsOnlyItsOwnCard() = runTest(dispatcher) {
        val repo = ScriptedRepository().apply {
            vo2Date = day.minusDays(5)
            vo2Gate = CompletableDeferred()
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        // The day is rendered and its refresh indicator is off; only the Fitness card waits.
        val content = vm.state.value.content
        assertFalse(content.isLoading)
        assertFalse(content.isRefreshing)
        assertEquals(1_000, vm.shown().steps.count)
        assertEquals(40, vm.shown().vitals.hrv?.lastNight)
        assertEquals(Section.Loading, vm.state.value.fitness)

        repo.vo2Gate?.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.state.value.fitness is Section.Shown)
    }

    @Test
    fun aCardThatFailedWithNothingCachedIsRetriedQuietly() = runTest(dispatcher) {
        // A settled day: its data is final and never stale.
        val repo = ScriptedRepository().apply { hrvError = GarminException.Http(500, "/hrv") }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.shown().vitals.failed)
        assertNull(vm.shown().vitals.hrv)

        repo.hrvError = null
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(40, vm.shown().vitals.hrv?.lastNight)
        assertFalse(vm.shown().vitals.failed)
        assertNull(vm.state.value.content.error)
        // Nothing failed any more: no further refresh.
        val asked = repo.fake.network.size
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(asked, repo.fake.network.size)
    }

    @Test
    fun aDayPartlyInMemoryReadsTheRestFromTheCacheBeforeTheDebounce() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val previous = day.minusDays(1)
        prefetchExcept(repo, previous, "day/$previous/sleep")
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(Section.Loading, vm.state.value.neighbours[previous]?.sleep)
        // The night reaches the cache later (another screen, the worker).
        repo.sleep(previous)
        val asked = repo.network.size
        vm.showDate(previous)
        runCurrent()
        assertTrue(vm.shown().sleep !is Section.Loading)
        assertEquals(asked, repo.network.size)
    }

    private companion object {
        /** The Fitness card's requests and the Weight card's search: not parts of the day. */
        fun notADayPart(key: String): Boolean =
            listOf("maxmet/", "fitnessage/", "weight/block/").any { key.startsWith(it) }

        /** Page size of the fake's `activitiesIn`. */
        const val ACTIVITY_PAGE = 100

        /** A synthetic VO2max value. */
        const val VO2 = 52.0
    }
}
