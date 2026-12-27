// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.HeldDispatcher
import io.github.saltboard.testing.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * What Trends shows does not depend on how its parts arrive: in which order, late, failed, or a
 * second time from the cache. Seen from outside, through the state of the screen (virtual time,
 * synthetic values).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsArrivalsTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-03") // Thursday
    private val thisWeek = DateRange.isoWeek(today)
    private val lastWeek = DateRange.isoWeek(today.minusWeeks(1))
    private val baseline = ScreenRequests.periodBaseline(thisWeek)
    private val broken = GarminException.Http(500, "/synthetic")
    private val busy = GarminException.Http(503, "/synthetic")

    private fun comparedKeys(range: DateRange) =
        listOf("summaries/$range", "sleeps/$range", "hrvs/$range", "activities/0/100/$range/null")

    /** The requests behind the page of this week. */
    private val keys =
        comparedKeys(thisWeek) + "weight/$thisWeek" + comparedKeys(lastWeek) + "summaries/$baseline"

    private fun summaries(range: DateRange, steps: Double) =
        range.days().filter { !it.isAfter(today) }.map { day ->
            DailySummaryV2(
                calendarDate = "$day",
                movement = MovementV2(steps = GoalValueV2(value = steps, goal = 8_000.0)),
                includesWellnessData = true,
            )
        }

    private fun nights(range: DateRange, hrv: Int) =
        range.days().filter { !it.isAfter(today) }.map { day ->
            HrvSummary(calendarDate = "$day", lastNightAvg = hrv)
        }

    private fun repository() = FakeGarminRepository().apply {
        answers["summaries/$thisWeek"] = summaries(thisWeek, 6_000.0)
        answers["summaries/$lastWeek"] = summaries(lastWeek, 3_000.0)
        answers["summaries/$baseline"] = summaries(baseline, 4_000.0)
        answers["hrvs/$thisWeek"] = nights(thisWeek, 40)
        answers["hrvs/$lastWeek"] = nights(lastWeek, 50)
    }

    private fun viewModel(
        repo: GarminRepository,
        prefetched: Flow<PrefetchItem> = emptyFlow(),
        compute: CoroutineDispatcher = dispatcher,
    ) = TrendsViewModel(
        TrendsPeriod.Week,
        repo,
        clock = FakeClock({ today }),
        prefetched = prefetched,
        compute = compute,
    )

    private fun FakeGarminRepository.hold(keys: List<String>) =
        keys.forEach { held[it] = CompletableDeferred() }

    /** Lets the held requests arrive in the order of [keys], each one shown before the next. */
    private fun TestScope.release(repo: FakeGarminRepository, keys: List<String>) {
        for (key in keys) {
            repo.held.remove(key)!!.complete(Unit)
            advanceUntilIdle()
        }
    }

    @Test
    fun theOrderOfArrivalDoesNotMatter() = runTest(dispatcher) {
        val states = listOf(keys, keys.reversed(), keys.drop(5) + keys.take(5)).map { order ->
            val repo = repository()
            repo.ageOf = { key -> 1_000L + keys.indexOf(key) }
            repo.hold(keys)
            val vm = viewModel(repo)
            advanceUntilIdle()
            assertNull(vm.state.value.content.data)
            release(repo, order)
            assertEquals(keys.toSet(), repo.network.toSet())
            vm.state.value
        }
        val shown = states.first().content.data!!
        assertEquals(6_000.0, shown.steps.headline!!.value, EPS)
        assertNotNull(shown.steps.change)
        assertEquals(40.0, shown.hrv.mean!!, EPS)
        assertTrue(shown.pending.isEmpty())
        assertEquals(1_000L, states.first().updatedAtMillis)
        for (state in states) assertEquals(states.first(), state)
    }

    @Test
    fun aPullReportsTheFailureThatArrivesFirst() = runTest(dispatcher) {
        val repo = repository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val failing = listOf("hrvs/$thisWeek", "summaries/$thisWeek")
        repo.errors += failing.zip(listOf(busy, broken))
        for (order in listOf(failing, failing.reversed())) {
            repo.hold(failing)
            vm.refresh()
            advanceUntilIdle()
            release(repo, order)
            val content = vm.state.value.content
            assertEquals(repo.errors[order.first()], content.error)
            assertFalse(content.data!!.failed.any)
            assertEquals(6_000.0, content.data!!.steps.headline!!.value, EPS)
        }
    }

    @Test
    fun aFirstLoadReportsTheFirstFailedCardOfThePage() = runTest(dispatcher) {
        val repo = repository()
        val failing = listOf("hrvs/$thisWeek", "summaries/$thisWeek")
        repo.errors += failing.zip(listOf(busy, broken))
        repo.hold(failing)
        val vm = viewModel(repo)
        advanceUntilIdle()
        release(repo, failing)
        assertEquals(broken, vm.state.value.content.error)
        val failed = vm.state.value.content.data!!.failed
        assertEquals(FailedParts(listOf(TrendsInput.Days, TrendsInput.Hrv), broken), failed)
    }

    /** A card without a value names why the latest try failed. */
    @Test
    fun aLaterFailureTakesThePlaceOfAnEarlierOne() = runTest(dispatcher) {
        val repo = repository()
        repo.errors["hrvs/$thisWeek"] = broken
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(broken, vm.state.value.content.data!!.failed.error)
        repo.errors["hrvs/$thisWeek"] = busy
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(busy, vm.state.value.content.data!!.failed.error)
    }

    /** The week before has no card of its own: its failure is neither shown nor reported. */
    @Test
    fun aFailureOfTheWeekBeforeStaysQuiet() = runTest(dispatcher) {
        val repo = repository()
        repo.errors += listOf("summaries/$lastWeek" to broken, "summaries/$baseline" to broken)
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertNull(vm.state.value.content.error)
        assertFalse(vm.state.value.content.data!!.failed.any)
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.state.value.content.error)
    }

    @Test
    fun aLostLoginLeavesWhatHasArrived() = runTest(dispatcher) {
        val repo = repository()
        val failing = listOf("summaries/$thisWeek")
        repo.errors += failing.first() to GarminException.InvalidApiKey(401)
        repo.hold(failing)
        val vm = viewModel(repo)
        advanceUntilIdle()
        val before = vm.state.value.content.data!!
        release(repo, failing)
        assertNull(vm.state.value.content.error)
        assertEquals(before, vm.state.value.content.data)
        assertEquals(setOf(TrendsInput.Days), before.pending)
    }

    /** A week dropped from memory is read from the cache again, with its age, without a request. */
    @Test
    fun aWeekDroppedFromMemoryComesBackFromTheCache() = runTest(dispatcher) {
        val repo = repository()
        repo.ageOf = { key -> 7_000L.takeIf { key == "hrvs/$thisWeek" } }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val shown = vm.state.value.content.data
        for (back in 1L..12L) {
            vm.showContaining(today.minusWeeks(back))
            advanceUntilIdle()
        }
        val asked = repo.network.size
        vm.showContaining(today)
        assertTrue("dropped", vm.state.value.content.isLoading)
        assertNull(vm.state.value.updatedAtMillis)
        runCurrent()
        assertFalse(vm.state.value.content.isLoading)
        assertEquals(shown, vm.state.value.content.data)
        assertEquals(7_000L, vm.state.value.updatedAtMillis)
        advanceUntilIdle()
        assertEquals(asked, repo.network.size)
    }

    /** Only the shown week's own parts have an age: the week before and the baseline are closed. */
    @Test
    fun theAgeOfThePageIsThatOfItsOwnOldestPart() = runTest(dispatcher) {
        val repo = repository()
        val ages = mutableMapOf("summaries/$lastWeek" to 1L, "summaries/$baseline" to 2L)
        repo.ageOf = { ages[it] }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertNull(vm.state.value.updatedAtMillis)

        ages += listOf("summaries/$thisWeek" to 5_000L, "hrvs/$thisWeek" to 3_000L)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(3_000L, vm.state.value.updatedAtMillis)

        ages += listOf("summaries/$thisWeek" to 9_000L, "hrvs/$thisWeek" to 8_000L)
        repo.errors["hrvs/$thisWeek"] = broken
        vm.refresh()
        advanceUntilIdle()
        assertEquals("the HRV on hand", 3_000L, vm.state.value.updatedAtMillis)

        repo.errors.clear()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(8_000L, vm.state.value.updatedAtMillis)
    }

    @Test
    fun aPullAsksGarminOnlyForTheShownWeek() = runTest(dispatcher) {
        val pulled = mutableListOf<DateRange>()
        val fake = repository()
        val repo = object : GarminRepository by fake {
            override suspend fun dailySummaries(
                range: DateRange,
                refresh: Boolean,
            ): List<DailySummaryV2> {
                if (refresh) pulled += range
                return fake.dailySummaries(range, refresh)
            }
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(emptyList<DateRange>(), pulled)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(listOf(thisWeek), pulled)
    }

    /** What arrives during a build waits for the next one, which has all of it. */
    @Test
    fun arrivalsDuringABuildShareTheNextBuild() = runTest(dispatcher) {
        val builds = HeldDispatcher()
        val repo = repository()
        repo.hold(keys)
        val vm = viewModel(repo, compute = builds)
        advanceUntilIdle()
        release(repo, keys.drop(1) + keys.first())
        assertEquals("the build of the first arrival", 1, builds.waiting)

        builds.runAll()
        advanceUntilIdle()
        assertNull("older than what has arrived", vm.state.value.content.data)
        assertEquals("one for all the others", 1, builds.waiting)
        builds.runAll()
        advanceUntilIdle()
        val shown = vm.state.value.content.data!!
        assertEquals(6_000.0, shown.steps.headline!!.value, EPS)
        assertTrue(shown.pending.isEmpty())
    }

    /** A pull has ended only once the page shows its last arrival. */
    @Test
    fun aPullLastsUntilItsLastArrivalIsShown() = runTest(dispatcher) {
        val builds = HeldDispatcher()
        val repo = repository()
        val vm = viewModel(repo, compute = builds)
        advanceUntilIdle()
        while (builds.waiting > 0) {
            builds.runAll()
            advanceUntilIdle()
        }
        val pulled = listOf("summaries/$thisWeek")
        repo.answers[pulled.single()] = summaries(thisWeek, 9_000.0)
        repo.hold(pulled)
        vm.refresh()
        advanceUntilIdle()
        release(repo, pulled)
        while (vm.state.value.content.isRefreshing) {
            assertEquals(6_000.0, vm.state.value.content.data!!.steps.headline!!.value, EPS)
            assertTrue("nothing left to build", builds.waiting > 0)
            builds.runAll()
            advanceUntilIdle()
        }
        assertEquals(9_000.0, vm.state.value.content.data!!.steps.headline!!.value, EPS)
    }

    /** The rest of the load is cancelled, the screen is not: another load works. */
    @Test
    fun aLostLoginStopsTheOtherRequestsOfTheLoad() = runTest(dispatcher) {
        val repo = repository()
        val failing = listOf("summaries/$thisWeek", "hrvs/$thisWeek")
        repo.errors += failing.first() to GarminException.InvalidApiKey(401)
        repo.hold(failing)
        val vm = viewModel(repo)
        advanceUntilIdle()
        release(repo, failing)
        assertFalse(failing.last() in repo.network)
        val waiting = vm.state.value.content.data!!.pending
        assertEquals(setOf(TrendsInput.Days, TrendsInput.Hrv), waiting)

        repo.errors.clear()
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.state.value.content.data!!.pending.isEmpty())
        assertEquals(6_000.0, vm.state.value.content.data!!.steps.headline!!.value, EPS)
        assertFalse(vm.state.value.content.isRefreshing)
    }

    @Test
    fun aWeekLeftWhileItLoadsKeepsWhatHasArrived() = runTest(dispatcher) {
        val repo = repository()
        val slow = listOf("hrvs/$thisWeek")
        repo.hold(slow)
        val vm = viewModel(repo)
        advanceUntilIdle()
        vm.showContaining(lastWeek.start)
        advanceUntilIdle()
        release(repo, slow)
        assertFalse("not asked for any more", slow.single() in repo.network)
        assertEquals(lastWeek, vm.state.value.range)

        val asked = repo.network.size
        vm.showContaining(today)
        val back = vm.state.value.content.data!!
        assertEquals(6_000.0, back.steps.headline!!.value, EPS)
        assertEquals(setOf(TrendsInput.Hrv), back.pending)
        advanceUntilIdle()
        assertEquals("only what is missing", slow, repo.network.drop(asked))
        assertEquals(40.0, vm.state.value.content.data!!.hrv.mean!!, EPS)
    }

    /** A second load of the week cancels the first, whose failure is then nobody's. */
    @Test
    fun aPullTakesThePlaceOfTheLoadBeforeIt() = runTest(dispatcher) {
        val repo = repository()
        val slow = listOf("hrvs/$thisWeek")
        repo.errors += slow.single() to broken
        repo.hold(slow)
        val vm = viewModel(repo)
        advanceUntilIdle()
        val first = repo.held.getValue(slow.single())
        repo.hold(slow)
        vm.refresh()
        advanceUntilIdle()
        first.complete(Unit)
        advanceUntilIdle()
        val waiting = vm.state.value.content
        assertTrue(waiting.isRefreshing)
        assertNull(waiting.error)
        assertEquals(setOf(TrendsInput.Hrv), waiting.data!!.pending)

        repo.errors.clear()
        release(repo, slow)
        assertFalse(vm.state.value.content.isRefreshing)
        assertNull(vm.state.value.content.error)
        assertEquals(40.0, vm.state.value.content.data!!.hrv.mean!!, EPS)
        assertEquals(1, repo.network.count { it == slow.single() })
    }

    /** Prefetch brings a part before the request of the page does, which then has the last word. */
    @Test
    fun theCacheFillsAGapUntilTheRequestAnswers() = runTest(dispatcher) {
        val repo = repository()
        val slow = listOf("hrvs/$thisWeek")
        val prefetched = MutableSharedFlow<PrefetchItem>()
        repo.hold(slow)
        val vm = viewModel(repo, prefetched)
        advanceUntilIdle()
        assertNull(vm.state.value.content.data!!.hrv.mean)
        repo.cached += slow
        prefetched.emit(PrefetchItem.Period(thisWeek, lastWeek))
        advanceUntilIdle()
        assertEquals(40.0, vm.state.value.content.data!!.hrv.mean!!, EPS)

        repo.answers[slow.single()] = nights(thisWeek, 60)
        release(repo, slow)
        assertEquals(60.0, vm.state.value.content.data!!.hrv.mean!!, EPS)
    }

    /** Only the shown week's failures are reported, also when another one arrives first. */
    @Test
    fun aFailureOfTheWeekBeforeIsNeverTheOneReported() = runTest(dispatcher) {
        val repo = repository()
        val failing = listOf("summaries/$baseline", "hrvs/$lastWeek", "hrvs/$thisWeek")
        repo.errors += failing.zip(listOf(busy, busy, broken))
        repo.hold(failing)
        val vm = viewModel(repo)
        advanceUntilIdle()
        release(repo, failing)
        assertEquals(broken, vm.state.value.content.error)

        repo.hold(failing)
        vm.refresh()
        advanceUntilIdle()
        release(repo, failing)
        assertEquals("a pull, though it came last", broken, vm.state.value.content.error)
    }

    @Test
    fun aPullAsksForEveryPartOnce() = runTest(dispatcher) {
        val repo = repository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val asked = repo.network.size
        repo.cached.clear()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(keys.sorted(), repo.network.drop(asked).sorted())
    }

    private companion object {
        const val EPS = 1e-9
    }
}
