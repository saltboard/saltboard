// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.testing.FakeClock
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Me loads only what its cards need, each on its own and from the cache first
 * (android/docs/architecture.md sections 3 and 10.1). Virtual time, fake repository, synthetic
 * values.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-21")
    private val context = DateRange(today.minusDays(28), today)
    private val rateLimited = GarminException.RateLimited(60)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Prefetch as Me sees it: what it reported, and items that finish on request. */
    private class Prefetch : PrefetchFocusSink {
        var focus: PrefetchFocus? = null
        override val completed = MutableSharedFlow<PrefetchItem>()

        override fun focus(focus: PrefetchFocus) {
            this.focus = focus
        }

        override fun clearFocus(focus: PrefetchFocus?) {
            this.focus = null
        }

        override fun pause() = Unit
    }

    /** An account of three years with an estimate every tenth day. */
    private fun repository() = MeRepository(today.minusYears(3)).apply {
        vo2Days = (0L..1_000L step 10).map { today.minusDays(3 + it) }.toSet()
    }

    private fun viewModel(
        repository: MeRepository,
        prefetch: PrefetchFocusSink? = null,
        depth: Vo2HistoryDepth = FixedDepth(),
        showWeight: Flow<Boolean> = flowOf(false),
    ) = MeViewModel(
        repository,
        MePast(depth, activities = { null }),
        clock = FakeClock({ today }),
        prefetcher = prefetch,
        compute = dispatcher,
        showWeight = showWeight,
    )

    private val MeViewModel.model get() = state.value.model
    private val MeViewModel.vo2 get() = model.hero.valueOrNull as Vo2Hero

    @Test
    fun theFirstOpeningAsksOnceForEachPartAndForNoYears() = runTest(dispatcher) {
        val repository = repository()
        val vm = viewModel(repository)
        advanceUntilIdle()
        val recent = Vo2Blocks.startOf(today.minusDays(179))
        val expected = listOf(
            "summaries/$context",
            "sleeps/$context",
            "hrvs/$context",
            "maxmet/${DateRange(recent, today)}",
            "fitnessage/$today",
        )
        assertEquals(expected.sorted(), repository.fake.network.sorted())
        assertEquals(today.minusDays(3), vm.vo2.latest.date)
        assertEquals(recent, vm.vo2.history!!.estimates.first().date.let(Vo2Blocks::startOf))
        assertTrue(vm.vo2.history!!.hasEarlier)
    }

    @Test
    fun openedAgainItShowsEverythingAtOnceWithoutARequest() = runTest(dispatcher) {
        val repository = repository()
        val first = viewModel(repository)
        advanceUntilIdle()
        val asked = repository.fake.network.size
        val again = viewModel(repository)
        runCurrent()
        assertEquals(first.model, again.model)
        advanceUntilIdle()
        assertEquals(asked, repository.fake.network.size)
    }

    @Test
    fun aSlowRequestHoldsOnlyItsOwnCard() = runTest(dispatcher) {
        val repository = repository().apply { vo2Gate = CompletableDeferred() }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(Section.Loading, vm.model.hero)
        assertTrue(vm.model.restingHr is Section.Shown)
        assertTrue(vm.model.fitnessAge is Section.Shown)
        repository.vo2Gate!!.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.model.hero is Section.Shown)
    }

    @Test
    fun aFailureKeepsTheValuesAndRetryReadsThemAgain() = runTest(dispatcher) {
        val repository = repository().apply { vo2Error = rateLimited }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(Section.Failed(rateLimited), vm.model.hero)
        assertTrue(vm.model.restingHr is Section.Shown)

        repository.vo2Error = null
        vm.refreshIfStale()
        advanceUntilIdle()
        val shown = vm.model
        assertTrue(shown.hero is Section.Shown)
        assertNull(vm.state.value.error)

        repository.vo2Error = rateLimited
        repository.daysError = rateLimited
        vm.refresh()
        advanceUntilIdle()
        assertEquals(shown, vm.model)
        assertEquals(rateLimited, vm.state.value.error)
        assertTrue(!vm.state.value.isRefreshing)
    }

    /** Settled days are final: a pull reads the last days only, never the history. */
    @Test
    fun aPullReadsOnlyToday() = runTest(dispatcher) {
        val repository = repository()
        val vm = viewModel(repository)
        advanceUntilIdle()
        val asked = repository.fake.network.toList()
        repository.restingHr = 54
        vm.refresh()
        advanceUntilIdle()
        val day = DateRange.day(today)
        // Garmin has an HRV status, so nothing on this screen needs the HRV again.
        val expected = listOf("summaries/$day", "sleeps/$day", "maxmet/$day", "fitnessage/$today")
        assertEquals(expected.sorted(), repository.refreshed.sorted())
        assertTrue(repository.fake.network.drop(asked.size).all { "$day" in it })
        assertEquals(54.0, vm.model.restingHr.valueOrNull!!.mean, 0.0)
    }

    @Test
    fun withoutAnHrvStatusAPullAsksForIt() = runTest(dispatcher) {
        val repository = repository().apply { hrvStatus = "NONE" }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(21, vm.model.learning!!.hrvStatus!!.done)
        vm.refresh()
        advanceUntilIdle()
        assertTrue("hrvs/${DateRange.day(today)}" in repository.refreshed)
        repository.hrvStatus = "BALANCED"
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.model.learning)
    }

    // ------------------------------------------------------------------ VO2max

    @Test
    fun onlyWithoutARecentEstimateTheRestOfTheYearIsRead() = runTest(dispatcher) {
        val old = today.minusDays(250)
        val repository = repository().apply { vo2Days = setOf(old) }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(2, repository.requests("maxmet/").size)
        assertEquals(old, vm.vo2.latest.date)
        assertTrue(vm.vo2.stale)

        // A watch without VO2max: the same two requests, then the steps.
        val none = repository().apply { vo2Days = emptySet() }
        val without = viewModel(none)
        advanceUntilIdle()
        assertEquals(2, none.requests("maxmet/").size)
        assertTrue(without.model.hero.valueOrNull is StepsHero)
    }

    /** What the detail has loaded with "Show earlier" shows here too, up to the first gap. */
    @Test
    fun yearsOnThePhoneAreShownWithoutARequest() = runTest(dispatcher) {
        val repository = repository()
        val usual = Vo2Blocks.usualStart(today)
        val oldest = usual.minusDays(28 * 13)
        repository.vo2Days += oldest.plusDays(3)
        val recent = Vo2Blocks.startOf(today.minusDays(179))
        val blocks = Vo2Blocks.between(oldest, recent)
        repository.fake.cached += blocks.map { "maxmet/$it" }

        val vm = viewModel(repository, depth = FixedDepth(oldest))
        advanceUntilIdle()
        assertEquals(oldest.plusDays(3), vm.vo2.history!!.window.start)
        assertEquals(1, repository.requests("maxmet/").size)

        repository.fake.cached -= "maxmet/${blocks[5]}"
        val gap = viewModel(repository, depth = FixedDepth(oldest))
        advanceUntilIdle()
        val first = gap.vo2.history!!.window.start
        assertTrue("$first", !first.isBefore(blocks[4].start))
        assertEquals(1, repository.requests("maxmet/").size)
    }

    /** Reads the year that [Prefetch.focus] asks for into the cache; returns its blocks. */
    private suspend fun Prefetch.readYear(repository: MeRepository): List<DateRange> {
        val from = (focus as PrefetchFocus.Vo2Years).readFrom
        val year = Vo2Blocks.between(Vo2Blocks.usualStart(today), from).take(Vo2Blocks.YEAR_BLOCKS)
        repository.fake.cached += year.map { "maxmet/$it" }
        completed.emit(PrefetchItem.Vo2Years(year))
        return year
    }

    @Test
    fun prefetchReadsTheUsualYearsAndTheChartGrowsOnce() = runTest(dispatcher) {
        val repository = repository()
        val prefetch = Prefetch()
        val vm = viewModel(repository, prefetch)
        advanceUntilIdle()
        val recent = Vo2Blocks.startOf(today.minusDays(179))
        assertEquals(PrefetchFocus.Vo2Years(recent), prefetch.focus)
        val before = vm.vo2.history!!.window

        val usual = Vo2Blocks.usualStart(today)
        var read = prefetch.readYear(repository)
        advanceUntilIdle()
        while (read.last().start.isAfter(usual)) {
            assertEquals("more years follow", before, vm.vo2.history!!.window)
            assertEquals(PrefetchFocus.Vo2Years(read.last().start), prefetch.focus)
            read = prefetch.readYear(repository)
            advanceUntilIdle()
        }
        assertTrue(vm.vo2.history!!.window.dayCount > 900)
        vm.onHidden()
        assertNull(prefetch.focus)
        vm.onVisible()
        advanceUntilIdle()
        assertNull("the years are read", prefetch.focus)
    }

    /** A new account: one year without an estimate before the first one is enough. */
    @Test
    fun prefetchStopsWhereTheEstimatesBegin() = runTest(dispatcher) {
        val first = today.minusDays(120)
        val repository = repository().apply {
            vo2Days = (0L..120L step 10).map { today.minusDays(it) }.toSet()
        }
        val prefetch = Prefetch()
        val vm = viewModel(repository, prefetch)
        advanceUntilIdle()
        val asked = prefetch.focus
        prefetch.readYear(repository)
        advanceUntilIdle()
        assertEquals("no second year", asked, prefetch.focus)
        assertEquals(first, vm.vo2.history!!.window.start)
        assertTrue(!vm.vo2.history!!.hasEarlier)
        vm.onHidden()
        vm.onVisible()
        advanceUntilIdle()
        assertNull(prefetch.focus)
    }

    /** A block Garmin has no answer for is not in the cache: it is not asked for in a circle. */
    @Test
    fun aYearWithAGapIsNotAskedForAgainAtOnce() = runTest(dispatcher) {
        val repository = repository()
        val prefetch = Prefetch()
        val vm = viewModel(repository, prefetch)
        advanceUntilIdle()
        val asked = prefetch.focus as PrefetchFocus.Vo2Years
        val year = Vo2Blocks.between(Vo2Blocks.usualStart(today), asked.readFrom)
            .take(Vo2Blocks.YEAR_BLOCKS)
        repository.fake.cached += (year - year[4]).map { "maxmet/$it" }
        prefetch.completed.emit(PrefetchItem.Vo2Years(year))
        advanceUntilIdle()
        assertEquals(asked, prefetch.focus)
        // The chart takes what is there, up to the gap.
        val start = vm.vo2.history!!.window.start
        assertTrue("$start", start in year[3])
    }

    @Test
    fun withoutAnEstimateNoYearsArePrefetched() = runTest(dispatcher) {
        val prefetch = Prefetch()
        viewModel(repository().apply { vo2Days = emptySet() }, prefetch)
        advanceUntilIdle()
        assertNull(prefetch.focus)
    }

    // ------------------------------------------------------------------ fitness age

    @Test
    fun theLatestFitnessAgeOfTheLastDaysShowsWithItsDay() = runTest(dispatcher) {
        val repository = repository().apply {
            ageDays = setOf(today.minusDays(2), today.minusDays(5))
        }
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(today.minusDays(2), vm.model.fitnessAge.valueOrNull!!.from)
        // Newest first, up to the first value.
        val asked = (0L..2L).map { "fitnessage/${today.minusDays(it)}" }
        assertEquals(asked, repository.requests("fitnessage/"))
    }

    @Test
    fun theLookBackForAFitnessAgeIsBoundedAndAskedOnce() = runTest(dispatcher) {
        val repository = repository().apply { ageDays = emptySet() }
        val vm = viewModel(repository)
        advanceUntilIdle()
        val days = FitnessMath.AGE_LOOK_BACK_DAYS + 1
        assertEquals(days, repository.requests("fitnessage/").size)
        // Its place among the tiles goes to the sleep.
        assertEquals(Section.Hidden, vm.model.fitnessAge)
        assertTrue(vm.model.sleep is Section.Shown)
        viewModel(repository)
        advanceUntilIdle()
        assertEquals(days, repository.requests("fitnessage/").size)
    }

    @Test
    fun aFitnessAgeThatFailsNamesItsReason() = runTest(dispatcher) {
        val vm = viewModel(repository().apply { ageError = rateLimited })
        advanceUntilIdle()
        assertEquals(Section.Failed(rateLimited), vm.model.fitnessAge)
        assertTrue(vm.model.hero is Section.Shown)
    }
}
