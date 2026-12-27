// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import io.github.saltboard.testing.missIfCacheOnly
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * VO2max over all years (docs/ux-fitness-metrics.md section 3): "Show earlier" reads one more year
 * newest first, stops at the first failure and keeps what arrived; the depth is remembered and
 * comes back from the cache without a request; a break does not end the search. Synthetic data
 * only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Vo2EarlierYearsTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-05")
    private val usualStart = Vo2Blocks.usualStart(today)

    /** Answers from [cached] blocks, else from "Garmin": the call is recorded and then cached. */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var days: List<LocalDate> = emptyList()
        val cached = mutableSetOf<DateRange>()
        val network = mutableListOf<DateRange>()

        /** The request with this 1-based number fails with [error]. */
        var failingCall: Int? = null
        var error: GarminException = GarminException.RateLimited(30)

        /** Blocks that fail with [error] whenever they are asked. */
        var refuse: (DateRange) -> Boolean = { false }

        /** Runs while a request is in flight. */
        var onRequest: () -> Unit = {}

        override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> {
            if (range !in cached) {
                missIfCacheOnly()
                network += range
                onRequest()
                if (network.size == failingCall || refuse(range)) throw error
                cached += range
            }
            return days.filter { it in range }.map {
                MaxMetDay(MaxMetValue("$it", vo2MaxPreciseValue = 42.3, vo2MaxValue = 42.0))
            }
        }
    }

    private class Depth(var day: LocalDate? = null) : Vo2HistoryDepth {
        override suspend fun oldestRead() = day

        override fun session() = 0L

        override suspend fun remember(day: LocalDate, session: Long) {
            this.day = day
        }

        override suspend fun wipe() {
            day = null
        }
    }

    private fun viewModel(
        repo: Repo,
        depth: Vo2HistoryDepth?,
        range: DetailRange = DetailRange.All,
    ) = MetricDetailViewModel(
        DetailMetric.Vo2Max,
        today,
        range,
        repo,
        clock = FakeClock({ today }),
        vo2Depth = depth,
    )

    /** Estimates in the usual history and, by default, one half a year before it. */
    private fun repo(vararg extra: LocalDate = arrayOf(usualStart.minusDays(180))) = Repo().apply {
        days = listOf(usualStart.plusDays(100), today.minusDays(3)) + extra
    }

    @Test
    fun showEarlierReadsThirteenBlocksNewestFirstAndRemembersThem() = runTest(dispatcher) {
        val repo = repo()
        val depth = Depth()
        val vm = viewModel(repo, depth)
        advanceUntilIdle()
        assertEquals(usualStart, repo.network.minOf { it.start })
        assertNull(depth.day)
        repo.network.clear()

        vm.showEarlierVo2()
        advanceUntilIdle()
        val expected = (1L..13L).map {
            DateRange(usualStart.minusDays(28 * it), usualStart.minusDays(28 * it - 27))
        }
        assertEquals(expected, repo.network)
        assertEquals(expected.last().start, depth.day)
        val state = vm.state.value
        assertEquals(Vo2Earlier(readFrom = expected.last().start), state.vo2Earlier)
        assertTrue(usualStart.minusDays(180) in state.history.primary)
        assertEquals(expected.last().start, Vo2History.window(state).start)
        assertTrue(Vo2History.canSearchEarlier(state))
    }

    @Test
    fun aRateLimitStopsAtOnceKeepsWhatArrivedAndTheNextTapGoesOn() = runTest(dispatcher) {
        val repo = repo(usualStart.minusDays(40))
        val depth = Depth()
        val vm = viewModel(repo, depth)
        advanceUntilIdle()
        repo.network.clear()
        repo.failingCall = 3

        vm.showEarlierVo2()
        advanceUntilIdle()
        // The third block was refused: no further request.
        assertEquals(3, repo.network.size)
        val stopped = vm.state.value
        assertEquals(usualStart.minusDays(56), stopped.vo2Earlier.readFrom)
        assertEquals(usualStart.minusDays(56), depth.day)
        assertTrue(stopped.vo2Earlier.error is GarminException.RateLimited)
        assertFalse(stopped.vo2Earlier.loading)
        assertTrue(usualStart.minusDays(40) in stopped.history.primary)

        val refused = repo.network.last()
        repo.failingCall = null
        repo.network.clear()
        vm.showEarlierVo2()
        advanceUntilIdle()
        assertEquals(refused, repo.network.first())
        assertEquals(13, repo.network.size)
        assertNull(vm.state.value.vo2Earlier.error)
    }

    @Test
    fun offlineNothingChangesButTheMessage() = runTest(dispatcher) {
        val repo = repo()
        val depth = Depth()
        val vm = viewModel(repo, depth)
        advanceUntilIdle()
        val before = vm.state.value
        repo.network.clear()
        repo.failingCall = 1
        repo.error = GarminException.Network(IOException("offline"))

        vm.showEarlierVo2()
        advanceUntilIdle()
        assertEquals(1, repo.network.size)
        val after = vm.state.value
        assertTrue(after.vo2Earlier.error is GarminException.Network)
        assertEquals(before.history, after.history)
        assertEquals(Vo2History.window(before), Vo2History.window(after))
        assertNull(depth.day)
    }

    @Test
    fun theRememberedDepthComesBackFromTheCacheWithoutARequest() = runTest(dispatcher) {
        val repo = repo()
        val depth = Depth()
        viewModel(repo, depth).showEarlierVo2()
        advanceUntilIdle()
        repo.network.clear()

        val reopened = viewModel(repo, depth, DetailRange.D90)
        advanceUntilIdle()
        // Only All shows the earlier years.
        assertNull(reopened.state.value.vo2Earlier.readFrom)
        reopened.setRange(DetailRange.All)
        advanceUntilIdle()
        assertEquals(depth.day, reopened.state.value.vo2Earlier.readFrom)
        assertTrue(usualStart.minusDays(180) in reopened.state.value.history.primary)
        assertEquals(emptyList<DateRange>(), repo.network)
    }

    @Test
    fun aBlockThatLeftTheCacheEndsTheRestoreAndIsNotRequested() = runTest(dispatcher) {
        val repo = repo()
        val depth = Depth()
        viewModel(repo, depth).showEarlierVo2()
        advanceUntilIdle()
        repo.network.clear()
        repo.cached.removeAll { it.endInclusive.isBefore(usualStart.minusDays(56)) }

        val reopened = viewModel(repo, depth)
        advanceUntilIdle()
        assertEquals(usualStart.minusDays(56), reopened.state.value.vo2Earlier.readFrom)
        assertEquals(emptyList<DateRange>(), repo.network)
    }

    @Test
    fun aBreakOfMoreThanAYearDoesNotEndTheSearch() = runTest(dispatcher) {
        val beforeTheBreak = usualStart.minusDays(500)
        val repo = repo(beforeTheBreak)
        val vm = viewModel(repo, Depth())
        advanceUntilIdle()
        assertNull(Vo2History.searchedFrom(vm.state.value))

        vm.showEarlierVo2()
        advanceUntilIdle()
        val empty = vm.state.value
        assertEquals(usualStart.minusDays(364), Vo2History.searchedFrom(empty))
        assertTrue(Vo2History.canSearchEarlier(empty))
        // The chart starts with the year of the first estimate, not with the empty one.
        val first = usualStart.plusDays(100)
        assertEquals(DateRange(first.withDayOfYear(1), today), Vo2History.window(empty))

        repo.network.clear()
        vm.showEarlierVo2()
        advanceUntilIdle()
        assertEquals(13, repo.network.size)
        val found = vm.state.value
        assertTrue(beforeTheBreak in found.history.primary)
        assertNull(Vo2History.searchedFrom(found))
        assertEquals(usualStart.minusDays(728), Vo2History.window(found).start)
    }

    @Test
    fun theSearchEndsWithTheYear2012AndReadsEveryBlockOnce() = runTest(dispatcher) {
        val repo = repo(*emptyArray<LocalDate>())
        val vm = viewModel(repo, Depth())
        advanceUntilIdle()
        var taps = 0
        while (Vo2History.canSearchEarlier(vm.state.value) && taps < 20) {
            val before = repo.network.size
            vm.showEarlierVo2()
            advanceUntilIdle()
            assertTrue(repo.network.size - before in 1..13)
            taps++
        }
        assertFalse(Vo2History.canSearchEarlier(vm.state.value))
        assertTrue(Vo2Blocks.OLDEST in repo.network.last())
        assertEquals(repo.network.toSet().size, repo.network.size)
        assertEquals(emptyList<DateRange>(), Vo2History.nextBlocks(vm.state.value))
    }

    @Test
    fun aPartlyReadEmptyYearSaysNothingYet() = runTest(dispatcher) {
        val repo = repo(*emptyArray<LocalDate>())
        val vm = viewModel(repo, Depth())
        advanceUntilIdle()
        repo.failingCall = repo.network.size + 3
        vm.showEarlierVo2()
        advanceUntilIdle()
        assertNull(Vo2History.searchedFrom(vm.state.value))
        assertTrue(Vo2History.canSearchEarlier(vm.state.value))
    }

    @Test
    fun nothingIsRequestedWhileTheScreenIsHidden() = runTest(dispatcher) {
        val repo = repo()
        val vm = viewModel(repo, Depth())
        advanceUntilIdle()
        repo.network.clear()
        repo.onRequest = { if (repo.network.size == 2) vm.onHidden() }
        vm.showEarlierVo2()
        advanceUntilIdle()
        // The request in flight ends, no further one starts.
        assertEquals(2, repo.network.size)
        assertTrue(vm.state.value.vo2Earlier.loading)

        vm.onVisible()
        advanceUntilIdle()
        assertEquals(13, repo.network.size)
        assertFalse(vm.state.value.vo2Earlier.loading)
    }

    @Test
    fun aBlockLeftOutByADayChangeIsReadFirst() {
        val from = usualStart.minusDays(364)
        val hole = usualStart.minusDays(56)
        val state = MetricDetailUiState(
            metric = DetailMetric.Vo2Max,
            date = today,
            today = today,
            range = DetailRange.All,
            vo2Earlier = Vo2Earlier(readFrom = from),
            readBlocks = Vo2Blocks.between(from, usualStart).map { it.start }.toSet() - hole,
        )
        val next = Vo2History.nextBlocks(state)
        assertEquals(hole, next.first().start)
        assertEquals(from.minusDays(28), next[1].start)
        assertEquals(13, next.size)
    }

    @Test
    fun aYearWithARefusedBlockHasNoMedian() = runTest(dispatcher) {
        val repo = Repo()
        repo.days = (0L..35L).map { LocalDate.parse("2024-01-10").plusMonths(it) }
        val refused = LocalDate.parse("2025-06-10")
        repo.refuse = { refused in it }
        val vm = viewModel(repo, Depth())
        advanceUntilIdle()
        assertEquals(listOf(2024, 2026), Vo2History.yearMedians(vm.state.value).map { it.year })

        repo.refuse = { false }
        vm.retry()
        advanceUntilIdle()
        val years = Vo2History.yearMedians(vm.state.value).map { it.year }
        assertEquals(listOf(2024, 2025, 2026), years)
    }

    @Test
    fun aSportThatIsOverHasNoSwitchButStaysReachableOnAllYears() {
        val state = MetricDetailUiState(
            metric = DetailMetric.Vo2Max,
            date = today,
            today = today,
            range = DetailRange.D90,
            history = HistoryData(
                primary = mapOf(today.minusDays(3) to 42.3),
                secondary = mapOf(today.minusDays(900) to 45.0),
            ),
        )
        assertFalse(Vo2History.showsSwitch(state))
        assertNull(Vo2History.otherSport(state))
        val all = state.copy(range = DetailRange.All)
        assertEquals(Vo2Sport.Cycling, Vo2History.otherSport(all))
        assertEquals(
            Vo2Sport.Running,
            Vo2History.otherSport(all.copy(vo2Choice = Vo2Sport.Cycling)),
        )
        // Back on a short range the sport that is not over shows again.
        assertEquals(Vo2Sport.Running, state.copy(vo2Choice = Vo2Sport.Cycling).vo2Sport)
    }
}
