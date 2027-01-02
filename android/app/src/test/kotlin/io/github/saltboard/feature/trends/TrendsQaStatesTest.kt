// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.QaValues
import io.github.saltboard.qa.SyntheticAccount
import io.github.saltboard.qa.SyntheticGarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.MainDispatcherRule
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
 * Trends in the states the QA screenshots job renders them in (#144), with the real
 * ViewModel over the job's synthetic repository: the `partly-loaded-period` data set loading and
 * offline, and the `failed` state.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TrendsQaStatesTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val now = LocalDateTime.parse("2026-12-03T12:00:00")

    private fun viewModel(
        period: TrendsPeriod,
        state: QaState,
        set: QaDataSet,
        now: LocalDateTime = this.now,
        values: QaValues = QaValues.NONE,
    ) = TrendsViewModel(
        period,
        SyntheticGarminRepository(
            SyntheticAccount(set, now, ZoneId.of("UTC"), values = values),
            state,
        ),
        clock = FakeClock({ now.toLocalDate() }),
        compute = dispatcher,
    )

    /** The three weeks that docs/qa-screenshots.md names for the Intensity tile. */
    @Test
    fun theWeekCanHaveVigorousMinutesNoneAndUnknownOnes() = runTest(dispatcher) {
        suspend fun vigorous(set: QaDataSet, now: LocalDateTime, values: String = ""): Int? {
            val vm = viewModel(
                TrendsPeriod.Week,
                QaState.Loaded,
                set,
                now,
                QaValues.parse(values),
            )
            advanceUntilIdle()
            val intensity = vm.state.value.content.data!!.intensity
            assertNotNull(intensity.total)
            return intensity.vigorous
        }
        val saturday = LocalDateTime.parse("2026-12-26T15:42:00")
        assertTrue(vigorous(QaDataSet.TypicalDay, saturday)!! > 0)
        assertEquals(0, vigorous(QaDataSet.TypicalDay, saturday, "intensity_vigorous=0"))
        assertNull(vigorous(QaDataSet.UnknownParts, saturday))
        // The day without its parts is the Friday: until it is over, the week knows them all.
        assertNotNull(vigorous(QaDataSet.UnknownParts, saturday.minusDays(1)))
    }

    @Test
    fun partlyLoadedPeriodKeepsOnlySleepAndHrvLoading() = runTest(dispatcher) {
        for (period in TrendsPeriod.entries) {
            val vm = viewModel(period, QaState.Loaded, QaDataSet.PartlyLoadedPeriod)
            advanceUntilIdle()
            val s = vm.state.value.content.data!!
            assertFalse(s.failed.any)
            assertTrue(s.showsSkeleton(TrendsInput.Sleep))
            assertTrue(s.showsSkeleton(TrendsInput.Hrv))
            assertFalse(s.showsSkeleton(TrendsInput.Days))
            assertFalse(s.showsSkeleton(TrendsInput.Activities))
            assertNotNull(s.steps.headline)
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
            assertFalse(s.showsSkeleton(TrendsInput.Sleep))
            assertFalse(s.showsSkeleton(TrendsInput.Hrv))
            for (card in listOf(TrendsCard.Sleep, TrendsCard.Heart)) {
                assertTrue(card.name, s.shows(card, unreachable = false))
            }
            assertNotNull(s.steps.headline)
            // The nights of the period before failed too: nothing compares with them.
            assertTrue(s.changes?.rows.orEmpty().none { it.kind == ComparedKind.Sleep })
            assertFalse(s.changesPending)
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
            for (card in TrendsCard.entries) {
                assertFalse(card.name, s.shows(card, unreachable = hint!!.isError))
            }
        }
    }
}
