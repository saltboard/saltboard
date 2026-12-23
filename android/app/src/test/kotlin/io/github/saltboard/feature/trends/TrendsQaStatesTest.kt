// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticAccount
import io.github.saltboard.qa.SyntheticGarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.HeldDispatcher
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
 * Week and Month in the states the QA screenshots job renders them in (#144), with the real
 * ViewModel over the job's synthetic repository: the `partly-loaded-period` data set loading and
 * offline, and the `failed` state.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsQaStatesTest {
    private val dispatcher = StandardTestDispatcher()
    private val now = LocalDateTime.parse("2026-12-03T12:00:00")
    private val today = now.toLocalDate()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(period: TrendsPeriod, state: QaState, set: QaDataSet) = TrendsViewModel(
        period,
        SyntheticGarminRepository(SyntheticAccount(set, now, ZoneId.of("UTC")), state),
        clock = FakeClock({ today }),
        compute = dispatcher,
    )

    @Test
    fun partlyLoadedPeriodKeepsOnlySleepAndHrvLoading() = runTest(dispatcher) {
        for (period in TrendsPeriod.entries) {
            val vm = viewModel(period, QaState.Loaded, QaDataSet.PartlyLoadedPeriod)
            advanceUntilIdle()
            val s = vm.state.value.content.data!!
            assertFalse(s.failed.any)
            assertTrue(s.showsSkeleton(TrendsCardKind.Sleep))
            assertTrue(s.showsSkeleton(TrendsCardKind.Hrv))
            assertFalse(s.showsSkeleton(TrendsCardKind.Steps))
            assertFalse(s.showsSkeleton(TrendsCardKind.Totals))
            assertNotNull(s.steps.dailyAverage)
        }
    }

    @Test
    fun partlyLoadedPeriodOfflineFailsOnlySleepAndHrv() = runTest(dispatcher) {
        for (period in TrendsPeriod.entries) {
            val vm = viewModel(period, QaState.Offline, QaDataSet.PartlyLoadedPeriod)
            advanceUntilIdle()
            val state = vm.state.value
            val s = state.content.data!!
            assertTrue(state.offline)
            assertEquals(listOf(TrendsInput.Sleep, TrendsInput.Hrv), s.failed.inputs)
            assertTrue(s.failed.error is GarminException.Network)
            assertNull(PeriodHint.of(state))
            for (kind in listOf(TrendsCardKind.Sleep, TrendsCardKind.Hrv)) {
                assertTrue(kind.name, s.cardFailed(kind))
                assertFalse(kind.name, s.showsSkeleton(kind))
                assertFalse(kind.name, s.leftOut(kind, unreachable = false))
            }
            assertFalse(s.cardFailed(TrendsCardKind.Steps))
            assertFalse(s.cardFailed(TrendsCardKind.Totals))
            assertNotNull(s.steps.dailyAverage)
            // The comparison period's sleep failed too: no change line against it.
            assertNull(s.sleep.durationChange)
            assertFalse(s.sleep.changePending)
        }
    }

    /** As on Today (`TodayQaStatesTest`): an old weigh-in found during the first build. */
    @Test
    fun anOldWeighInFoundDuringTheFirstBuildKeepsTheRefreshBar() = runTest(dispatcher) {
        for (period in TrendsPeriod.entries) {
            val builds = HeldDispatcher()
            val showWeight = MutableStateFlow(false)
            val account = SyntheticAccount(QaDataSet.WeighInYearsBack, now, ZoneId.of("UTC"))
            val vm = TrendsViewModel(
                period,
                SyntheticGarminRepository(account, QaState.ColdStart),
                clock = FakeClock({ today }),
                compute = builds,
                showWeight = showWeight,
            )
            runCurrent()
            assertEquals("the first build waits", 1, builds.waiting)
            showWeight.value = true
            runCurrent()
            assertEquals("the build with the weigh-in waits too", 2, builds.waiting)
            while (builds.waiting > 0) {
                builds.runAll()
                runCurrent()
            }
            assertNotNull(vm.state.value.content.data)
            assertTrue(vm.state.value.content.isRefreshing)
        }
    }

    @Test
    fun failedStateShowsTheHintCardAndNoZeros() = runTest(dispatcher) {
        for (period in TrendsPeriod.entries) {
            val vm = viewModel(period, QaState.Failed, QaDataSet.TypicalDay)
            advanceUntilIdle()
            val state = vm.state.value
            val s = state.content.data!!
            assertEquals(TrendsInput.own, s.failed.inputs)
            val hint = PeriodHint.of(state)
            assertEquals(PeriodHint.Failed, hint)
            for (kind in TrendsCardKind.entries) {
                assertTrue(kind.name, s.cardFailed(kind))
                assertTrue(kind.name, s.leftOut(kind, unreachable = hint!!.isError))
            }
            assertTrue(s.insights.isEmpty())
        }
    }
}
