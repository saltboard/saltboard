// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.QuietRequest
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.WeighInSearch
import io.github.saltboard.feature.me.FixedDepth
import io.github.saltboard.feature.me.MePast
import io.github.saltboard.feature.me.MeViewModel
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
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
 * The Trends Weight card of a period without weigh-ins (#143): the latest weigh-in before
 * it, from Today's and the Weight detail's backwards search (the same blocks and cache keys), in
 * its own job, never with "Show weight" off. Virtual time, fake repository, synthetic weigh-ins.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsWeighInSearchTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-03")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * Search blocks that are not cached wait for [blockGate] when it is set; those that go to
     * Garmin are logged in [fetched] (with whether each was a quiet read) and throw [blockError].
     */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var blockGate: CompletableDeferred<Unit>? = null
        var blockError: GarminException? = null
        val fetched = mutableListOf<Pair<DateRange, Boolean>>()

        override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
            if ("weight/block/$block" !in fake.cached) {
                blockGate?.await()
                val context = currentCoroutineContext()
                if (context[CacheOnlyRequest] == null) {
                    fetched += block to (context[QuietRequest] != null)
                    blockError?.let { throw it }
                }
            }
            return fake.weighInBlock(block, refresh)
        }
    }

    private fun weighIn(day: String, kg: Double, fat: Double? = null) = WeightEntry(
        calendarDate = day,
        date = LocalDate.parse(day).atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1_000,
        bodyFat = fat,
    )

    private fun viewModel(
        repo: GarminRepository,
        period: TrendsPeriod = TrendsPeriod.Week,
        showWeight: Flow<Boolean> = flowOf(true),
    ) = TrendsViewModel(
        period,
        repo,
        clock = FakeClock({ today }),
        compute = dispatcher,
        showWeight = showWeight,
    )

    private val TrendsViewModel.summary: TrendsSummary
        get() = state.value.content.data!!

    private fun Repo.blockRequests(): List<String> =
        fake.network.filter { it.startsWith("weight/block/") }

    @Test
    fun aWeekWithoutWeighInsShowsAWeighInMonthsOld() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2026-03-10", 82.4, fat = 22.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        val card = vm.summary.earlierWeighIn!!
        assertNull(vm.summary.weight)
        assertEquals(LocalDate.parse("2026-03-10"), card.date)
        assertEquals(82.4, card.kg, 1e-9)
        assertEquals(22.0, card.bodyFat!!, 1e-9)
        assertTrue(card.outOfDate)
        // The search of the week's first day: the shared blocks, newest first, stopping at the
        // block that holds the weigh-in.
        val week = DateRange.isoWeek(today)
        val blocks = WeighInSearch.blocks(
            WeighInSearch.endBefore(week.start),
            WeighInSearch.lookBackStart(week.start),
            today,
        )
        assertEquals(
            blocks.take(2).map { "weight/block/$it" },
            repo.blockRequests().distinct(),
        )
    }

    @Test
    fun thePeriodNeverWaitsForTheSearch() = runTest(dispatcher) {
        val repo = Repo().apply { blockGate = CompletableDeferred() }
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        val content = vm.state.value.content
        assertNotNull(content.data)
        assertFalse(content.isRefreshing)
        assertNull(vm.summary.earlierWeighIn)
        repo.blockGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(LocalDate.parse("2025-06-01"), vm.summary.earlierWeighIn?.date)
    }

    @Test
    fun theSearchOfMeFillsTheCacheForTheMonth() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        // Today and the month's first day share their 28-day bucket: the same search.
        MeViewModel(
            repo,
            MePast(FixedDepth(), activities = { null }),
            clock = FakeClock({ today }),
            prefetcher = null,
            compute = dispatcher,
            showWeight = flowOf(true),
        )
        advanceUntilIdle()
        val searched = repo.blockRequests()
        assertTrue(searched.isNotEmpty())
        val month = viewModel(repo, TrendsPeriod.Month)
        advanceUntilIdle()
        assertEquals(LocalDate.parse("2025-06-01"), month.summary.earlierWeighIn?.date)
        assertEquals(searched, repo.blockRequests())
    }

    @Test
    fun withShowWeightOffNothingIsSearched() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val showWeight = MutableStateFlow(false)
        val vm = viewModel(repo, showWeight = showWeight)
        advanceUntilIdle()
        assertTrue(repo.blockRequests().isEmpty())
        assertNull(vm.summary.earlierWeighIn)

        showWeight.value = true
        advanceUntilIdle()
        assertNotNull(vm.summary.earlierWeighIn)
        assertTrue(repo.blockRequests().isNotEmpty())
    }

    @Test
    fun aWeighInGarminNamesBeforeThePeriodNeedsNoSearch() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weightPrevious = weighIn("2026-11-10", 81.0)
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(LocalDate.parse("2026-11-10"), vm.summary.earlierWeighIn?.date)
        assertFalse(vm.summary.earlierWeighIn!!.outOfDate)
        assertTrue(repo.blockRequests().isEmpty())
    }

    @Test
    fun aWeekWithWeighInsKeepsItsOwnCardAndSearchesNothing() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2026-11-30", 80.0), weighIn("2025-06-01", 82.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(80.0, vm.summary.weight!!.latestKg, 1e-9)
        assertNull(vm.summary.earlierWeighIn)
        assertTrue(repo.blockRequests().isEmpty())
    }

    @Test
    fun aRateLimitHidesTheCardAndTheNextAutomaticRefreshSearchesAgain() = runTest(dispatcher) {
        val repo = Repo().apply { blockError = GarminException.RateLimited(60) }
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        // A quiet read stops the search at its first block; the page is loaded, the card hidden.
        assertNull(vm.summary.earlierWeighIn)
        assertFalse(vm.state.value.content.isRefreshing)
        assertEquals(1, repo.fetched.size)
        assertTrue(repo.fetched.single().second)

        repo.blockError = null
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(LocalDate.parse("2025-06-01"), vm.summary.earlierWeighIn?.date)
    }

    @Test
    fun anAnswerIsKeptAndNotAskedAgain() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(weighIn("2025-06-01", 80.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        val shown = vm.summary.earlierWeighIn
        assertNotNull(shown)
        val asked = repo.fetched.size
        repo.blockError = GarminException.RateLimited(60)
        repo.fake.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(shown, vm.summary.earlierWeighIn)
        assertEquals(asked, repo.fetched.size)
    }
}
