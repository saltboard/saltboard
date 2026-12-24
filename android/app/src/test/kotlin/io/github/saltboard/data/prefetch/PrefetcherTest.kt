// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.network.PrefetchRequest
import io.github.saltboard.data.network.QuietRequest
import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchItem
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.fakeTokens
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class PrefetcherTest {
    private val today = LocalDate.parse("2026-12-03")
    private val focusDay = LocalDate.parse("2026-11-20")

    /**
     * Fake repository side: each part is a "request" unless its key is cached; records what was fetched. A
     * request takes [requestMillis] of virtual time, a cache hit none.
     */
    private class FakeTarget(val partsPerItem: Int = 2, val requestMillis: Long = 1_000L) :
        PrefetchTarget {
        val fetched = mutableListOf<String>()
        val cached = mutableSetOf<String>()
        val failures = mutableMapOf<String, GarminException>()

        override fun parts(item: PrefetchItem): List<PrefetchPart> {
            val name = when (item) {
                is PrefetchItem.Day -> "day/${item.date}"
                is PrefetchItem.Period -> "period/${item.range}"
                is PrefetchItem.DayPart -> "day/${item.date}/${item.call.name}"
                is PrefetchItem.Vo2Years -> "vo2/${item.blocks}"
                is PrefetchItem.MeHistory -> "me/${item.part}"
            }
            return (1..partsPerItem).map { i ->
                val key = "$name/$i"
                PrefetchPart(item, key) {
                    if (key !in cached) {
                        // Like the executor: a real request reports itself before it is sent.
                        currentCoroutineContext()[PrefetchRequest]?.recordNetworkRequest()
                        delay(requestMillis)
                        failures[key]?.let { throw it }
                        fetched += key
                        cached += key
                    }
                }
            }
        }
    }

    private class FakeGate : PrefetchGate {
        override val foregroundInFlight = MutableStateFlow(0)
        var coolingDown = false

        override fun isCoolingDown() = coolingDown
    }

    /**
     * Lets the worker run for a while of virtual time. advanceUntilIdle() would not: the worker lives in
     * backgroundScope, whose work never counts as pending.
     */
    private fun TestScope.settle() {
        testScheduler.advanceTimeBy(10 * 60_000L)
        testScheduler.runCurrent()
    }

    /**
     * The app's timing and neighbours, no warm-up (the queue tests count day parts) and the optional budgets
     * switched on (the app has none; the budget tests keep the knobs working).
     */
    private val rules = PrefetchRules.App.copy(
        warmPeriods = emptySet(),
        meteredWarmPeriods = emptySet(),
        sessionBudget = SESSION_BUDGET,
        perMinuteBudget = PER_MINUTE_BUDGET,
    )

    /** Week and month neighbours on (as in the app): the budget-per-kind tests. */
    private val withNeighbours = rules

    private fun TestScope.prefetcher(
        target: PrefetchTarget,
        gate: PrefetchGate = FakeGate(),
        state: () -> PrefetchState = { PrefetchState(allowed = true, metered = false) },
        rules: PrefetchRules = this@PrefetcherTest.rules,
    ) = Prefetcher(
        target = target,
        gate = gate,
        conditions = PrefetchConditions { state() },
        scope = backgroundScope,
        dispatcher = StandardTestDispatcher(testScheduler),
        clock = FakeClock({ today }, { testScheduler.currentTime }),
        rules = rules,
    )

    @Test
    fun fetchesNeighboursInOrderOneAtATime() = runTest {
        val target = FakeTarget()
        prefetcher(target).focus(PrefetchFocus.Day(focusDay))
        settle()
        val order = target.fetched.map { it.substringAfter("day/").substringBefore("/") }.distinct()
        assertEquals(
            listOf(-1, 1, -2, 2, -3, 3).map { focusDay.plusDays(it.toLong()).toString() },
            order,
        )
        assertEquals(12, target.fetched.size)
    }

    @Test
    fun cachedPartsCostNoBudget() = runTest {
        val target = FakeTarget()
        target.cached += (1..2).map { "day/${focusDay.minusDays(1)}/$it" }
        val p = prefetcher(target)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        assertEquals(10, p.requestsThisSession)
    }

    @Test
    fun newFocusDropsTheQueue() = runTest {
        val target = FakeTarget()
        val p = prefetcher(target)
        p.focus(PrefetchFocus.Day(focusDay))
        // Let the first part run (500 ms quiet period), then move on.
        testScheduler.advanceTimeBy(600)
        runCurrent()
        val other = LocalDate.parse("2026-10-01")
        p.focus(PrefetchFocus.Day(other))
        settle()
        val oldDays = target.fetched.filter { it.contains("2026-11-") }
        assertTrue("only the part already started for the old focus: $oldDays", oldDays.size <= 1)
        assertTrue(target.fetched.any { it.startsWith("day/2026-09-30/") })
    }

    @Test
    fun waitsForForegroundRequests() = runTest {
        val target = FakeTarget()
        val gate = FakeGate()
        gate.foregroundInFlight.value = 1
        prefetcher(target, gate).focus(PrefetchFocus.Day(focusDay))
        testScheduler.advanceTimeBy(10_000)
        runCurrent()
        assertTrue(target.fetched.isEmpty())
        gate.foregroundInFlight.value = 0
        settle()
        assertEquals(12, target.fetched.size)
    }

    @Test
    fun waitsForAQuietRead() = runTest {
        // The app's gate: the executor's foreground counter, which counts quiet reads.
        val executor = GarminApiExecutor(
            tokens = fakeTokens(),
            cache = MemoryResponseCache(),
            fence = SessionFence(),
            clock = FakeClock(millisAt = { testScheduler.currentTime }),
            io = StandardTestDispatcher(testScheduler),
            compute = StandardTestDispatcher(testScheduler),
        )
        val gate = object : PrefetchGate {
            override val foregroundInFlight get() = executor.foregroundInFlight

            override fun isCoolingDown() = executor.isCoolingDown()
        }
        val answer = CompletableDeferred<Unit>()
        val search = launch {
            withContext(QuietRequest()) {
                executor.getRaw("search", Freshness.MaxAge(60_000L), refresh = false) {
                    answer.await()
                    Response.success("x".toResponseBody())
                }
            }
        }
        runCurrent()
        val target = FakeTarget()
        prefetcher(target, gate).focus(PrefetchFocus.Day(focusDay))
        testScheduler.advanceTimeBy(10_000)
        runCurrent()
        assertTrue(target.fetched.isEmpty())
        answer.complete(Unit)
        search.join()
        settle()
        assertEquals(12, target.fetched.size)
    }

    @Test
    fun rateLimitStopsPrefetch() = runTest {
        val target = FakeTarget()
        target.failures["day/${focusDay.plusDays(1)}/1"] = GarminException.RateLimited(60)
        val p = prefetcher(target)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        // Day −1 (2 parts) loaded, then the 429 on day +1 dropped everything else; nothing is retried.
        assertEquals(2, target.fetched.size)
        assertTrue(p.queuedKeys.isEmpty())
    }

    @Test
    fun activeCooldownOrBadConditionsFetchNothing() = runTest {
        val target = FakeTarget()
        val gate = FakeGate().apply { coolingDown = true }
        prefetcher(target, gate).focus(PrefetchFocus.Day(focusDay))
        settle()
        assertTrue(target.fetched.isEmpty())
        val other = FakeTarget()
        prefetcher(other, state = {
            PrefetchState(allowed = false, metered = false)
        }).focus(PrefetchFocus.Day(focusDay))
        settle()
        assertTrue(other.fetched.isEmpty())
    }

    @Test
    fun networkErrorDropsOnlyThatItem() = runTest {
        val target = FakeTarget()
        target.failures["day/${focusDay.minusDays(1)}/1"] =
            GarminException.Network(IOException("offline"))
        prefetcher(target).focus(PrefetchFocus.Day(focusDay))
        settle()
        assertTrue(target.fetched.none { it.startsWith("day/${focusDay.minusDays(1)}/") })
        assertEquals(10, target.fetched.size)
    }

    @Test
    fun sessionBudgetIsRespected() = runTest {
        val target = FakeTarget(partsPerItem = 30)
        val p = prefetcher(target)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        assertEquals(SESSION_BUDGET, p.requestsThisSession)
        assertEquals(SESSION_BUDGET, target.fetched.size)
    }

    @Test
    fun perMinuteBudgetSpreadsRequests() = runTest {
        val target = FakeTarget(partsPerItem = 30)
        prefetcher(target).focus(PrefetchFocus.Day(focusDay))
        testScheduler.advanceTimeBy(50_000)
        runCurrent()
        assertEquals(PER_MINUTE_BUDGET, target.fetched.size)
    }

    @Test
    fun clearFocusStopsAndOnlyTheOwnerCanClear() = runTest {
        val target = FakeTarget()
        val p = prefetcher(target)
        val other = PrefetchFocus.Day(LocalDate.parse("2026-10-01"))
        p.focus(PrefetchFocus.Day(focusDay))
        p.focus(other)
        // The screen that reported the old focus leaves after the new one took over: nothing changes.
        p.clearFocus(PrefetchFocus.Day(focusDay))
        assertTrue(p.queuedKeys.isNotEmpty())
        p.clearFocus(other)
        settle()
        assertTrue(target.fetched.isEmpty())
    }

    /** A week in the past, so both its neighbours are planned. */
    private val pastWeek = PrefetchFocus.Period(DateRange.isoWeek(focusDay), PeriodKind.Week)

    /**
     * Regression: days that use up their session budget leave Trends its own, so periods
     * still get neighbours.
     */
    @Test
    fun daysDoNotUseUpTheBudgetOfWeeksAndMonths() = runTest {
        val target = FakeTarget(partsPerItem = 30)
        val p = prefetcher(target, rules = withNeighbours)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        assertEquals(SESSION_BUDGET, p.requestsThisSession)
        p.focus(pastWeek)
        testScheduler.advanceTimeBy(5_000)
        runCurrent()
        assertTrue(target.fetched.any { it.startsWith("period/") })
    }

    /**
     * Regression: a new focus ends the wait for the old focus's per-minute budget, so after 20 day
     * requests the Week and its uncached neighbours are prefetched at once.
     */
    @Test
    fun newFocusDoesNotWaitOutTheMinuteBudgetOfTheOldOne() = runTest {
        val target = FakeTarget(partsPerItem = 10, requestMillis = 100)
        val p = prefetcher(target, rules = withNeighbours)
        val done = mutableListOf<PrefetchItem>()
        collectCompleted(p, done)
        p.focus(PrefetchFocus.Day(focusDay))
        // 20 requests in about 2.5 s, then the worker waits for the minute window.
        testScheduler.advanceTimeBy(10_000)
        runCurrent()
        assertEquals(PER_MINUTE_BUDGET, target.fetched.size)
        p.focus(pastWeek)
        testScheduler.advanceTimeBy(5_000)
        runCurrent()
        // The week's neighbours are not cached: they need requests of their own, at once.
        val planned = PrefetchPlanner.plan(pastWeek, today, metered = false, withNeighbours)
        assertEquals(planned, done.filterIsInstance<PrefetchItem.Period>())
    }

    @Test
    fun cachedPartsNeverWaitForTheMinuteBudget() = runTest {
        val target = FakeTarget(partsPerItem = 30, requestMillis = 100)
        val p = prefetcher(target)
        val done = mutableListOf<PrefetchItem>()
        collectCompleted(p, done)
        val other = LocalDate.parse("2026-10-01")
        target.cached += (1..30).map { "day/${other.minusDays(1)}/$it" }
        p.focus(PrefetchFocus.Day(focusDay))
        testScheduler.advanceTimeBy(10_000)
        runCurrent()
        assertEquals(PER_MINUTE_BUDGET, target.fetched.size)
        p.focus(PrefetchFocus.Day(other))
        testScheduler.advanceTimeBy(1_000)
        runCurrent()
        // Same kind, minute window still full: the cached day is reported done anyway.
        assertEquals(listOf<PrefetchItem>(PrefetchItem.Day(other.minusDays(1))), done)
    }

    @Test
    fun spentBudgetStillCompletesCachedItems() = runTest {
        val target = FakeTarget(partsPerItem = 30)
        val p = prefetcher(target)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        val done = mutableListOf<PrefetchItem>()
        collectCompleted(p, done)
        val other = LocalDate.parse("2026-10-01")
        target.cached += (1..30).map { "day/${other.plusDays(1)}/$it" }
        p.focus(PrefetchFocus.Day(other))
        settle()
        assertEquals(SESSION_BUDGET, p.requestsThisSession)
        assertEquals(listOf<PrefetchItem>(PrefetchItem.Day(other.plusDays(1))), done)
    }

    @Test
    fun notFoundPartStillCompletesTheItem() = runTest {
        val target = FakeTarget()
        target.failures["day/${focusDay.minusDays(1)}/2"] = GarminException.NotFound("fitnessage")
        val p = prefetcher(target)
        val done = mutableListOf<PrefetchItem>()
        collectCompleted(p, done)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        // Garmin has nothing for that part: a final answer, not a failure; the item is done.
        assertEquals(PrefetchItem.Day(focusDay.minusDays(1)), done.first())
    }

    @Test
    fun meteredPrefetchesOnlyThePreviousPeriod() = runTest {
        val target = FakeTarget(partsPerItem = 1)
        prefetcher(
            target,
            state = { PrefetchState(allowed = true, metered = true) },
            rules = withNeighbours,
        ).focus(pastWeek)
        settle()
        val previous = PrefetchPlanner.shift(pastWeek.range, PeriodKind.Week, -1)
        assertEquals(listOf("period/$previous/1"), target.fetched)
    }

    /**
     * Trends opens on the current week at once after Today. The warmed week comes after
     * the days and has its own budget, so a day prefetch that spent the days' budget still warms it.
     */
    @Test
    fun todayWarmsTheCurrentWeekAfterTheDaysEvenWithTheDaysBudgetSpent() = runTest {
        val target = FakeTarget(partsPerItem = 30)
        val weekOnly = rules.copy(
            warmPeriods = setOf(PeriodKind.Week),
            warmPreviousPeriods = 0,
            periodNeighbours = emptySet(),
        )
        val p = prefetcher(target, rules = weekOnly)
        val done = mutableListOf<PrefetchItem>()
        collectCompleted(p, done)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        val week = DateRange.isoWeek(today)
        assertEquals(
            listOf<PrefetchItem>(
                PrefetchItem.Period(week, PrefetchPlanner.shift(week, PeriodKind.Week, -1)),
            ),
            done.filterIsInstance<PrefetchItem.Period>(),
        )
        val firstWeekPart = target.fetched.indexOfFirst { it.startsWith("period/") }
        assertEquals(SESSION_BUDGET, firstWeekPart)
        // A shown week reports its own focus: without neighbours it prefetches nothing around it.
        val before = target.fetched.size
        p.focus(pastWeek)
        settle()
        assertEquals(before, target.fetched.size)
    }

    /** No request budget by default; the warm-up runs to its end, one at a time. */
    @Test
    fun appRulesHaveNoBudget() = runTest {
        val target = FakeTarget(partsPerItem = 40)
        val p = prefetcher(target, rules = PrefetchRules.App)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        // 6 days and 4 warmed periods (current and previous week and month), 40 parts each.
        assertEquals(240, target.fetched.count { it.startsWith("day/") })
        assertEquals(400, target.fetched.size)
        assertEquals(400, p.requestsThisSession)
    }

    /** Without budgets a 429 is the only throttle: it stops everything until the cooldown ends and a new focus. */
    @Test
    fun rateLimitStopsUntilTheCooldownEndsAndTheNextFocus() = runTest {
        val target = FakeTarget()
        val gate = FakeGate()
        val limited = "day/${focusDay.plusDays(1)}/1"
        target.failures[limited] = GarminException.RateLimited(60)
        val p = prefetcher(target, gate, rules = PrefetchRules.App)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        assertEquals(2, target.fetched.size)
        // The executor's shared cooldown is running: a new focus fetches nothing.
        gate.coolingDown = true
        target.failures.remove(limited)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        assertEquals(2, target.fetched.size)
        // The cooldown ended: nothing restarts by itself, the next focus does.
        gate.coolingDown = false
        settle()
        assertEquals(2, target.fetched.size)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        assertTrue(target.fetched.contains(limited))
        assertTrue(target.fetched.any { it.startsWith("period/") })
    }

    /** A swipe starts: the queue is dropped at once (only the part in flight finishes) until the next focus. */
    @Test
    fun pauseDropsTheQueueUntilTheNextFocus() = runTest {
        val target = FakeTarget()
        val p = prefetcher(target)
        p.focus(PrefetchFocus.Day(focusDay))
        testScheduler.advanceTimeBy(600)
        runCurrent()
        p.pause()
        assertTrue(p.queuedKeys.isEmpty())
        settle()
        assertTrue("only the part in flight: ${target.fetched}", target.fetched.size <= 1)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        assertEquals(12, target.fetched.size)
    }

    @Test
    fun meteredPrefetchesOnlyTheNearestDays() = runTest {
        val target = FakeTarget()
        prefetcher(target, state = {
            PrefetchState(allowed = true, metered = true)
        }).focus(PrefetchFocus.Day(focusDay))
        settle()
        assertEquals(4, target.fetched.size)
    }

    /** Records [Prefetcher.completed] into [into] as the events come. */
    private fun TestScope.collectCompleted(
        prefetcher: Prefetcher,
        into: MutableList<PrefetchItem>,
    ) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            prefetcher.completed.collect { into += it }
        }
    }

    @Test
    fun quietPeriodOnlyOnceAfterTheFocus() = runTest {
        // Requests that take no time: all 12 parts run right after the one 500 ms quiet period.
        val target = FakeTarget(requestMillis = 0)
        prefetcher(target).focus(PrefetchFocus.Day(focusDay))
        testScheduler.advanceTimeBy(rules.quietMillis - 1)
        runCurrent()
        assertTrue(target.fetched.isEmpty())
        testScheduler.advanceTimeBy(2)
        runCurrent()
        assertEquals(12, target.fetched.size)
    }

    @Test
    fun cachedPartsGoStraightThrough() = runTest {
        val target = FakeTarget()
        target.cached += (1..2).map { "day/${focusDay.minusDays(1)}/$it" }
        val p = prefetcher(target)
        val done = mutableListOf<PrefetchItem>()
        collectCompleted(p, done)
        p.focus(PrefetchFocus.Day(focusDay))
        testScheduler.advanceTimeBy(rules.quietMillis + 1)
        runCurrent()
        // Day −1 was cached: reported done at once, before any request of day +1 finished.
        assertEquals(listOf<PrefetchItem>(PrefetchItem.Day(focusDay.minusDays(1))), done)
    }

    @Test
    fun reportsCompletedItemsInOrderButNotFailedOnes() = runTest {
        val target = FakeTarget()
        val offline = GarminException.Network(IOException("offline"))
        target.failures["day/${focusDay.minusDays(1)}/2"] = offline
        val p = prefetcher(target)
        val done = mutableListOf<PrefetchItem>()
        collectCompleted(p, done)
        p.focus(PrefetchFocus.Day(focusDay))
        settle()
        assertEquals(
            listOf(1, -2, 2, -3, 3).map { PrefetchItem.Day(focusDay.plusDays(it.toLong())) },
            done,
        )
    }

    private companion object {
        /** The optional budgets the budget tests switch on (the app has none). */
        const val SESSION_BUDGET = 60
        const val PER_MINUTE_BUDGET = 20
    }
}
