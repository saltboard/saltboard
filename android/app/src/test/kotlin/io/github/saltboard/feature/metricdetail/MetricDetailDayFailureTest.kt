// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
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
        assertFalse("no skeleton for a quiet request", vm.state.value.dayLoading)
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
