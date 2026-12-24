// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.QuietRequest
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.WeighInSearch
import io.github.saltboard.feature.metricdetail.MetricDetailMath
import io.github.saltboard.feature.metricdetail.MetricDetailViewModel
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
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
 * Today's Weight card with a weigh-in older than the day's request reaches (#107): the Weight
 * detail's backwards search, in its own job and from the cache first, shared with the detail,
 * never with "Show weight" off. Virtual time, fake repository, synthetic weigh-ins.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayWeighInSearchTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-03")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Search blocks can wait for a gate or fail; every block call is logged. */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        /** Blocks that go to Garmin wait for this gate. */
        var blockGate: CompletableDeferred<Unit>? = null

        /** Thrown by a block that goes to Garmin (a cached block answers). */
        var blockError: GarminException? = null

        /** Blocks that went to Garmin, and whether each was a quiet read. */
        val fetched = mutableListOf<Pair<DateRange, Boolean>>()

        override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
            val context = currentCoroutineContext()
            if (context[CacheOnlyRequest] == null && "weight/block/$block" !in fake.cached) {
                fetched += block to (context[QuietRequest] != null)
                blockGate?.await()
                blockError?.let { throw it }
            }
            return fake.weighInBlock(block, refresh)
        }
    }

    private fun weighIn(day: String, kg: Double) = WeightEntry(
        calendarDate = day,
        date = LocalDate.parse(day).atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1_000,
    )

    private fun viewModel(
        repo: GarminRepository,
        showWeight: Flow<Boolean> = flowOf(true),
        date: LocalDate = today,
    ) = TodayViewModel(
        repo,
        FakeOutings(),
        initialDate = date,
        clock = FakeClock({ today }),
        compute = dispatcher,
        showWeight = showWeight,
    )

    private val TodayViewModel.weight: Section<WeightModel>
        get() = state.value.content.data!!.weight

    private fun Repo.blockRequests(): List<String> =
        fake.network.filter { it.startsWith("weight/block/") }

    /** The last weigh-in is eleven months old, far past what the day's request reaches. */
    @Test
    fun aWeighInElevenMonthsOldShowsOnToday() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2026-01-10", 82.4))
        val vm = viewModel(repo)
        advanceUntilIdle()
        val card = (vm.weight as Section.Shown).value
        assertEquals(LocalDate.parse("2026-01-10"), card.date)
        assertEquals(82.4, card.kg, 1e-9)
        assertTrue(card.earlier)
        assertTrue(card.outOfDate)
        // Newest block first, stopping at the block that holds it: two requests, quiet reads.
        val blocks = WeighInSearch.blocks(
            WeighInSearch.endBefore(today),
            WeighInSearch.lookBackStart(today),
            today,
        )
        assertEquals(blocks.take(2), repo.fetched.map { it.first })
        assertTrue(repo.fetched.all { it.second })
    }

    @Test
    fun theDayNeverWaitsForTheSearch() = runTest(dispatcher) {
        val repo = Repo().apply { blockGate = CompletableDeferred() }
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        // The day is loaded and its refresh indicator is off; only the Weight card is not there.
        val content = vm.state.value.content
        assertNotNull(content.data)
        assertFalse(content.isLoading)
        assertFalse(content.isRefreshing)
        assertEquals(Section.Hidden, vm.weight)
        repo.blockGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(LocalDate.parse("2025-06-01"), (vm.weight as Section.Shown).value.date)
    }

    @Test
    fun aDaySeenBeforeShowsTheFoundWeighInAtOnce() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        viewModel(repo)
        advanceUntilIdle()
        val asked = repo.fake.network.size
        val again = viewModel(repo)
        // From the cache before the swipe debounce, without a request.
        runCurrent()
        assertTrue(again.weight is Section.Shown)
        assertEquals(asked, repo.fake.network.size)
    }

    @Test
    fun aSwipeBackReadsTheSameBlocksFromTheCache() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        val searched = repo.blockRequests()
        vm.showDate(today.minusDays(40))
        advanceUntilIdle()
        assertTrue(vm.weight is Section.Shown)
        assertEquals(searched, repo.blockRequests())
    }

    @Test
    fun theWeightDetailFindsTodaysSearchInTheCache() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        viewModel(repo)
        advanceUntilIdle()
        val searched = repo.blockRequests()
        assertTrue(searched.isNotEmpty())
        // Today's Weight card opens the detail at 30D on the shown day.
        val detail = MetricDetailViewModel(
            DetailMetric.Weight,
            today,
            DetailRange.D30,
            repo,
            clock = FakeClock({ today }),
        )
        advanceUntilIdle()
        val hero = MetricDetailMath.heroWeighIn(detail.state.value.weighIns, today)
        assertEquals(LocalDate.parse("2025-06-01"), hero?.date)
        assertEquals(searched, repo.blockRequests())
    }

    @Test
    fun todayFindsTheWeightDetailsSearchInTheCache() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        MetricDetailViewModel(
            DetailMetric.Weight,
            today,
            DetailRange.D30,
            repo,
            clock = FakeClock({ today }),
        )
        advanceUntilIdle()
        val searched = repo.blockRequests()
        assertTrue(searched.isNotEmpty())
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(LocalDate.parse("2025-06-01"), (vm.weight as Section.Shown).value.date)
        assertEquals(searched, repo.blockRequests())
    }

    @Test
    fun withShowWeightOffNothingIsSearched() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val showWeight = MutableStateFlow(false)
        val vm = viewModel(repo, showWeight)
        advanceUntilIdle()
        assertTrue(repo.blockRequests().isEmpty())

        // Turned on: the shown day's card searches.
        showWeight.value = true
        advanceUntilIdle()
        assertTrue(vm.weight is Section.Shown)
        assertTrue(repo.blockRequests().isNotEmpty())
    }

    @Test
    fun aRateLimitFailsTheSearchAtOnceAndRetryRunsItAgain() = runTest(dispatcher) {
        val rateLimited = GarminException.RateLimited(60)
        val repo = Repo().apply { blockError = rateLimited }
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        // Never "no weigh-in": the card offers Retry, and the search stopped at its first block.
        assertEquals(Section.Failed(rateLimited), vm.weight)
        assertEquals(1, repo.fetched.size)
        assertTrue(repo.fetched.single().second)

        repo.blockError = null
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.weight is Section.Shown)
    }

    @Test
    fun anAnswerIsKeptAndNotAskedAgain() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        val shown = vm.weight
        val asked = repo.fetched.size
        repo.blockError = GarminException.RateLimited(60)
        repo.fake.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(shown, vm.weight)
        assertEquals(asked, repo.fetched.size)
    }

    @Test
    fun aWeighInTheDaysRequestNamesNeedsNoSearch() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weightPrevious = weighIn("2026-11-02", 81.0)
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(LocalDate.parse("2026-11-02"), (vm.weight as Section.Shown).value.date)
        assertTrue(repo.blockRequests().isEmpty())
    }
}
