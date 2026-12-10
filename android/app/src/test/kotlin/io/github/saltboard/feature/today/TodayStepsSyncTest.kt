// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.repository.DaySnapshot
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.SyncStatus
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Today fetches its summary again after a newer activity (1, 3 and 10 minutes) and says "Steps
 * still syncing" meanwhile (docs/ux-home.md section 5.7).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayStepsSyncTest {
    private val dispatcher = StandardTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")
    private val minute = 60_000L

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Today's summary and activities are scriptable; every forced summary fetch is counted. */
    private class SyncRepository(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var summary = DailySummary(
            calendarDate = "2026-12-05",
            totalSteps = 1_000,
            includesWellnessData = true,
            wellnessEndTimeGmt = "2026-12-05T06:00:00.0",
        )
        var activities = listOf(
            ActivityListItem(
                activityId = 7,
                startTimeGMT = "2026-12-05 06:30:00",
                duration = 1800.0,
            ),
        )
        var summaryRefetches = 0

        override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? {
            if (refresh) summaryRefetches++
            return summary
        }

        override suspend fun activitiesIn(range: DateRange, refresh: Boolean) = activities

        override suspend fun day(date: LocalDate, refresh: Boolean): DaySnapshot =
            fake.day(date, refresh).copy(
                summary = Part.Loaded(summary),
                activities = Part.Loaded(activities),
            )
    }

    private fun TestScope.viewModel(repo: SyncRepository) = TodayViewModel(
        repo,
        clock = { today },
        compute = dispatcher,
    )

    @Test
    fun refetchesUntilTheSummaryCountsTheActivity() = runTest(dispatcher) {
        val repo = SyncRepository()
        val vm = viewModel(repo)
        advanceTimeBy(1_000)
        runCurrent()
        assertTrue(vm.state.value.stepsSyncing)
        assertEquals(0, repo.summaryRefetches)

        // After 1 minute: still behind, the label stays.
        advanceTimeBy(minute)
        runCurrent()
        assertEquals(1, repo.summaryRefetches)
        assertTrue(vm.state.value.stepsSyncing)

        // Garmin catches up before the 3-minute fetch: new steps, label gone, no 10-minute fetch.
        repo.summary =
            repo.summary.copy(totalSteps = 5_000, wellnessEndTimeGmt = "2026-12-05T07:05:00.0")
        advanceTimeBy(2 * minute)
        runCurrent()
        assertEquals(2, repo.summaryRefetches)
        assertFalse(vm.state.value.stepsSyncing)
        assertEquals(5_000, vm.state.value.content.data?.hero?.steps)
        advanceTimeBy(10 * minute)
        runCurrent()
        assertEquals(2, repo.summaryRefetches)
    }

    @Test
    fun givesUpAfterTenMinutesAndHidesTheLabel() = runTest(dispatcher) {
        val repo = SyncRepository()
        val vm = viewModel(repo)
        advanceTimeBy(1_000)
        runCurrent()
        advanceTimeBy(11 * minute)
        runCurrent()
        assertEquals(3, repo.summaryRefetches)
        assertFalse(vm.state.value.stepsSyncing)
        // The same activity never starts it again.
        vm.refresh()
        advanceTimeBy(11 * minute)
        runCurrent()
        assertEquals(3, repo.summaryRefetches)
    }

    @Test
    fun noRequestsInTheCoolDownOrWhileHidden() = runTest(dispatcher) {
        val repo = SyncRepository()
        val vm = viewModel(repo)
        advanceTimeBy(1_000)
        runCurrent()
        repo.fake.syncStatus.value = SyncStatus(rateLimitedUntilMillis = Long.MAX_VALUE)
        advanceTimeBy(2 * minute)
        runCurrent()
        assertEquals(0, repo.summaryRefetches)
        repo.fake.syncStatus.value = SyncStatus()
        vm.onHidden()
        advanceTimeBy(10 * minute)
        runCurrent()
        assertEquals(0, repo.summaryRefetches)
    }

    @Test
    fun summaryThatAlreadyCountsTheActivityNeedsNothing() = runTest(dispatcher) {
        val repo = SyncRepository().apply {
            summary = summary.copy(wellnessEndTimeGmt = "2026-12-05T07:10:00.0")
        }
        val vm = viewModel(repo)
        advanceTimeBy(1_000)
        runCurrent()
        assertFalse(vm.state.value.stepsSyncing)
        advanceTimeBy(11 * minute)
        runCurrent()
        assertEquals(0, repo.summaryRefetches)
    }
}
