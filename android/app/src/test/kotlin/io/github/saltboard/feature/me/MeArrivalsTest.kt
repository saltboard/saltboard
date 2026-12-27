// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * What Me shows does not depend on how its parts arrive: in which order, failed, or read again
 * with less than is on hand. Seen from outside, through the state of the screen (virtual time,
 * synthetic values).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MeArrivalsTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-21")
    private val context = DateRange(today.minusDays(28), today)
    private val recent = Vo2Blocks.startOf(today.minusDays(179))
    private val broken = GarminException.Http(500, "/synthetic")
    private val busy = GarminException.Http(503, "/synthetic")

    /** The requests behind the cards that Me always reads. */
    private val keys = listOf(
        "summaries/$context",
        "sleeps/$context",
        "hrvs/$context",
        "maxmet/${DateRange(recent, today)}",
        "fitnessage/$today",
    )

    private fun repository() = MeRepository(today.minusYears(3)).apply {
        vo2Days = (0L..1_000L step 10).map { today.minusDays(3 + it) }.toSet()
    }

    private fun viewModel(
        repository: MeRepository,
        depth: Vo2HistoryDepth = FixedDepth(),
        showWeight: Flow<Boolean> = flowOf(false),
    ) = MeViewModel(
        repository,
        MePast(depth, activities = { null }),
        clock = FakeClock({ today }),
        prefetcher = null,
        compute = dispatcher,
        showWeight = showWeight,
    )

    private val MeViewModel.vo2 get() = state.value.model.hero.valueOrNull as Vo2Hero

    @Test
    fun theOrderOfArrivalDoesNotMatter() = runTest(dispatcher) {
        val states = listOf(keys, keys.reversed(), keys.drop(2) + keys.take(2)).map { order ->
            val repository = repository()
            repository.fake.ageOf = { key -> 1_000L + keys.indexOf(key) }
            keys.forEach { repository.fake.held[it] = CompletableDeferred() }
            val vm = viewModel(repository)
            advanceUntilIdle()
            assertEquals(Section.Loading, vm.state.value.model.hero)
            for (key in order) {
                repository.fake.held.remove(key)!!.complete(Unit)
                advanceUntilIdle()
            }
            assertEquals(keys.toSet(), repository.fake.network.toSet())
            vm.state.value
        }
        val shown = states.first()
        assertTrue(shown.model.hero is Section.Shown)
        assertTrue(shown.model.restingHr is Section.Shown)
        assertEquals(1_000L, shown.updatedAtMillis)
        for (state in states) assertEquals(shown, state)
    }

    /** A card without a value names why the latest try failed. */
    @Test
    fun aLaterFailureTakesThePlaceOfAnEarlierOne() = runTest(dispatcher) {
        val repository = repository().apply { vo2Error = broken }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(Section.Failed(broken), vm.state.value.model.hero)
        assertEquals(broken, vm.state.value.error)
        repository.vo2Error = busy
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(Section.Failed(busy), vm.state.value.model.hero)
    }

    @Test
    fun aLostLoginIsNoFailureOfACard() = runTest(dispatcher) {
        val repository = repository().apply { vo2Error = GarminException.InvalidApiKey(401) }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(Section.Loading, vm.state.value.model.hero)
        assertTrue(vm.state.value.model.restingHr is Section.Shown)
        assertNull(vm.state.value.error)
    }

    /** The years on hand stay when the cache has lost them by the next read. */
    @Test
    fun aNewReadOfTheVo2MaxKeepsTheYearsOnHand() = runTest(dispatcher) {
        val repository = repository()
        val oldest = Vo2Blocks.usualStart(today)
        val years = Vo2Blocks.between(oldest, recent).map { "maxmet/$it" }.toSet()
        repository.fake.cached += years
        val vm = viewModel(repository, FixedDepth(oldest))
        advanceUntilIdle()
        val window = vm.vo2.history!!.window
        assertTrue(window.start.isBefore(recent))

        repository.fake.cached -= years
        repository.vo2Days += today
        vm.refresh()
        advanceUntilIdle()
        assertEquals("the new estimate", today, vm.vo2.latest.date)
        assertEquals("the years before it", window.start, vm.vo2.history!!.window.start)
    }

    /** The HRV has no say: it is read until the last night has a status, and is final then. */
    @Test
    fun theAgeOfThePageIsThatOfItsOldestLivePart() = runTest(dispatcher) {
        val repository = repository()
        val (days, nights, hrv) = keys
        val ages = mutableMapOf(days to 5_000L, nights to 3_000L, hrv to 1L)
        repository.fake.ageOf = { ages[it] }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(3_000L, vm.state.value.updatedAtMillis)

        ages += listOf(days to 9_000L, nights to 8_000L)
        repository.daysError = broken
        vm.refresh()
        advanceUntilIdle()
        assertEquals("the days on hand", 5_000L, vm.state.value.updatedAtMillis)
    }

    @Test
    fun aHiddenWeightTakesItsAgeWithIt() = runTest(dispatcher) {
        val repository = repository()
        repository.fake.weights =
            listOf(WeightEntry(calendarDate = "${today.minusDays(2)}", weight = 70_000.0))
        repository.fake.ageOf = { key -> if (key.startsWith("weight/")) 1L else 5_000L }
        val showWeight = MutableStateFlow(true)
        val vm = viewModel(repository, showWeight = showWeight)
        advanceUntilIdle()
        assertEquals(1L, vm.state.value.updatedAtMillis)
        showWeight.value = false
        advanceUntilIdle()
        assertEquals(5_000L, vm.state.value.updatedAtMillis)
    }
}
