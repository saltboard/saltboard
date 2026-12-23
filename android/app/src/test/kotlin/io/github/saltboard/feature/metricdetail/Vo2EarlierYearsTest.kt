// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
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
import org.junit.Test

/**
 * VO2max over all years (docs/ux-fitness-metrics.md section 3): "Show earlier" reads one more year
 * newest first, stops at the first failure and keeps what arrived; the depth is remembered and
 * comes back from the cache without a request. Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Vo2EarlierYearsTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")
    private val usualStart = Vo2History.usualStart(today, today)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Answers from [cached] blocks, else from "Garmin": the call is recorded and then cached. */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var days: List<LocalDate> = emptyList()
        val cached = mutableSetOf<DateRange>()
        val network = mutableListOf<DateRange>()

        /** The request with this 1-based number fails with [error]. */
        var failingCall: Int? = null
        var error: GarminException = GarminException.RateLimited(30)

        override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> {
            if (range !in cached) {
                missIfCacheOnly()
                network += range
                if (network.size == failingCall) throw error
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
        assertFalse(Vo2History.nothingEarlier(state))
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
    fun aYearWithoutAnEstimateEndsTheSearch() = runTest(dispatcher) {
        val repo = repo(*emptyArray<LocalDate>())
        val vm = viewModel(repo, Depth())
        advanceUntilIdle()
        assertFalse(Vo2History.nothingEarlier(vm.state.value))

        vm.showEarlierVo2()
        advanceUntilIdle()
        val state = vm.state.value
        assertTrue(Vo2History.nothingEarlier(state))
        // The chart starts with the year of the first estimate, not with the empty one.
        val first = usualStart.plusDays(100)
        assertEquals(DateRange(first.withDayOfYear(1), today), Vo2History.window(state))
    }

    @Test
    fun aPartlyReadEmptyYearDoesNotEndTheSearch() = runTest(dispatcher) {
        val repo = repo(*emptyArray<LocalDate>())
        val vm = viewModel(repo, Depth())
        advanceUntilIdle()
        repo.failingCall = repo.network.size + 13
        vm.showEarlierVo2()
        advanceUntilIdle()
        assertFalse(Vo2History.nothingEarlier(vm.state.value))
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
