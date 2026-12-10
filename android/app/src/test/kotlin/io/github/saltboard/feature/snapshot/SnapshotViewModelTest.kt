// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.SnapshotRepository
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.finish
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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
 * The Snapshot tab's loading (docs/ux-snapshot-tab.md §1.5, #46): the Weight card loads on its
 * own, cache first, and its backwards search never holds up the other cards; a failed weight
 * request is "Couldn't load", not "no weigh-ins". Fake repository, synthetic weigh-ins, no network.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * Weight calls that go to "Garmin" wait for [gate], the search's blocks for [searchGate];
     * cache-only peeks answer at once. Every other call answers at once.
     */
    private class GatedRepo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var gate: CompletableDeferred<Unit>? = null
        var searchGate: CompletableDeferred<Unit>? = null

        private suspend fun network() = currentCoroutineContext()[CacheOnlyRequest] == null

        override suspend fun weightHistory(range: DateRange, refresh: Boolean): WeightHistory {
            if (network()) gate?.await()
            return fake.weightHistory(range, refresh)
        }

        override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
            if (network()) searchGate?.await()
            return fake.weighInBlock(block, refresh)
        }
    }

    private fun weighIn(day: String, kg: Double) = WeightEntry(
        calendarDate = day,
        date = LocalDate.parse(day).atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1000,
    )

    private fun TestScope.viewModel(
        repo: GarminRepository,
        showWeight: Flow<Boolean> = flowOf(true),
    ) = SnapshotViewModel(
        snapshots = SnapshotRepository(repo) { today },
        windowFlow = flowOf(SnapshotWindow.MONTHS),
        showWeight = showWeight,
        saveWindow = {},
        clock = { today },
        compute = dispatcher,
    )

    @Test
    fun theCachedWeightCardShowsWhileGarminAnswers() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.fake.weightPrevious = weighIn("2026-03-03", 81.4)
        // An earlier visit cached the first paint and the Weight card.
        SnapshotRepository(repo) { today }.firstPaint(SnapshotWindow.MONTHS)
        SnapshotRepository(repo) { today }.weight(SnapshotWindow.MONTHS)
        repo.gate = CompletableDeferred()

        val vm = viewModel(repo)
        advanceUntilIdle()
        // Garmin has not answered the weight: the cached cards, not a skeleton.
        val cached = vm.state.value
        assertFalse(cached.isLoading)
        assertEquals(WeightState.OutOfDate, cached.model!!.weight!!.state)

        repo.fake.weights = listOf(weighIn("2026-12-04", 80.2))
        repo.gate!!.complete(Unit)
        advanceUntilIdle()
        val fresh = vm.state.value.model!!.weight!!
        assertEquals(WeighIn(LocalDate.parse("2026-12-04"), 80.2), fresh.latest)
        assertFalse(fresh.outOfDate)
        vm.finish()
    }

    @Test
    fun theWeighInSearchNeverHoldsUpTheOtherCards() = runTest(dispatcher) {
        // Nothing cached, no weigh-in in the loaded days: the search runs, slowly.
        val repo = GatedRepo()
        repo.searchGate = CompletableDeferred()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val waiting = vm.state.value
        assertFalse(waiting.isLoading)
        assertNotNull(waiting.model!!.fitness)
        assertEquals(WeightState.Loading, waiting.model!!.weight!!.state)
        // The search finds a weigh-in from last year.
        val old = weighIn("2025-06-10", 79.0)
        repo.fake.weights = listOf(old)
        repo.searchGate!!.complete(Unit)
        advanceUntilIdle()
        val card = vm.state.value.model!!.weight!!
        assertEquals(WeighIn(LocalDate.parse("2025-06-10"), 79.0), card.latest)
        assertEquals(WeightState.OutOfDate, card.state)
        vm.finish()
    }

    @Test
    fun aWeightRequestThatNeverAnswersHoldsOnlyTheWeightCard() = runTest(dispatcher) {
        // Nothing cached and the weigh-ins never answer: the other cards are drawn anyway.
        val repo = GatedRepo()
        repo.gate = CompletableDeferred()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val state = vm.state.value
        assertFalse(state.isLoading)
        assertNotNull(state.model!!.fitness)
        assertEquals(WeightState.Loading, state.model!!.weight!!.state)
        vm.finish()
    }

    @Test
    fun noWeightRequestWhileShowWeightIsOff() = runTest(dispatcher) {
        val fake = FakeGarminRepository()
        val show = MutableStateFlow(false)
        val vm = viewModel(fake, show)
        advanceUntilIdle()
        assertNull(vm.state.value.model!!.weight)
        assertTrue(fake.network.none { it.startsWith("weight/") })
        // Turned on: the Weight card loads now.
        show.value = true
        advanceUntilIdle()
        assertTrue(fake.network.any { it.startsWith("weight/") })
        assertEquals(WeightState.None, vm.state.value.model!!.weight!!.state)
        vm.finish()
    }

    @Test
    fun noWeighInInTheLookBackIsNone() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository())
        advanceUntilIdle()
        assertEquals(WeightState.None, vm.state.value.model!!.weight!!.state)
        vm.finish()
    }

    @Test
    fun aFailedWeightRequestIsCouldNotLoadNotNeverWeighed() = runTest(dispatcher) {
        val fake = FakeGarminRepository()
        fake.weightError = GarminException.Network(IOException("offline"))
        val vm = viewModel(fake)
        advanceUntilIdle()
        val state = vm.state.value
        val card = state.model!!.weight!!
        assertEquals(WeightState.Failed, card.state)
        assertNull(card.latest)
        assertFalse(card.hint)
        // The other cards are drawn: only the Weight card says it could not load.
        assertFalse(state.isLoading)
        vm.finish()
    }
}
