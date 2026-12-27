// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The Welcome card on Trends (docs/ux-empty-states.md section 5): an empty current period
 * without watch data before it asks Garmin once for any activity; a past period never asks.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsViewModelNewUserTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-03")

    private fun TestScope.viewModel(repo: FakeGarminRepository) = TrendsViewModel(
        TrendsPeriod.Week,
        repo,
        clock = FakeClock({ today }),
        compute = dispatcher,
    )

    private fun FakeGarminRepository.activityLookups() =
        network.count { it.startsWith("activities/0/1/") }

    @Test
    fun anEmptyCurrentWeekOfANewUserLooksUpActivitiesOnce() = runTest(dispatcher) {
        // The fake repository has no data at all: no watch data, no activity.
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals(false, state.content.data?.baselineHasData)
        assertEquals(false, state.anyActivityEver)
        assertEquals(
            PeriodHint.Welcome,
            PeriodHint.classify(
                hasSummary = true,
                isEmpty = state.content.data!!.isEmpty,
                isCurrent = state.isCurrent,
                loading = false,
                error = null,
                failedAny = false,
                newUser = PeriodHint.isNewUser(
                    state.content.data?.baselineHasData,
                    state.anyActivityEver,
                ),
            ),
        )
        assertEquals(1, repo.activityLookups())
        // Going back to the same week does not ask again.
        vm.previous()
        advanceUntilIdle()
        vm.showToday()
        advanceUntilIdle()
        assertEquals(1, repo.activityLookups())
    }

    @Test
    fun aPastWeekNeverLooksUpActivities() = runTest(dispatcher) {
        val repo = FakeGarminRepository()
        val vm = viewModel(repo)
        vm.showContaining(DateRange.isoWeek(today).start.minusWeeks(3))
        advanceUntilIdle()
        val before = repo.activityLookups()
        vm.previous()
        advanceUntilIdle()
        assertEquals(before, repo.activityLookups())
        assertNull(vm.state.value.content.error)
    }
}
