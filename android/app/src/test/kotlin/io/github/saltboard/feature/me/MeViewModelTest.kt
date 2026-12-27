// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.MeHistoryPart
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.data.repository.SummaryPages
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.MainDispatcherRule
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
import org.junit.Rule
import org.junit.Test

/**
 * Me loads only what its cards need, each on its own and from the cache first
 * (android/docs/architecture.md sections 3 and 10.1). Virtual time, fake repository, synthetic
 * values.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MeViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-21")
    private val context = DateRange(today.minusDays(28), today)
    private val rateLimited = GarminException.RateLimited(60)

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
        repository: GarminRepository,
        prefetch: PrefetchFocusSink? = null,
        depth: Vo2HistoryDepth = FixedDepth(),
        showWeight: Flow<Boolean> = flowOf(false),
        day: LocalDate = today,
    ) = MeViewModel(
        repository,
        MePast(depth, activities = { null }),
        clock = FakeClock({ day }),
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

    /** The first opening of a day has nothing under its date: the day before stands in at once. */
    @Test
    fun afterMidnightTheDayBeforeShowsAtOnceAndCostsNoRequest() = runTest(dispatcher) {
        val tomorrow = today.plusDays(1)
        val shown = flowOf(true)
        val repository = repository()
        val latest = viewModel(repository, showWeight = shown).let { yesterday ->
            advanceUntilIdle()
            yesterday.vo2.latest
        }
        val asked = repository.fake.network.toList()

        repository.vo2Gate = CompletableDeferred()
        val vm = viewModel(repository, showWeight = shown, day = tomorrow)
        advanceUntilIdle()
        assertEquals(tomorrow, vm.state.value.today)
        assertEquals("while Garmin has not answered", latest, vm.vo2.latest)
        repository.vo2Gate!!.complete(Unit)
        advanceUntilIdle()

        // The same requests as with an empty phone, without the settled ones it already has.
        val usual = repository()
        viewModel(usual, showWeight = shown, day = tomorrow)
        advanceUntilIdle()
        val expected = usual.fake.network - asked.toSet()
        assertTrue("summaries/${ScreenRequests.dayContext(tomorrow)}" in expected)
        assertEquals(expected.sorted(), repository.fake.network.drop(asked.size).sorted())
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

    private fun history(part: MeHistoryPart) = PrefetchFocus.MeHistory(part)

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
        assertEquals("the years are read", history(MeHistoryPart.Compared), prefetch.focus)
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
        prefetch.readYear(repository)
        advanceUntilIdle()
        assertEquals("no second year", history(MeHistoryPart.Compared), prefetch.focus)
        assertEquals(first, vm.vo2.history!!.window.start)
        assertTrue(!vm.vo2.history!!.hasEarlier)
        vm.onHidden()
        vm.onVisible()
        advanceUntilIdle()
        assertEquals(history(MeHistoryPart.Compared), prefetch.focus)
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
        assertEquals(history(MeHistoryPart.Compared), prefetch.focus)
        // The chart takes what is there, up to the gap.
        val start = vm.vo2.history!!.window.start
        assertTrue("$start", start in year[3])
    }

    @Test
    fun withoutAnEstimateNoYearsArePrefetched() = runTest(dispatcher) {
        val prefetch = Prefetch()
        viewModel(repository().apply { vo2Days = emptySet() }, prefetch)
        advanceUntilIdle()
        assertEquals(history(MeHistoryPart.Compared), prefetch.focus)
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

    /** The references are for adults: a person's age counts also when Garmin has no fitness age. */
    @Test
    fun theActualAgeIsKnownWithoutAFitnessAge() = runTest(dispatcher) {
        val repository = object : GarminRepository by repository() {
            override suspend fun fitnessAge(date: LocalDate, refresh: Boolean) =
                FitnessAge(chronologicalAge = 16)
        }
        val read = MeLoader(repository, FixedDepth()).fitnessAge(today, false)
        assertEquals(DatedAge(null, today, actualAge = 16), read)
    }

    @Test
    fun aFitnessAgeThatFailsNamesItsReason() = runTest(dispatcher) {
        val vm = viewModel(repository().apply { ageError = rateLimited })
        advanceUntilIdle()
        assertEquals(Section.Failed(rateLimited), vm.model.fitnessAge)
        assertTrue(vm.model.hero is Section.Shown)
    }

    // ------------------------------------------------------------------ the past further down

    private val before = ScreenRequests.comparedBefore(today)
    private val pages = SummaryPages.of(today).map { "page/$it" }

    /** A card asks for its past once it comes into view, on any network, and never again. */
    @Test
    fun aCardInViewReadsItsOwnPastOnce() = runTest(dispatcher) {
        val repository = repository()
        val vm = viewModel(repository)
        advanceUntilIdle()
        assertEquals(Section.Loading, vm.model.changes)
        assertEquals(Section.Loading, vm.model.ownMonths)

        var asked = repository.fake.network.size
        vm.onNear(MeCard.Changes)
        advanceUntilIdle()
        val changes = listOf("summaries/$before", "sleeps/$before")
        assertEquals(changes, repository.fake.network.drop(asked))
        assertTrue(vm.model.changes is Section.Shown)

        asked = repository.fake.network.size
        vm.onNear(MeCard.OwnMonths)
        advanceUntilIdle()
        assertEquals(pages, repository.fake.network.drop(asked))
        assertEquals(1, vm.model.ownMonths.valueOrNull!!.series.size)

        // A pull, another look and a new ViewModel read none of it again.
        vm.refresh()
        vm.onNear(MeCard.OwnMonths)
        advanceUntilIdle()
        viewModel(repository).onNear(MeCard.OwnMonths)
        advanceUntilIdle()
        assertEquals(pages, repository.pages)
        assertEquals(1, repository.requests("sleeps/$before").size)
    }

    /** The pages are large, so those on the phone are read once, and again only when stale. */
    @Test
    fun monthsOnThePhoneAreReadOnce() = runTest(dispatcher) {
        val phone = repository()
        viewModel(phone).onNear(MeCard.OwnMonths)
        advanceUntilIdle()
        for (stale in listOf(false, true)) {
            phone.fake.stale = stale
            val read = mutableListOf<String>()
            val counting = object : GarminRepository by phone {
                override suspend fun dailySummaryPage(page: DateRange): List<DailySummaryV2> {
                    read += "page/$page"
                    return phone.dailySummaryPage(page)
                }
            }
            val vm = viewModel(counting)
            advanceUntilIdle()
            vm.onNear(MeCard.OwnMonths)
            advanceUntilIdle()
            assertTrue(vm.model.ownMonths is Section.Shown)
            assertEquals("stale: $stale", if (stale) pages + pages else pages, read)
        }
    }

    @Test
    fun theMonthsStopAtAnEmptyPageAndAYoungAccountAsksForNone() = runTest(dispatcher) {
        val two = MeRepository(today.minusDays(500))
        viewModel(two).onNear(MeCard.OwnMonths)
        advanceUntilIdle()
        val reached = SummaryPages.of(today)
            .indexOfFirst { it.endInclusive.isBefore(today.minusDays(500)) }
        assertEquals(pages.take(reached + 1), two.pages)

        val young = MeRepository(today.minusDays(60))
        val vm = viewModel(young)
        vm.onNear(MeCard.OwnMonths)
        advanceUntilIdle()
        assertEquals(emptyList<String>(), young.pages)
        assertEquals(Section.Hidden, vm.model.ownMonths)
    }

    /** Early in a new page it is one month long: unworn, it says nothing about the years before. */
    @Test
    fun aMonthInADrawerAtTheStartOfAPageDoesNotEndTheReading() = runTest(dispatcher) {
        val shortDay = generateSequence(today) { it.plusMonths(1) }.first { day ->
            SummaryPages.of(day).first().dayCount <= 31
        }
        val short = SummaryPages.of(shortDay).first()
        val repository = object : GarminRepository by MeRepository(shortDay.minusYears(3)) {
            override suspend fun dailySummaryPage(page: DateRange) = page.days().map { date ->
                MeFixtures.activeDay(date).copy(includesWellnessData = date !in short)
            }
        }
        val read = MeLoader(repository, FixedDepth()).months(shortDay)
        assertTrue("${read.months.size}", read.months.size >= OwnMonthsBuilder.MIN_MONTHS)
    }

    /** Garmin's 429 for the months is the months' own; Retry reads what is missing. */
    @Test
    fun aRateLimitOfTheMonthsLeavesTheRestAlone() = runTest(dispatcher) {
        val repository = repository().apply { pagesError = rateLimited }
        val vm = viewModel(repository)
        advanceUntilIdle()
        val hero = vm.model.hero
        vm.onNear(MeCard.OwnMonths)
        advanceUntilIdle()
        assertEquals(Section.Failed(rateLimited), vm.model.ownMonths)
        assertTrue(vm.model.changes is Section.Shown)
        assertEquals(hero, vm.model.hero)
        assertNull(vm.state.value.error)
        repository.pagesError = null
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.model.ownMonths is Section.Shown)
    }

    /** On Wi-Fi all of it is read behind the page, one part after the other, each once. */
    @Test
    fun prefetchReadsThePastPartByPart() = runTest(dispatcher) {
        val repository = repository().apply { vo2Days = emptySet() }
        val prefetch = Prefetch()
        val vm = viewModel(repository, prefetch)
        advanceUntilIdle()
        suspend fun done(part: MeHistoryPart, keys: List<String>) {
            assertEquals(history(part), prefetch.focus)
            repository.fake.cached += keys
            prefetch.completed.emit(PrefetchItem.MeHistory(part, today))
            advanceUntilIdle()
        }
        val asked = repository.fake.network.size
        done(MeHistoryPart.Compared, listOf("summaries/$before", "sleeps/$before"))
        assertTrue(vm.model.changes is Section.Shown)
        done(MeHistoryPart.Months, pages)
        assertTrue(vm.model.ownMonths is Section.Shown)
        val ages = FitnessMath.comparedSampleDates(today).map { "fitnessage/$it" }
        done(MeHistoryPart.FitnessAges, ages)
        val rows = vm.model.changes.valueOrNull!!.groups.values.flatten().map { it.metric }
        assertTrue("$rows", DetailMetric.FitnessAge in rows)
        assertEquals("the screen itself asked for nothing", asked, repository.fake.network.size)

        vm.onHidden()
        vm.onVisible()
        advanceUntilIdle()
        assertNull("everything is there", prefetch.focus)
    }
}
