// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The Day card when its request fails: a value on screen stays, a first load that fails is asked
 * for again by Retry, a pull and the return to the page, and another day has nothing to do with it.
 * Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MetricDetailDayFailureTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-05")
    private val offline = GarminException.Network(IOException("offline"))
    private val half = DailySummary(restStressPercentage = 50.0, lowStressPercentage = 50.0)
    private val calm = DailySummary(restStressPercentage = 80.0, lowStressPercentage = 20.0)

    private fun viewModel(repo: GarminRepository, metric: DetailMetric = DetailMetric.Stress) =
        MetricDetailViewModel(
            metric,
            today,
            metric.defaultRange,
            repo,
            clock = FakeClock({ today }),
        )

    private val MetricDetailViewModel.rest: Double?
        get() = (state.value.dayChart as? DayChart.StressSplit)?.rest

    @Test
    fun aFirstLoadThatFailsShowsTheFailureOfTheCard() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo().apply { dayError = offline }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(Section.Failed(offline), state.daySection)
        assertTrue(state.showsFailure)
        assertNull("nobody pulled", state.refreshError)
        assertEquals(Section.Loading, state.page(today.minusDays(1)).daySection)
    }

    /** Garmin has nothing for the day: no card, and no failure either. */
    @Test
    fun aDayWithoutDataHasNoCard() = runTest(dispatcher) {
        val vm = viewModel(MetricDetailFakeRepo())
        advanceUntilIdle()
        assertEquals(Section.Hidden, vm.state.value.daySection)
        assertFalse(vm.state.value.showsFailure)
        val steps = viewModel(MetricDetailFakeRepo(), DetailMetric.Steps)
        advanceUntilIdle()
        assertEquals(Section.Hidden, steps.state.value.daySection)
    }

    /** One failure, one card: that of the day asks for both. */
    @Test
    fun aFailedDaySpeaksForAFailedHistory() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo().apply {
            dayError = offline
            historyError = offline
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.state.value.failedChunks > 0)
        assertFalse(vm.state.value.showsPartialHistory)

        // The day comes, the history does not: now its own line says so.
        repo.dayError = null
        repo.summary = half
        vm.retry()
        advanceUntilIdle()
        assertEquals(50.0, vm.rest)
        assertTrue(vm.state.value.showsPartialHistory)

        repo.historyError = null
        vm.retry()
        advanceUntilIdle()
        assertFalse(vm.state.value.showsFailure)
        assertEquals("the day is there", 2, repo.dayCalls)
    }

    /** The history stays on the page: no days are missing, the pull alone is reported. */
    @Test
    fun aFailedPullOfTheHistoryKeepsIt() = runTest(dispatcher) {
        for (metric in listOf(DetailMetric.Steps, DetailMetric.FitnessAge)) {
            val repo = MetricDetailFakeRepo()
            val vm = viewModel(repo, metric)
            advanceUntilIdle()
            val before = vm.state.value
            repo.historyError = offline
            repo.rateLimitedCall = repo.fitnessAgeCalls.size + 2
            vm.refresh()
            advanceUntilIdle()
            val after = vm.state.value
            assertEquals("$metric", 0, after.failedChunks)
            assertFalse("$metric", after.showsFailure)
            assertNotNull("$metric", after.refreshError)
            assertEquals(before.history.primary.keys, after.history.primary.keys)

            repo.historyError = null
            vm.refresh()
            advanceUntilIdle()
            assertNull("$metric", vm.state.value.refreshError)
        }
    }

    /** The history of the evening before does not hold the new day. */
    @Test
    fun afterMidnightTheNewDayIsMissingWhenItCannotBeLoaded() = runTest(dispatcher) {
        var now = today
        val repo = MetricDetailFakeRepo()
        val steps = DetailMetric.Steps
        val clock = FakeClock({ now })
        val vm = MetricDetailViewModel(steps, now, steps.defaultRange, repo, clock = clock)
        advanceUntilIdle()

        now = today.plusDays(1)
        repo.historyError = offline
        vm.goToToday()
        advanceUntilIdle()
        assertEquals(1, vm.state.value.failedChunks)
        assertTrue(vm.state.value.showsPartialHistory)

        repo.historyError = null
        repo.historyCalls.clear()
        vm.refreshIfStale()
        advanceUntilIdle()
        assertTrue(repo.historyCalls.any { it.endInclusive == now })
        assertFalse(vm.state.value.showsFailure)
    }

    /** The history fails first: the day that follows brings no second message. */
    @Test
    fun aFailedPullIsReportedOnce() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo().apply { summary = half }
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.historyError = offline
        repo.dayError = GarminException.RateLimited(30)
        repo.dayGate = CompletableDeferred()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(offline, vm.state.value.reportedError)
        repo.dayGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(offline, vm.state.value.reportedError)
        assertEquals(50.0, vm.rest)
    }

    /** Without a Day card the report waits: when the day fails too, its card says it. */
    @Test
    fun aFailedPullWaitsForTheCardThatFailedBefore() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo().apply { dayError = offline }
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.historyError = offline
        repo.dayGate = CompletableDeferred()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(offline, vm.state.value.refreshError)
        assertNull(vm.state.value.reportedError)
        repo.dayGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(offline, vm.state.value.reportedError)
        assertTrue(vm.state.value.showsFailure)
    }

    @Test
    fun retryAsksForTheDayAgain() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo().apply { dayError = offline }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val history = repo.historyCalls.size

        repo.dayError = null
        repo.summary = half
        vm.retry()
        advanceUntilIdle()
        assertEquals(50.0, vm.rest)
        assertEquals("the history is there", history, repo.historyCalls.size)
        vm.retry()
        advanceUntilIdle()
        assertEquals("nothing is missing any more", 2, repo.dayCalls)
    }

    @Test
    fun returningAsksForTheDayAgain() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo().apply { dayError = GarminException.RateLimited(30) }
        val vm = viewModel(repo)
        advanceUntilIdle()

        repo.dayError = null
        repo.summary = half
        repo.dayGate = CompletableDeferred()
        vm.refreshIfStale()
        advanceUntilIdle()
        assertTrue("the failure stays meanwhile", vm.state.value.daySection is Section.Failed)
        assertTrue(vm.state.value.revalidating)
        repo.dayGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(50.0, vm.rest)
        assertFalse(vm.state.value.revalidating)
    }

    /** The night and the Sleep coach are one answer. */
    @Test
    fun aFailedPullKeepsTheSleepCoach() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        repo.night = decode(
            DailySleep.serializer(),
            """{"calendarDate":"$today","nextSleepNeed":{"actual":440}}""",
        )
        val vm = viewModel(repo, DetailMetric.Sleep)
        advanceUntilIdle()
        repo.dayError = GarminException.RateLimited(30)
        vm.refresh()
        advanceUntilIdle()
        assertEquals(440, vm.state.value.sleepCoach?.needMinutes)
        assertFalse(vm.state.value.dayLoading)
    }

    @Test
    fun anotherDayLoadsAndTheWayBackAsksAgain() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo().apply { dayError = offline }
        val vm = viewModel(repo)
        advanceUntilIdle()

        repo.dayError = null
        repo.summary = half
        vm.previousDay()
        assertTrue(vm.state.value.dayLoading)
        advanceUntilIdle()
        assertEquals(50.0, vm.rest)

        repo.summary = calm
        vm.nextDay()
        assertTrue(vm.state.value.dayLoading)
        advanceUntilIdle()
        assertEquals(80.0, vm.rest)
    }

    /** A day from the cache keeps its age when Garmin does not answer. */
    @Test
    fun aDayFromTheCacheIsAskedForAgainOnReturnWhenItsRefreshFailed() = runTest(dispatcher) {
        val yesterday = today.minusDays(1)
        val key = "summary/$yesterday"
        val fake = FakeGarminRepository()
        val repo = object : GarminRepository by fake {
            override fun isStale(updatedAtMillis: Long?, lastDate: LocalDate) =
                updatedAtMillis != null
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        fake.cached += key
        fake.ageOf = { if (it == key) 1L else null }
        fake.answers[key] = half
        fake.errors[key] = offline
        vm.showDate(yesterday)
        advanceUntilIdle()
        assertEquals(50.0, vm.rest)

        fake.errors.clear()
        fake.answers[key] = calm
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(80.0, vm.rest)
    }

    /** The sample of the shown day comes with the history, which asks for it again. */
    @Test
    fun theFitnessAgeOfTheDayIsAskedForAgain() = runTest(dispatcher) {
        for (again in listOf(MetricDetailViewModel::retry, MetricDetailViewModel::refreshIfStale)) {
            val repo = MetricDetailFakeRepo().apply { rateLimitedCall = 1 }
            val vm = viewModel(repo, DetailMetric.FitnessAge)
            advanceUntilIdle()
            assertNull(vm.state.value.fitnessAges[today])
            again(vm)
            advanceUntilIdle()
            assertTrue(vm.state.value.fitnessAges.isNotEmpty())
            assertEquals(today, vm.state.value.fitnessAges.keys.max())
            assertEquals(0, vm.state.value.failedChunks)
        }
    }
}
