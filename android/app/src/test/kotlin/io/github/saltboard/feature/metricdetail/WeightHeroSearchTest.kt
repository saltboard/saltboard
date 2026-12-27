// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The Weight hero's backwards search (docs/ux-metric-detail.md "Weight"): a weigh-in found from
 * Garmin or the cache, "No weigh-ins in the last 5 years" only when the search answered none,
 * "Couldn't load weigh-ins" when it failed with nothing cached, a Retry that runs only the search,
 * and a placeholder while it runs. Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WeightHeroSearchTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-05")

    /** Search blocks can wait for a gate or fail; every other call is the fake's. */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        /** Search blocks wait for this gate. */
        var blockGate: CompletableDeferred<Unit>? = null

        /** Thrown by a search block that is not cached (a failed request; cached ones answer). */
        var blockError: GarminException? = null

        /** Search blocks asked for, cached or not. */
        val blockCalls = mutableListOf<DateRange>()

        override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
            blockCalls += block
            blockGate?.await()
            if ("weight/block/$block" !in fake.cached) blockError?.let { throw it }
            return fake.weighInBlock(block, refresh)
        }
    }

    private fun viewModel(repo: Repo, date: LocalDate = today) = MetricDetailViewModel(
        DetailMetric.Weight,
        date,
        DetailRange.D30,
        repo,
        clock = FakeClock({ today }),
    )

    /** The Weight hero's line for the state as the screen draws it. */
    private fun MetricDetailUiState.weightLine(): WeightHeroLine = MetricDetailMath.weightHeroLine(
        MetricDetailMath.heroWeighIn(weighIns, date),
        weighInSearch,
        historyLoading,
        isToday,
    )

    private val oldWeighIn = WeightEntry(
        calendarDate = "2024-05-01",
        date = ms("2024-05-01T07:00:00Z"),
        weight = 82_000.0,
    )

    @Test
    fun weightHeroFindsAnOldWeighInAlsoFromTheCacheWhenGarminFails() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(oldWeighIn)
        val first = viewModel(repo)
        advanceUntilIdle()
        assertEquals(WeightHeroLine.WeighIn, first.state.value.weightLine())
        assertEquals(WeighInSearchState.Idle, first.state.value.weighInSearch)

        // Garmin fails now, but the search's blocks are cached: the hero still shows the weigh-in.
        repo.blockError = GarminException.Network(IOException("offline"))
        val again = viewModel(repo)
        advanceUntilIdle()
        val hero = MetricDetailMath.heroWeighIn(again.state.value.weighIns, today)!!
        assertEquals(LocalDate.parse("2024-05-01"), hero.date)
        assertEquals(WeighInSearchState.Idle, again.state.value.weighInSearch)
    }

    @Test
    fun weightHeroSaysNoWeighInsOnlyWhenTheSearchAnsweredNone() = runTest(dispatcher) {
        val repo = Repo()
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(WeighInSearchState.None, vm.state.value.weighInSearch)
        assertEquals(WeightHeroLine.None, vm.state.value.weightLine())

        // From the cache too: the blocks answered empty before, Garmin fails now.
        repo.blockError = GarminException.Network(IOException("offline"))
        val cached = viewModel(repo)
        advanceUntilIdle()
        assertEquals(WeightHeroLine.None, cached.state.value.weightLine())

        // On a past day "the last 5 years" would not count from that day: the usual gap.
        val past = viewModel(Repo(), date = today.minusDays(40))
        advanceUntilIdle()
        assertEquals(WeighInSearchState.None, past.state.value.weighInSearch)
        assertEquals(WeightHeroLine.Gap, past.state.value.weightLine())
    }

    @Test
    fun weightHeroFailsWithoutACacheAndRetryRunsOnlyTheSearch() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(oldWeighIn)
        repo.blockError = GarminException.RateLimited(30)
        val vm = viewModel(repo)
        advanceUntilIdle()
        // A failure is never "No weigh-ins": the account may have them.
        assertEquals(WeighInSearchState.Failed, vm.state.value.weighInSearch)
        assertEquals(WeightHeroLine.Failed, vm.state.value.weightLine())
        // A 429 stops the search at its first block.
        assertEquals(1, repo.blockCalls.size)

        repo.blockError = null
        val before = repo.fake.network.size
        vm.retryWeighInSearch()
        advanceUntilIdle()
        assertEquals(WeightHeroLine.WeighIn, vm.state.value.weightLine())
        val hero = MetricDetailMath.heroWeighIn(vm.state.value.weighIns, today)!!
        assertEquals(LocalDate.parse("2024-05-01"), hero.date)
        // Only the search's blocks went out again, never the history chunks.
        val retried = repo.fake.network.drop(before)
        assertTrue(retried.isNotEmpty())
        assertEquals(repo.blockCalls.drop(1).map { "weight/block/$it" }, retried)
        assertFalse(vm.state.value.historyLoading)
    }

    @Test
    fun anEarlierDayLooksFurtherBackThanTheNoneOfALaterDay() = runTest(dispatcher) {
        // Regression: an answer was remembered by the search end alone, so an earlier day with the
        // same end reused today's "none" although its own five years reach further back.
        val repo = Repo()
        // Before the oldest block today's search reads, within five years of 6 Oct 2026.
        repo.fake.weights = listOf(
            WeightEntry(
                calendarDate = "2021-10-20",
                date = ms("2021-10-20T07:00:00Z"),
                weight = 81_000.0,
            ),
        )
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(WeighInSearchState.None, vm.state.value.weighInSearch)

        val earlier = LocalDate.parse("2026-10-06")
        vm.showDate(earlier)
        advanceUntilIdle()
        val hero = MetricDetailMath.heroWeighIn(vm.state.value.weighIns, earlier)!!
        assertEquals(LocalDate.parse("2021-10-20"), hero.date)
        assertEquals(WeightHeroLine.WeighIn, vm.state.value.weightLine())
    }

    @Test
    fun weightHeroKeepsAPlaceholderWhileTheSearchRuns() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(oldWeighIn)
        repo.blockGate = CompletableDeferred()
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(WeighInSearchState.Searching, vm.state.value.weighInSearch)
        assertEquals(WeightHeroLine.Loading, vm.state.value.weightLine())
        repo.blockGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(WeightHeroLine.WeighIn, vm.state.value.weightLine())
    }

    private companion object {
        fun ms(instant: String): Long = Instant.parse(instant).toEpochMilli()
    }
}
