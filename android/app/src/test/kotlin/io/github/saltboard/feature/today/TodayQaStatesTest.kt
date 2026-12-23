// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticAccount
import io.github.saltboard.qa.SyntheticGarminRepository
import io.github.saltboard.testing.FakeClock
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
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

    private fun viewModel(state: QaState): TodayViewModel {
        val account = SyntheticAccount(QaDataSet.TypicalDay, now, ZoneId.of("UTC"))
        return TodayViewModel(
            SyntheticGarminRepository(account, state),
            clock = FakeClock({ today }),
            compute = dispatcher,
        )
    }

    @Test
    fun aColdStartShowsTheDayWhileItsRefreshIsInFlight() = runTest(dispatcher) {
        val vm = viewModel(QaState.ColdStart)
        advanceUntilIdle()
        val content = vm.state.value.content
        val seen = "shown ${content.data != null}, hero loading ${content.data?.heroLoading}, " +
            "refreshing ${content.isRefreshing}, error ${content.error}"
        assertEquals("shown true, hero loading false, refreshing true, error null", seen)
    }
}
