// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Step
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import io.github.saltboard.testing.missIfCacheOnly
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The VO2max detail's search for the hero's last integer change (docs/ux-fitness-metrics.md
 * section 3): older 28-day blocks, newest first, only until a change is found or 12 months are
 * covered, and never past a 429. Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Vo2ChangeSearchTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-05")

    /** Answers each VO2max call with the [maxMet] days of its range and records the call. */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var maxMet: List<MaxMetDay> = emptyList()
        val calls = mutableListOf<DateRange>()

        /** Calls of a range starting before this date fail with a 429. */
        var limitedBefore: LocalDate? = null

        override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> {
            missIfCacheOnly()
            calls += range
            val limited = limitedBefore?.let { range.start.isBefore(it) } == true
            if (limited) throw GarminException.RateLimited(30)
            return maxMet.filter {
                LocalDate.parse((it.generic ?: it.cycling)!!.calendarDate) in range
            }
        }
    }

    private fun vo2(date: String, precise: Double, value: Double) = MaxMetDay(
        generic = MaxMetValue(
            calendarDate = date,
            vo2MaxPreciseValue = precise,
            vo2MaxValue = value,
        ),
    )

    private fun viewModel(repo: Repo) = MetricDetailViewModel(
        DetailMetric.Vo2Max,
        today,
        DetailRange.D30,
        repo,
        clock = FakeClock({ today }),
    )

    private fun ride(date: String, precise: Double, value: Double) = MaxMetDay(
        cycling = MaxMetValue(
            calendarDate = date,
            vo2MaxPreciseValue = precise,
            vo2MaxValue = value,
        ),
    )

    private fun MetricDetailViewModel.status(sport: Vo2Sport = Vo2Sport.Running) =
        FitnessMath.vo2Status(
            MetricDetailMath.vo2Estimates(state.value.history, sport),
            state.value.date,
        )

    @Test
    fun readsOlderBlocksOnlyUntilTheLastChange() = runTest(dispatcher) {
        val repo = Repo()
        repo.maxMet = listOf(
            vo2("2026-06-10", 41.2, 41.0),
            vo2("2026-07-15", 41.6, 42.0),
            vo2("2026-11-20", 42.1, 42.0),
            vo2("2026-12-01", 42.3, 42.0),
        )
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(Vo2Step(41, 42, LocalDate.parse("2026-07-15")), vm.status()!!.step)
        // The search ends with the block that holds 10 Jun: nothing older is asked.
        val june = LocalDate.parse("2026-06-10")
        assertEquals(1, repo.calls.count { june in it })
        assertTrue(repo.calls.none { it.endInclusive.isBefore(june) })
        assertEquals(repo.calls.size, repo.calls.toSet().size)
    }

    @Test
    fun withoutAChangeItLooksBackTwelveMonths() = runTest(dispatcher) {
        val repo = Repo()
        repo.maxMet = listOf(vo2("2026-02-01", 42.0, 42.0), vo2("2026-12-01", 42.3, 42.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        val limit = today.minusDays(FitnessMath.LAST_CHANGE_DAYS.toLong())
        val oldest = repo.calls.minOf { it.start }
        assertTrue(limit in DateRange(oldest, oldest.plusDays(27)))
        val status = vm.status()!!
        assertNull(status.step)
        assertEquals(LocalDate.parse("2026-02-01"), status.unchangedSince)
    }

    @Test
    fun theLineIsTheSameOnEveryRange() = runTest(dispatcher) {
        val repo = Repo()
        // A change two years ago, none within the last 12 months.
        repo.maxMet = listOf(
            vo2("2024-11-01", 41.0, 41.0),
            vo2("2024-12-01", 42.0, 42.0),
            vo2("2026-03-01", 42.1, 42.0),
            vo2("2026-12-01", 42.3, 42.0),
        )
        val vm = viewModel(repo)
        advanceUntilIdle()
        val short = vm.status()
        assertNull(short!!.step)
        assertEquals(LocalDate.parse("2026-03-01"), short.unchangedSince)
        vm.setRange(DetailRange.All)
        advanceUntilIdle()
        assertEquals(short, vm.status())
        vm.setRange(DetailRange.D30)
        advanceUntilIdle()
        assertEquals(short, vm.status())
    }

    @Test
    fun theSearchFollowsTheShownSport() = runTest(dispatcher) {
        val repo = Repo()
        repo.maxMet = listOf(
            ride("2026-03-01", 50.4, 50.0),
            ride("2026-11-25", 51.2, 51.0),
            vo2("2026-11-20", 41.6, 41.0),
            vo2("2026-12-01", 42.3, 42.0),
        )
        val vm = viewModel(repo)
        advanceUntilIdle()
        // Running has its change in the range: no older block is read for the cycling one.
        val rangeCalls = repo.calls.size
        assertEquals(Vo2Step(41, 42, LocalDate.parse("2026-12-01")), vm.status()!!.step)
        vm.setVo2Sport(Vo2Sport.Cycling)
        advanceUntilIdle()
        assertTrue(repo.calls.size > rangeCalls)
        val cycling = vm.status(Vo2Sport.Cycling)!!
        assertEquals(Vo2Step(50, 51, LocalDate.parse("2026-11-25")), cycling.step)
    }

    @Test
    fun theComparedDaysAreReadEvenWhenTheChangeIsKnown() = runTest(dispatcher) {
        val repo = Repo()
        repo.maxMet = listOf(
            vo2("2026-06-10", 41.0, 41.0),
            vo2("2026-11-20", 41.6, 41.0),
            vo2("2026-12-01", 42.3, 42.0),
        )
        val vm = viewModel(repo)
        advanceUntilIdle()
        // The change is in the range, but its medians compare the 90 days with the 90 before.
        assertTrue(LocalDate.parse("2026-06-10") in vm.state.value.history.primary)
        val compared = today.minusDays(179)
        assertEquals(1, repo.calls.count { compared in it })
        assertTrue(repo.calls.none { it.endInclusive.isBefore(compared) })
    }

    @Test
    fun whoOnlyRidesSeesCycling() = runTest(dispatcher) {
        val repo = Repo()
        repo.maxMet = listOf(ride("2026-11-20", 50.4, 50.0), ride("2026-11-25", 51.2, 51.0))
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(Vo2Sport.Cycling, vm.state.value.vo2Sport)
        // Whether running is over is only known after 12 months without a run.
        val limit = today.minusDays(FitnessMath.LAST_CHANGE_DAYS.toLong())
        assertEquals(1, repo.calls.count { limit in it })
    }

    @Test
    fun aRateLimitStopsTheSearch() = runTest(dispatcher) {
        val repo = Repo()
        repo.maxMet = listOf(vo2("2026-12-01", 42.3, 42.0))
        repo.limitedBefore = today.minusDays(120)
        viewModel(repo)
        advanceUntilIdle()
        // One refused block, then no further request.
        assertEquals(1, repo.calls.count { it.start.isBefore(today.minusDays(120)) })
    }
}
