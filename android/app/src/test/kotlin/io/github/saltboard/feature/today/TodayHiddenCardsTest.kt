// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.model.TodayArrangement
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.data.prefetch.PrefetchConditions
import io.github.saltboard.data.prefetch.PrefetchGate
import io.github.saltboard.data.prefetch.PrefetchState
import io.github.saltboard.data.prefetch.Prefetcher
import io.github.saltboard.data.prefetch.RepositoryPrefetchTarget
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.PrefetchFocusSink
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * A hidden card asks Garmin for nothing that no shown card needs (docs/ux-home.md section 4.1), on
 * the page and in its prefetch. Virtual time, the fake repository's own request log.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayHiddenCardsTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-03")
    private val day = LocalDate.parse("2026-11-20")
    private val range = DateRange.day(day)
    private val context = ScreenRequests.dayContext(day)
    private val sleep = "sleep/$day"
    private val nights = "sleeps/$context"
    private val hrv = "hrv/$day"
    private val heartRate = "hr/$day"
    private val bodyBattery = "bb/$range"
    private val estimates = "maxmet/$range"

    /** What the steps, the day's activity and the hint card read. */
    private val always = setOf("summary/$day", "activities/0/100/$range/null", "summaries/$context")
    private val everything =
        always + setOf(sleep, nights, hrv, heartRate, bodyBattery, estimates)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun hiding(vararg cards: TodayCard) = TodayArrangement(hidden = cards.toSet())

    private fun viewModel(
        repository: FakeGarminRepository,
        arrangement: Flow<TodayArrangement>,
        prefetcher: PrefetchFocusSink? = null,
    ) = TodayViewModel(
        repository,
        FakeOutings(),
        initialDate = day,
        clock = FakeClock({ today }),
        arrangement = arrangement,
        prefetcher = prefetcher,
        compute = dispatcher,
    )

    /** The requests of the day's first opening with [hidden] cards; each is made once. */
    private fun TestScope.asked(vararg hidden: TodayCard): Set<String> {
        val repository = FakeGarminRepository()
        val vm = viewModel(repository, flowOf(hiding(*hidden)))
        advanceUntilIdle()
        assertNotNull("nothing is shown without ${hidden.toList()}", vm.state.value.content.data)
        assertEquals(repository.network.distinct(), repository.network)
        return repository.network.toSet()
    }

    @Test
    fun theDefaultAsksForEverythingOnce() = runTest(dispatcher) {
        assertEquals(everything, asked())
    }

    @Test
    fun withEveryCardHiddenOnlyTheFrameIsAskedFor() = runTest(dispatcher) {
        assertEquals(always, asked(*TodayCard.entries.toTypedArray()))
    }

    /** What each card alone saves: nothing while another shown card reads the same. */
    @Test
    fun aHiddenCardSavesTheRequestsOfItsOwn() = runTest(dispatcher) {
        val saved = mapOf(
            TodayCard.BodyBattery to emptySet(),
            TodayCard.Intensity to emptySet(),
            TodayCard.Calories to emptySet(),
            TodayCard.Sleep to setOf(sleep, nights),
            TodayCard.Vitals to setOf(hrv),
            TodayCard.HeartRate to emptySet(),
            TodayCard.ChangeAndStress to emptySet(),
            TodayCard.Spo2 to emptySet(),
            TodayCard.NewVo2Max to setOf(estimates),
        )
        assertEquals(TodayCard.entries.toSet(), saved.keys)
        saved.forEach { (card, requests) ->
            assertEquals("$card", everything - requests, asked(card))
        }
    }

    @Test
    fun cardsThatShareARequestSaveItTogether() = runTest(dispatcher) {
        assertEquals(
            everything - bodyBattery,
            asked(TodayCard.BodyBattery, TodayCard.ChangeAndStress),
        )
        assertEquals(
            everything - setOf(hrv, heartRate),
            asked(TodayCard.Vitals, TodayCard.HeartRate),
        )
    }

    /** Before the setting is read nobody knows what is hidden. */
    @Test
    fun nothingIsAskedForBeforeTheArrangementIsKnown() = runTest(dispatcher) {
        val repository = FakeGarminRepository()
        val stored = MutableSharedFlow<TodayArrangement>(replay = 1)
        val vm = viewModel(repository, stored)
        advanceUntilIdle()
        assertEquals(emptyList<String>(), repository.network)
        assertNull(vm.state.value.arrangement)
        stored.tryEmit(hiding(TodayCard.Sleep))
        advanceUntilIdle()
        assertEquals(everything - setOf(sleep, nights), repository.network.toSet())
    }

    /** Being seen does not cut short the wait that keeps days swiped past from asking. */
    @Test
    fun aLoadThatHasNotAskedYetIsLeftAlone() = runTest(dispatcher) {
        val repository = FakeGarminRepository()
        DayCalls.sleep.load(repository, day)
        val before = repository.network.size
        val vm = viewModel(repository, flowOf(TodayArrangement.Default))
        advanceTimeBy(PrefetchFocusSink.SETTLE_MILLIS / 2)
        assertNotNull(vm.state.value.content.data)
        vm.refreshIfStale()
        advanceTimeBy(PrefetchFocusSink.SETTLE_MILLIS / 4)
        assertEquals(before, repository.network.size)
        advanceUntilIdle()
        assertEquals(everything, repository.network.toSet())
    }

    @Test
    fun aCardShownAgainIsAskedForOnceTodayIsSeenAgain() = runTest(dispatcher) {
        val repository = FakeGarminRepository()
        val stored = MutableStateFlow(hiding(TodayCard.Sleep, TodayCard.NewVo2Max))
        val vm = viewModel(repository, stored)
        advanceUntilIdle()
        val before = repository.network.size
        // On and off on the page that arranges them: no request.
        stored.value = hiding(TodayCard.NewVo2Max)
        advanceUntilIdle()
        assertEquals(before, repository.network.size)
        assertEquals(hiding(TodayCard.NewVo2Max), vm.state.value.arrangement)
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(setOf(sleep, nights), repository.network.drop(before).toSet())
        assertEquals(2, repository.network.size - before)
        // Another order costs nothing.
        stored.value = stored.value.moved(TodayCard.Sleep, 0)
        advanceUntilIdle()
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(before + 2, repository.network.size)
        assertEquals(TodayCard.Sleep, vm.state.value.arrangement?.order?.first())
    }

    /** The background refresh or another screen may have read it meanwhile. */
    @Test
    fun aCardShownAgainTakesWhatIsSavedAtOnce() = runTest(dispatcher) {
        val repository = FakeGarminRepository()
        val stored = MutableStateFlow(hiding(TodayCard.Sleep))
        val vm = viewModel(repository, stored)
        advanceUntilIdle()
        DayCalls.sleep.load(repository, day)
        DayCalls.contextSleep.load(repository, day)
        val before = repository.network.size
        stored.value = TodayArrangement.Default
        advanceUntilIdle()
        assertEquals(false, vm.state.value.content.data?.sleep is Section.Loading)
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(before, repository.network.size)
    }

    @Test
    fun theDaysAroundAreFetchedWithoutTheHiddenCards() = runTest(dispatcher) {
        // A foreground request that never ends keeps the queue as it was planned.
        val gate = object : PrefetchGate {
            override val foregroundInFlight = MutableStateFlow(1)

            override fun isCoolingDown() = false
        }
        val prefetcher = Prefetcher(
            target = RepositoryPrefetchTarget(FakeGarminRepository()),
            gate = gate,
            conditions = PrefetchConditions { PrefetchState(allowed = true, metered = false) },
            scope = backgroundScope,
            dispatcher = dispatcher,
            clock = FakeClock({ today }),
        )
        val hidden = hiding(TodayCard.Sleep, TodayCard.Vitals, TodayCard.HeartRate)
        viewModel(FakeGarminRepository(), flowOf(hidden), prefetcher)
        advanceUntilIdle()
        val (days, periods) = prefetcher.queuedKeys.partition { it.startsWith("day/") }
        assertEquals(
            setOf("summary", "bb", "activities", "vo2", "context-days"),
            days.map { it.substringAfterLast('/') }.toSet(),
        )
        assertEquals("three days on each side", 6 * 5, days.size)
        // Trends has nothing hidden.
        assertTrue(periods.any { it.endsWith("/sleep") })
    }
}
