// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.SnapshotRepository
import io.github.saltboard.data.repository.SnapshotRequests
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.finish
import io.github.saltboard.testing.loadCards
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The Snapshot tab's loading, card by card (docs/ux-snapshot-tab.md §1.5,
 * android/docs/architecture.md §3 "Per-card loading"): each card is drawn as soon as its own
 * sources answer, a cached card shows at once (also after process death and on a window switch),
 * a failed reload keeps the card, the back-fill updates each card on its own, and the Weight
 * card's backwards search never holds up the others. Fake repository with synthetic data, virtual
 * time, no network.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SnapshotViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /**
     * Synthetic data for every Snapshot source over the last 400 days, with the caching of
     * [FakeGarminRepository]. A "Garmin" call (not a cache-only peek) of a source [holds] waits
     * until [release]; one [failing] names throws instead of answering.
     */
    private inner class GatedRepo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var holds: (source: String, range: DateRange?) -> Boolean = { _, _ -> false }
        var failing: (source: String) -> GarminException? = { null }
        private val gate = CompletableDeferred<Unit>()

        fun release() = gate.complete(Unit)

        private val days = (0L..400L).map { today.minusDays(it) }.reversed()

        private suspend fun <T> source(
            name: String,
            range: DateRange?,
            answer: suspend () -> T,
        ): T {
            if (currentCoroutineContext()[CacheOnlyRequest] == null) {
                if (holds(name, range)) gate.await()
                failing(name)?.let { throw it }
            }
            return answer()
        }

        private fun daysIn(range: DateRange) = days.filter { it in range }

        override suspend fun sleepSummaries(range: DateRange, refresh: Boolean): List<DailySleep> =
            source("sleep", range) {
                fake.sleepSummaries(range, refresh)
                daysIn(range).map { DailySleep(calendarDate = "$it", sleepTimeSeconds = 7 * 3600) }
            }

        override suspend fun hrvSummaries(range: DateRange, refresh: Boolean): List<HrvSummary> =
            source("hrv", range) {
                fake.hrvSummaries(range, refresh)
                daysIn(range).map {
                    HrvSummary(calendarDate = "$it", weeklyAvg = 50, status = "BALANCED")
                }
            }

        override suspend fun dailySummaries(
            range: DateRange,
            refresh: Boolean,
        ): List<DailySummaryV2> = source("days", range) {
            fake.dailySummaries(range, refresh)
            daysIn(range).map {
                DailySummaryV2(calendarDate = "$it", heartRate = HeartRateV2(restingValue = 52))
            }
        }

        override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> =
            source("maxmet", range) {
                fake.maxMetrics(range, refresh)
                daysIn(range).filter { it.dayOfMonth % 7 == 0 }.map {
                    MaxMetDay(MaxMetValue(calendarDate = "$it", vo2MaxPreciseValue = 48.2))
                }
            }

        override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? =
            source("fitnessage", null) {
                fake.fitnessAge(date, refresh)
                FitnessAge(fitnessAge = 35.0, chronologicalAge = 41)
            }

        override suspend fun weightHistory(range: DateRange, refresh: Boolean): WeightHistory =
            source("weight", range) { fake.weightHistory(range, refresh) }

        override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> =
            source("block", block) { fake.weighInBlock(block, refresh) }
    }

    private fun weighIn(day: String, kg: Double) = WeightEntry(
        calendarDate = day,
        date = LocalDate.parse(day).atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1000,
    )

    private fun TestScope.viewModel(
        repo: GarminRepository,
        showWeight: Flow<Boolean> = flowOf(true),
        window: Flow<SnapshotWindow> = flowOf(SnapshotWindow.MONTHS),
    ) = SnapshotViewModel(
        snapshots = SnapshotRepository(repo) { today },
        windowFlow = window,
        showWeight = showWeight,
        saveWindow = {},
        clock = { today },
        compute = dispatcher,
    )

    /** Loads every card of [window] into the cache, as an earlier visit or prefetch did. */
    private suspend fun warm(repo: GarminRepository, window: SnapshotWindow) {
        val snapshots = SnapshotRepository(repo) { today }
        snapshots.loadCards(window)
        snapshots.weight(window)
    }

    private val SnapshotModel.failedCards: List<String>
        get() = listOfNotNull(
            "fitness".takeIf { fitness is CardLoad.Failed },
            "sleep".takeIf { sleep is CardLoad.Failed },
            "recovery".takeIf { recovery is CardLoad.Failed },
            "weight".takeIf { weight?.state == WeightState.Failed },
        )

    private val SnapshotModel.loadingCards: List<String>
        get() = listOfNotNull(
            "fitness".takeIf { fitness == CardLoad.Loading },
            "sleep".takeIf { sleep == CardLoad.Loading },
            "recovery".takeIf { recovery == CardLoad.Loading },
            "weight".takeIf { weight?.state == WeightState.Loading },
        )

    // ------------------------------------------------------------------ per card

    @Test
    fun aPartThatNeverReturnsLeavesTheOtherThreeCardsRendered() = runTest(dispatcher) {
        val cards = mapOf(
            "maxmet" to "fitness",
            "sleep" to "sleep",
            "hrv" to "recovery",
            "weight" to "weight",
        )
        for ((source, card) in cards) {
            // Nothing cached; one source never answers.
            val repo = GatedRepo()
            repo.fake.weights = listOf(weighIn("2026-12-03", 80.2))
            repo.holds = { name, _ -> name == source }
            val vm = viewModel(repo)
            advanceUntilIdle()
            val model = vm.state.value.model!!
            assertEquals(source, listOf(card), model.loadingCards)
            assertFalse(source, model.allLoading)
            if (card != "fitness") assertNotNull(source, model.fitness.cardOrNull)
            if (card != "sleep") assertNotNull(source, model.sleep.cardOrNull)
            if (card != "recovery") assertNotNull(source, model.recovery.cardOrNull)
            if (card != "weight") assertEquals(80.2, model.weight!!.latest!!.kg, 1e-9)
            // It answers: its card is drawn, the others stay as they are.
            repo.release()
            advanceUntilIdle()
            assertEquals(source, emptyList<String>(), vm.state.value.model!!.loadingCards)
            vm.finish()
        }
    }

    @Test
    fun aColdOpenAfterProcessDeathShowsTheCachedCardsAtOnce() = runTest(dispatcher) {
        // An earlier process cached every card (the cache is on disk); Garmin is slow now.
        val repo = GatedRepo()
        repo.fake.weights = listOf(weighIn("2026-12-03", 80.2))
        warm(repo, SnapshotWindow.MONTHS)
        repo.holds = { _, _ -> true }
        val window = MutableStateFlow<SnapshotWindow?>(null)
        val vm = viewModel(repo, window = window.filterNotNull())
        val states = mutableListOf<SnapshotUiState>()
        backgroundScope.launch { vm.state.toList(states) }
        window.value = SnapshotWindow.MONTHS
        advanceUntilIdle()
        val models = states.mapNotNull { it.model }
        assertTrue(models.isNotEmpty())
        // The first drawn model already has every card: no skeleton at any point.
        assertTrue(models.all { it.loadingCards.isEmpty() })
        val shown = models.last()
        assertNotNull(shown.fitness.cardOrNull)
        assertNotNull(shown.sleep.cardOrNull)
        assertNotNull(shown.recovery.cardOrNull)
        assertEquals(80.2, shown.weight!!.latest!!.kg, 1e-9)
        assertTrue(repo.fake.misses.isEmpty())
        vm.finish()
    }

    @Test
    fun aWindowSwitchWithWarmedDataShowsNoSkeleton() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.fake.weights = listOf(weighIn("2026-12-03", 80.2))
        SnapshotWindow.entries.forEach { warm(repo, it) }
        repo.holds = { _, _ -> true }
        val window = MutableStateFlow<SnapshotWindow?>(null)
        val vm = viewModel(repo, window = window.filterNotNull())
        val states = mutableListOf<SnapshotUiState>()
        backgroundScope.launch { vm.state.toList(states) }
        window.value = SnapshotWindow.MONTHS
        advanceUntilIdle()
        window.value = SnapshotWindow.WEEKS
        advanceUntilIdle()
        val models = states.mapNotNull { it.model }
        assertTrue(models.all { it.loadingCards.isEmpty() })
        assertEquals(SnapshotWindow.WEEKS, models.last().window)
        assertEquals(SnapshotWindow.WEEKS, vm.state.value.window)
        vm.finish()
    }

    @Test
    fun aWindowSwitchShowsSkeletonsOnlyForTheCardsNotCached() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.fake.weights = listOf(weighIn("2026-12-03", 80.2))
        warm(repo, SnapshotWindow.MONTHS)
        // Weeks: only its sleep is cached.
        SnapshotRepository(repo) { today }.sleep(SnapshotWindow.WEEKS)
        repo.holds = { _, _ -> true }
        val window = MutableStateFlow(SnapshotWindow.MONTHS)
        val vm = viewModel(repo, window = window)
        advanceUntilIdle()
        window.value = SnapshotWindow.WEEKS
        advanceUntilIdle()
        val model = vm.state.value.model!!
        assertEquals(SnapshotWindow.WEEKS, model.window)
        assertNotNull(model.sleep.cardOrNull)
        assertEquals(listOf("fitness", "recovery", "weight"), model.loadingCards)
        // The Months requests still waiting answer now: they never land in the Weeks cards.
        repo.release()
        advanceUntilIdle()
        val weeks = vm.state.value.model!!
        assertEquals(SnapshotWindow.WEEKS, weeks.window)
        assertTrue(weeks.loadingCards.isEmpty())
        // Weeks counts 7 nights (Months 30).
        assertEquals(SnapshotWindow.WEEKS.recentDays, weeks.sleep.cardOrNull!!.nights)
        assertEquals(SnapshotWindow.WEEKS.recentDays, weeks.recovery.cardOrNull!!.hrv!!.windowDays)
        vm.finish()
    }

    @Test
    fun aWindowSwitchReloadThatFailsKeepsTheCachedCardsWithoutAnError() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.fake.weights = listOf(weighIn("2026-12-03", 80.2))
        SnapshotWindow.entries.forEach { warm(repo, it) }
        val window = MutableStateFlow(SnapshotWindow.MONTHS)
        val vm = viewModel(repo, window = window)
        advanceUntilIdle()
        // Garmin fails every request from now on; the Weeks cards are cached.
        repo.failing = { GarminException.Http(500, it) }
        window.value = SnapshotWindow.WEEKS
        advanceUntilIdle()
        val state = vm.state.value
        val model = state.model!!
        assertEquals(SnapshotWindow.WEEKS, model.window)
        assertTrue(model.loadingCards.isEmpty())
        assertTrue(model.failedCards.isEmpty())
        assertNotNull(model.sleep.cardOrNull)
        assertEquals(80.2, model.weight!!.latest!!.kg, 1e-9)
        // An automatic load reports nothing: the cards show what they have.
        assertNull(state.error)
        vm.finish()
    }

    @Test
    fun aFailedReloadKeepsTheShownCardAndReportsTheError() = runTest(dispatcher) {
        val repo = GatedRepo()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val sleep = vm.state.value.model!!.sleep.cardOrNull
        assertNotNull(sleep)
        assertNull(vm.state.value.error)
        // Garmin fails the sleep request on a pull-to-refresh.
        val error = GarminException.Http(500, "sleep")
        repo.failing = { if (it == "sleep") error else null }
        vm.refresh()
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(sleep, state.model!!.sleep.cardOrNull)
        assertEquals(error, state.error)
        assertFalse(state.isRefreshing)
        vm.finish()
    }

    @Test
    fun aFailedCardWithNothingCachedShowsItsFailureAndRetriesOnItsOwn() = runTest(dispatcher) {
        val repo = GatedRepo()
        val error = GarminException.Http(500, "hrv")
        repo.failing = { if (it == "hrv" || it == "days") error else null }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val failed = vm.state.value
        assertEquals(CardLoad.Failed(error), failed.model!!.recovery)
        assertEquals(listOf("recovery"), failed.model.failedCards)
        assertNotNull(failed.model.sleep.cardOrNull)
        // The card says it failed; no snackbar on an automatic load.
        assertNull(failed.error)
        // Retry: only the Recovery card reloads (its skeleton meanwhile).
        repo.failing = { null }
        repo.holds = { name, _ -> name == "hrv" }
        val before = repo.fake.network.size
        vm.retry(SnapshotCardKind.RECOVERY)
        advanceUntilIdle()
        assertEquals(CardLoad.Loading, vm.state.value.model!!.recovery)
        repo.release()
        advanceUntilIdle()
        val retried = vm.state.value.model!!
        assertNotNull(retried.recovery.cardOrNull)
        assertTrue(retried.failedCards.isEmpty())
        val sent = repo.fake.network.drop(before)
        assertTrue(sent.toString(), sent.isNotEmpty())
        val recoveryOnly = sent.all { it.startsWith("hrvs/") || it.startsWith("summaries/") }
        assertTrue(sent.toString(), recoveryOnly)
        vm.finish()
    }

    @Test
    fun aFailedWeightCardRetriesOnItsOwn() = runTest(dispatcher) {
        val fake = FakeGarminRepository()
        fake.weightError = GarminException.Network(IOException("offline"))
        val vm = viewModel(fake)
        advanceUntilIdle()
        assertEquals(WeightState.Failed, vm.state.value.model!!.weight!!.state)
        fake.weightError = null
        fake.weights = listOf(weighIn("2026-12-03", 80.2))
        vm.retry(SnapshotCardKind.WEIGHT)
        advanceUntilIdle()
        assertEquals(80.2, vm.state.value.model!!.weight!!.latest!!.kg, 1e-9)
        vm.finish()
    }

    @Test
    fun aFailedWeightReloadOnPullKeepsTheCardAndReportsTheError() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.fake.weights = listOf(weighIn("2026-12-03", 80.2))
        val vm = viewModel(repo)
        advanceUntilIdle()
        val error = GarminException.Http(500, "weight")
        repo.failing = { if (it == "weight") error else null }
        vm.refresh()
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(80.2, state.model!!.weight!!.latest!!.kg, 1e-9)
        assertEquals(error, state.error)
        vm.finish()
    }

    @Test
    fun theBackFillUpdatesEachCardOnItsOwn() = runTest(dispatcher) {
        val repo = GatedRepo()
        // The back-fill's older chunks of HRV never answer; its sleep chunk comes first.
        val firstPaint = SnapshotRequests.firstPaint(SnapshotWindow.MONTHS, today)
        repo.holds = { name, range ->
            name == "hrv" && range != null && range.endInclusive < firstPaint.start
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val model = vm.state.value.model!!
        // The sleep chart has an older month, the HRV chart only the first-paint ones.
        val sleepPoints = model.sleep.cardOrNull!!.chart.points
        val hrvPoints = model.recovery.cardOrNull!!.hrv!!.chart.points
        assertTrue(sleepPoints.first().date < firstPaint.start.withDayOfMonth(1))
        val hrvStart = SnapshotRequests.firstPaintHrv(SnapshotWindow.MONTHS, today).start
        assertEquals(hrvStart.withDayOfMonth(1), hrvPoints.first().date)
        vm.finish()
    }

    @Test
    fun aFailedFitnessAgeStillDrawsTheFitnessCard() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.failing = { if (it == "fitnessage") GarminException.Http(500, "fitnessage") else null }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val row = vm.state.value.model!!.fitness.cardOrNull!!
        assertNotNull(row.vo2)
        assertNull(row.fitnessAge)
        vm.finish()
    }

    // ------------------------------------------------------------------ weight

    @Test
    fun theCachedWeightCardShowsWhileGarminAnswers() = runTest(dispatcher) {
        val repo = GatedRepo()
        repo.fake.weightPrevious = weighIn("2026-03-03", 81.4)
        // An earlier visit cached every card.
        warm(repo, SnapshotWindow.MONTHS)
        repo.holds = { name, _ -> name == "weight" }

        val vm = viewModel(repo)
        advanceUntilIdle()
        // Garmin has not answered the weight: the cached cards, not a skeleton.
        val cached = vm.state.value.model!!
        assertTrue(cached.loadingCards.isEmpty())
        assertEquals(WeightState.OutOfDate, cached.weight!!.state)

        repo.fake.weights = listOf(weighIn("2026-12-04", 80.2))
        repo.release()
        advanceUntilIdle()
        val fresh = vm.state.value.model!!.weight!!
        assertEquals(WeighIn(LocalDate.parse("2026-12-04"), 80.2), fresh.latest)
        assertFalse(fresh.outOfDate)
        vm.finish()
    }

    @Test
    fun theWeighInSearchNeverHoldsUpTheOtherCards() = runTest(dispatcher) {
        // Nothing cached, no weigh-in in the loaded days: the search runs, slowly.
        val repo = GatedRepo()
        repo.holds = { name, _ -> name == "block" }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val waiting = vm.state.value.model!!
        assertEquals(listOf("weight"), waiting.loadingCards)
        // The search finds a weigh-in from last year.
        val old = weighIn("2025-06-10", 79.0)
        repo.fake.weights = listOf(old)
        repo.release()
        advanceUntilIdle()
        val card = vm.state.value.model!!.weight!!
        assertEquals(WeighIn(LocalDate.parse("2025-06-10"), 79.0), card.latest)
        assertEquals(WeightState.OutOfDate, card.state)
        vm.finish()
    }

    @Test
    fun noWeightRequestWhileShowWeightIsOff() = runTest(dispatcher) {
        val fake = FakeGarminRepository()
        val show = MutableStateFlow(false)
        val vm = viewModel(fake, show)
        advanceUntilIdle()
        assertNull(vm.state.value.model!!.weight)
        assertTrue(fake.network.none { it.startsWith("weight/") })
        // Turned on: the Weight card loads now.
        show.value = true
        advanceUntilIdle()
        assertTrue(fake.network.any { it.startsWith("weight/") })
        assertEquals(WeightState.None, vm.state.value.model!!.weight!!.state)
        vm.finish()
    }

    @Test
    fun noWeighInInTheLookBackIsNone() = runTest(dispatcher) {
        val vm = viewModel(FakeGarminRepository())
        advanceUntilIdle()
        assertEquals(WeightState.None, vm.state.value.model!!.weight!!.state)
        vm.finish()
    }

    @Test
    fun aFailedWeightRequestIsCouldNotLoadNotNeverWeighed() = runTest(dispatcher) {
        val fake = FakeGarminRepository()
        fake.weightError = GarminException.Network(IOException("offline"))
        val vm = viewModel(fake)
        advanceUntilIdle()
        val model = vm.state.value.model!!
        val card = model.weight!!
        assertEquals(WeightState.Failed, card.state)
        assertNull(card.latest)
        assertFalse(card.hint)
        // The other cards are drawn: only the Weight card says it could not load.
        assertTrue(model.loadingCards.isEmpty())
        vm.finish()
    }
}
