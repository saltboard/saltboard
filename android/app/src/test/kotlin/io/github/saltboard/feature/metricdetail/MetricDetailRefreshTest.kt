// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.SyncStatus
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import io.github.saltboard.testing.missIfCacheOnly
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Metric detail refresh-on-return: only the parts the cache policy calls stale are fetched again
 * (the history chunk holding today and the Day chart), failed chunks are retried, and all of it
 * happens behind the content (no loading state over it, a failure keeps what is shown).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MetricDetailRefreshTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-05")

    /**
     * Counts history and Day requests. Data ending yesterday or later is live (fetched at time 1),
     * older data is final; [stale] says whether live data is stale now.
     */
    private inner class CountingRepository(
        val fake: FakeGarminRepository = FakeGarminRepository(),
    ) : GarminRepository by fake {
        val historyCalls = mutableListOf<DateRange>()
        var dayCalls = 0
        var stale = false
        var failHistory = false
        private var live = false

        override suspend fun dailySummaries(
            range: DateRange,
            refresh: Boolean,
        ): List<DailySummaryV2> {
            missIfCacheOnly()
            historyCalls += range
            if (failHistory) throw GarminException.Network(IOException("offline"))
            live = live || !range.endInclusive.isBefore(today.minusDays(1))
            return emptyList()
        }

        override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? {
            missIfCacheOnly()
            dayCalls++
            live = live || !date.isBefore(today.minusDays(1))
            return null
        }

        override suspend fun <T> withDataAge(block: suspend () -> T): Fetched<T> {
            live = false
            val value = block()
            return Fetched(value, if (live) 1L else null)
        }

        override fun isStale(updatedAtMillis: Long?, lastDate: LocalDate): Boolean =
            updatedAtMillis != null && stale
    }

    private fun TestScope.viewModel(repo: CountingRepository, date: LocalDate = today) =
        MetricDetailViewModel(
            DetailMetric.Stress,
            date,
            DetailRange.Y1,
            repo,
            clock = FakeClock({ today }),
        )

    /** Every state from now on. */
    private fun TestScope.record(vm: MetricDetailViewModel): List<MetricDetailUiState> {
        val states = mutableListOf<MetricDetailUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }
        return states
    }

    @Test
    fun freshDataIsNotFetchedAgain() = runTest(dispatcher) {
        val repo = CountingRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val history = repo.historyCalls.size
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(history, repo.historyCalls.size)
        assertEquals(1, repo.dayCalls)
    }

    @Test
    fun onlyTheLiveChunkAndTheDayAreRefetchedQuietly() = runTest(dispatcher) {
        val repo = CountingRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue("several chunks", repo.historyCalls.size > 1)
        val before = repo.historyCalls.toList()
        val states = record(vm)
        repo.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        val again = repo.historyCalls.drop(before.size)
        assertEquals(listOf(before.first { today in it }), again)
        assertEquals(2, repo.dayCalls)
        assertTrue(states.none { it.historyLoading || it.dayLoading })
        assertTrue(states.any { it.revalidating })
        assertFalse(vm.state.value.revalidating)
    }

    /** "Offline" next to the source follows the connection, whichever screen's request met it. */
    @Test
    fun theConnectionIsTheOneOfTheLastRequestOfAnyScreen() = runTest(dispatcher) {
        val repo = CountingRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertFalse(vm.state.value.offline)
        repo.fake.syncStatus.value = SyncStatus(offline = true)
        advanceUntilIdle()
        assertTrue(vm.state.value.offline)
        repo.fake.syncStatus.value = SyncStatus()
        advanceUntilIdle()
        assertFalse(vm.state.value.offline)
    }

    @Test
    fun aSettledDayIsNeverRefetched() = runTest(dispatcher) {
        val repo = CountingRepository()
        val vm = viewModel(repo, date = LocalDate.parse("2026-06-10"))
        advanceUntilIdle()
        val history = repo.historyCalls.size
        repo.stale = true
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(history, repo.historyCalls.size)
        assertEquals(1, repo.dayCalls)
    }

    @Test
    fun failedChunksAreRetriedQuietlyOnReturn() = runTest(dispatcher) {
        val repo = CountingRepository().apply { failHistory = true }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.state.value.failedChunks > 0)
        val states = record(vm)
        repo.failHistory = false
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(0, vm.state.value.failedChunks)
        assertTrue(states.none { it.historyLoading })
    }

    @Test
    fun aFailedQuietRefreshKeepsTheChartWithoutAnError() = runTest(dispatcher) {
        val repo = CountingRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.stale = true
        repo.failHistory = true
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(0, vm.state.value.failedChunks)
        assertEquals(null, vm.state.value.error)
        // Still stale: the next return tries the live chunk again.
        val calls = repo.historyCalls.size
        repo.failHistory = false
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(calls + 1, repo.historyCalls.size)
    }
}
