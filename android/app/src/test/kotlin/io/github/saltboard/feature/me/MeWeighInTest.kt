// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.components.WeightModel
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.repository.WeighInSearch
import io.github.saltboard.feature.me.MeFixtures.weighIn
import io.github.saltboard.feature.metricdetail.MetricDetailMath
import io.github.saltboard.feature.metricdetail.MetricDetailViewModel
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The weight on Me: the latest weigh-in however old it is, found by the backwards search that the
 * Weight detail shares, and nothing at all with "Show weight" off. Virtual time, fake repository,
 * synthetic weigh-ins.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MeWeighInTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-03")
    private val longAgo = LocalDate.parse("2025-06-01")

    private fun repository(weighIn: LocalDate = longAgo) =
        MeRepository(today.minusYears(3)).apply { fake.weights = listOf(weighIn(weighIn, 80.0)) }

    private fun viewModel(repository: MeRepository, showWeight: Flow<Boolean> = flowOf(true)) =
        MeViewModel(
            repository,
            MePast(FixedDepth(), activities = { null }),
            clock = FakeClock({ today }),
            prefetcher = null,
            compute = dispatcher,
            showWeight = showWeight,
        )

    private fun detail(repository: MeRepository) = MetricDetailViewModel(
        DetailMetric.Weight,
        today,
        DetailRange.D30,
        repository,
        clock = FakeClock({ today }),
    )

    private val MeViewModel.weight get() = state.value.model.weight

    /** Eleven months old: far past what the request of the last days reaches. */
    @Test
    fun anOldWeighInIsFoundWithFewQuietReads() = runTest(dispatcher) {
        val day = LocalDate.parse("2026-01-10")
        val repository = repository(day)
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(WeightModel(80.0, null, day, outOfDate = true), vm.weight.valueOrNull)
        // Newest block first, up to the one that holds it.
        val blocks = WeighInSearch.blocks(
            WeighInSearch.endBefore(today),
            WeighInSearch.lookBackStart(today),
            today,
        )
        assertEquals(blocks.take(2), repository.blocks.map { it.first })
        assertTrue(repository.blocks.all { it.second })
    }

    @Test
    fun aWeighInOfTheLastWeeksNeedsNoSearch() = runTest(dispatcher) {
        // Garmin names the weigh-in before the days it was asked for.
        val repository = repository()
        repository.fake.weightPrevious = weighIn(today.minusDays(1), 81.0)
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(today.minusDays(1), vm.weight.valueOrNull!!.date)
        assertTrue(repository.blocks.isEmpty())
        assertEquals(1, repository.requests("weight/").size)
    }

    @Test
    fun theWeightDetailFindsTheSearchInTheCache() = runTest(dispatcher) {
        val repository = repository()
        viewModel(repository)
        advanceUntilIdle()
        val searched = repository.blocks.toList()
        assertTrue(searched.isNotEmpty())
        val detail = detail(repository)
        advanceUntilIdle()
        val hero = MetricDetailMath.heroWeighIn(detail.state.value.weighIns, today)
        assertEquals(longAgo, hero?.date)
        assertEquals(searched, repository.blocks)
    }

    @Test
    fun meFindsTheSearchOfTheWeightDetailInTheCache() = runTest(dispatcher) {
        val repository = repository()
        detail(repository)
        advanceUntilIdle()
        val searched = repository.blocks.toList()
        assertTrue(searched.isNotEmpty())
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(longAgo, vm.weight.valueOrNull!!.date)
        assertEquals(searched, repository.blocks)
    }

    @Test
    fun withShowWeightOffNothingIsAsked() = runTest(dispatcher) {
        val repository = repository()
        val showWeight = MutableStateFlow(false)
        val vm = viewModel(repository, showWeight)
        advanceUntilIdle()
        assertEquals(Section.Hidden, vm.weight)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repository.requests("weight/"))

        showWeight.value = true
        advanceUntilIdle()
        assertEquals(longAgo, vm.weight.valueOrNull!!.date)
        showWeight.value = false
        advanceUntilIdle()
        assertEquals(Section.Hidden, vm.weight)
    }

    /** With the weight hidden its failure is no reason to load the page again. */
    @Test
    fun aFailedWeighInIsForgottenWithShowWeightOff() = runTest(dispatcher) {
        val repository = repository().apply { blockError = GarminException.RateLimited(60) }
        val showWeight = MutableStateFlow(true)
        val vm = viewModel(repository, showWeight)
        advanceUntilIdle()
        assertTrue(vm.weight is Section.Failed)
        showWeight.value = false
        advanceUntilIdle()
        vm.refreshIfStale()
        assertTrue(!vm.state.value.isRefreshing)
        val asked = repository.fake.network.size
        advanceUntilIdle()
        assertEquals(asked, repository.fake.network.size)
        assertEquals(Section.Hidden, vm.weight)
    }

    /** Never "no weigh-in" for a search that could not look. */
    @Test
    fun aRateLimitStopsTheSearchAtOnceAndRetryRunsItAgain() = runTest(dispatcher) {
        val rateLimited = GarminException.RateLimited(60)
        val repository = repository().apply { blockError = rateLimited }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(Section.Failed(rateLimited), vm.weight)
        assertEquals(1, repository.blocks.size)

        repository.blockError = null
        vm.refresh()
        advanceUntilIdle()
        assertEquals(longAgo, vm.weight.valueOrNull!!.date)
    }
}
