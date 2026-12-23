// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.model.Outings
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticAccount
import io.github.saltboard.qa.SyntheticGarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.HeldDispatcher
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Today in the states the QA screenshots job renders it in, with the real ViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayQaStatesTest {
    private val dispatcher = StandardTestDispatcher()
    private val now = LocalDateTime.parse("2026-12-03T12:00:00")
    private val today = now.toLocalDate()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        state: QaState,
        set: QaDataSet = QaDataSet.TypicalDay,
        compute: CoroutineDispatcher = dispatcher,
        showWeight: Flow<Boolean> = flowOf(true),
        outings: FakeOutings = FakeOutings(),
    ) = TodayViewModel(
        SyntheticGarminRepository(SyntheticAccount(set, now, ZoneId.of("UTC")), state),
        outings,
        clock = FakeClock({ today }),
        compute = compute,
        showWeight = showWeight,
    )

    @Test
    fun aColdStartShowsTheDayWhileItsRefreshIsInFlight() = runTest(dispatcher) {
        val vm = viewModel(QaState.ColdStart)
        advanceUntilIdle()
        val content = vm.state.value.content
        val seen = "shown ${content.data != null}, hero loading ${content.data?.heroLoading}, " +
            "refreshing ${content.isRefreshing}, error ${content.error}"
        assertEquals("shown true, hero loading false, refreshing true, error null", seen)
    }

    /**
     * The search for an old weigh-in answers from the cache while the day's first model is still
     * being built: the model with the weigh-in shows the day first, and still says that the
     * refresh runs.
     */
    @Test
    fun anOldWeighInFoundDuringTheFirstBuildKeepsTheRefreshBar() = runTest(dispatcher) {
        val builds = HeldDispatcher()
        val showWeight = MutableStateFlow(false)
        val vm = viewModel(QaState.ColdStart, QaDataSet.WeighInYearsBack, builds, showWeight)
        runCurrent()
        assertEquals("the first build waits", 1, builds.waiting)
        showWeight.value = true
        runCurrent()
        assertEquals("the build with the weigh-in waits too", 2, builds.waiting)
        assertNull(vm.state.value.content.data)
        while (builds.waiting > 0) {
            builds.runAll()
            runCurrent()
        }
        assertNotNull(vm.state.value.content.data)
        assertTrue(vm.state.value.content.isRefreshing)
    }

    /**
     * The joined sessions are read while the day's first model is still being built: the model
     * with them replaces it, and still says that the refresh runs.
     */
    @Test
    fun joinsReadDuringTheFirstBuildKeepTheRefreshBar() = runTest(dispatcher) {
        val builds = HeldDispatcher()
        val outings = FakeOutings()
        val vm = viewModel(QaState.ColdStart, compute = builds, outings = outings)
        runCurrent()
        assertTrue("the first build waits", builds.waiting > 0)
        outings.stored = Outings().join(listOf(1, 2))
        runCurrent()
        assertNull(vm.state.value.content.data)
        while (builds.waiting > 0) {
            builds.runAll()
            runCurrent()
        }
        assertNotNull(vm.state.value.content.data)
        assertTrue(vm.state.value.content.isRefreshing)
    }
}
