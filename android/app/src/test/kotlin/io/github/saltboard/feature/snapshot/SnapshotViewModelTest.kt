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
 * The Snapshot tab's loading (docs/ux-snapshot-tab.md §1.5, #46): the cached first paint shows at
 * once while Garmin answers, and a failed weight request is "Couldn't load", not "never weighed".
 * Fake repository, synthetic weigh-ins, no network.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Weight calls that go to "Garmin" wait for [gate]; cache-only peeks answer at once. */
    private class GatedRepo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun weightHistory(range: DateRange, refresh: Boolean): WeightHistory {
            if (currentCoroutineContext()[CacheOnlyRequest] == null) gate?.await()
            return fake.weightHistory(range, refresh)
        }
    }

    private fun weighIn(day: String, kg: Double) = WeightEntry(
        calendarDate = day,
        date = LocalDate.parse(day).atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1000,
    )

    private fun TestScope.viewModel(repo: GarminRepository) = SnapshotViewModel(
        snapshots = SnapshotRepository(repo) { today },
        windowFlow = flowOf(SnapshotWindow.MONTHS),
        showWeight = flowOf(true),
        saveWindow = {},
        clock = { today },
        compute = dispatcher,
    )

    @Test
    fun theCachedFirstPaintShowsWhileGarminAnswers() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.fake.weightPrevious = weighIn("2026-03-03", 81.4)
        // An earlier visit cached the first paint.
        SnapshotRepository(repo) { today }.firstPaint(SnapshotWindow.MONTHS)
        repo.gate = CompletableDeferred()

        val vm = viewModel(repo)
        advanceUntilIdle()
        // Garmin has not answered: the cached cards, not a skeleton.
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
    fun nothingCachedKeepsTheSkeletonUntilGarminAnswers() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.gate = CompletableDeferred()
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.state.value.isLoading)
        assertNull(vm.state.value.model)
        // The skeleton has a Weight card: the setting is known before the model.
        assertTrue(vm.state.value.showWeight)
        repo.gate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.state.value.isLoading)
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
        assertNotNull(state.error)
        vm.finish()
    }
}
