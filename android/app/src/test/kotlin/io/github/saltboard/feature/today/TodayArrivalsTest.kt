// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.MainDispatcherRule
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * What Today shows does not depend on how its parts arrive: in which order, late, failed, or a
 * second time from the cache. Seen from outside, through the state of the screen (virtual time,
 * synthetic values).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayArrivalsTest {
    private val dispatcher = StandardTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-03")

    /** A settled day, so no other request than those of its parts is made. */
    private val day = LocalDate.parse("2026-11-20")
    private val broken = GarminException.Http(500, "/synthetic")
    private val busy = GarminException.Http(503, "/synthetic")

    /** The requests behind the cards of [date]. */
    private fun keysOf(date: LocalDate): List<String> {
        val range = DateRange.day(date)
        val context = ScreenRequests.dayContext(date)
        return listOf(
            "summary/$date",
            "sleep/$date",
            "hrv/$date",
            "hr/$date",
            "bb/$range",
            "activities/0/100/$range/null",
            "maxmet/$range",
            "summaries/$context",
            "sleeps/$context",
        )
    }

    private fun repository(date: LocalDate = day) = FakeGarminRepository().apply {
        answers["summary/$date"] = DailySummary(totalSteps = 1_000, includesWellnessData = true)
        answers["sleep/$date"] = DailySleep(calendarDate = "$date", sleepTimeSeconds = 27_000)
        answers["hrv/$date"] = HrvDay(hrvSummary = HrvSummary(lastNightAvg = 40))
    }

    private fun viewModel(repo: FakeGarminRepository, date: LocalDate = day) = TodayViewModel(
        repo,
        FakeOutings(),
        initialDate = date,
        clock = FakeClock({ today }),
        compute = dispatcher,
    )

    private fun FakeGarminRepository.hold(keys: List<String>) =
        keys.forEach { held[it] = CompletableDeferred() }

    /** Lets the held requests arrive in the order of [keys], each one shown before the next. */
    private fun TestScope.release(repo: FakeGarminRepository, keys: List<String>) {
        for (key in keys) {
            repo.held.remove(key)!!.complete(Unit)
            advanceUntilIdle()
        }
    }

    @Test
    fun theOrderOfArrivalDoesNotMatter() = runTest(dispatcher) {
        val keys = keysOf(day)
        val states = listOf(keys, keys.reversed(), keys.drop(4) + keys.take(4)).map { order ->
            val repo = repository()
            repo.ageOf = { key -> 1_000L + keys.indexOf(key) }
            repo.hold(keys)
            val vm = viewModel(repo)
            advanceUntilIdle()
            assertNull(vm.state.value.content.data)
            release(repo, order)
            assertEquals(keys.toSet(), repo.network.toSet())
            vm.state.value
        }
        val shown = states.first().content.data!!
        assertEquals(1_000, shown.steps.count)
        assertEquals(40, shown.vitals.hrv?.lastNight)
        assertTrue(shown.loading.isEmpty())
        assertEquals(1_000L, states.first().updatedAtMillis)
        for (state in states) assertEquals(states.first(), state)
    }

    @Test
    fun aPullReportsTheFailureThatArrivesFirst() = runTest(dispatcher) {
        val repo = repository(today)
        val vm = viewModel(repo, today)
        advanceUntilIdle()
        val keys = listOf("hrv/$today", "summary/$today")
        repo.errors += keys.zip(listOf(busy, broken))
        for (order in listOf(keys, keys.reversed())) {
            repo.hold(keys)
            vm.refresh()
            advanceUntilIdle()
            release(repo, order)
            val content = vm.state.value.content
            assertEquals(repo.errors[order.first()], content.error)
            assertEquals(1_000, content.data!!.steps.count)
            assertEquals(40, content.data!!.vitals.hrv?.lastNight)
        }
    }

    @Test
    fun aFirstLoadReportsTheFirstFailedCardOfThePage() = runTest(dispatcher) {
        val repo = repository()
        val keys = listOf("hrv/$day", "summary/$day")
        repo.errors += keys.zip(listOf(busy, broken))
        repo.hold(keys)
        val vm = viewModel(repo)
        advanceUntilIdle()
        release(repo, keys)
        assertEquals(broken, vm.state.value.content.error)
        assertTrue(vm.state.value.content.data!!.vitals.failed)
    }

    @Test
    fun aLostLoginLeavesWhatHasArrived() = runTest(dispatcher) {
        val repo = repository()
        val keys = listOf("summary/$day")
        repo.errors += keys.first() to GarminException.InvalidApiKey(401)
        repo.hold(keys)
        val vm = viewModel(repo)
        advanceUntilIdle()
        val before = vm.state.value.content.data!!
        release(repo, keys)
        assertNull(vm.state.value.content.error)
        assertEquals(before, vm.state.value.content.data)
        assertTrue(DayTile.Steps in before.loading)
    }

    /** A day dropped from memory is read from the cache again, with its age, without a request. */
    @Test
    fun aDayDroppedFromMemoryComesBackFromTheCache() = runTest(dispatcher) {
        val repo = repository()
        repo.ageOf = { key -> 7_000L.takeIf { key == "hrv/$day" } }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val shown = vm.state.value.content.data
        for (back in 1L..12L) {
            vm.showDate(day.minusDays(back))
            advanceUntilIdle()
        }
        val asked = repo.network.size
        vm.showDate(day)
        assertTrue("dropped", vm.state.value.content.isLoading)
        assertNull(vm.state.value.updatedAtMillis)
        runCurrent()
        assertFalse(vm.state.value.content.isLoading)
        assertEquals(shown, vm.state.value.content.data)
        assertEquals(7_000L, vm.state.value.updatedAtMillis)
        advanceUntilIdle()
        assertEquals(asked, repo.network.size)
    }

    /** The page is as old as its oldest live part; a failed refresh does not make a part newer. */
    @Test
    fun theAgeOfThePageIsThatOfItsOldestLivePart() = runTest(dispatcher) {
        val repo = repository(today)
        val context = "summaries/${ScreenRequests.dayContext(today)}"
        val ages = mutableMapOf("summary/$today" to 5_000L, "hrv/$today" to 3_000L, context to 1L)
        repo.ageOf = { ages[it] }
        val vm = viewModel(repo, today)
        advanceUntilIdle()
        assertEquals("the context counts", 1L, vm.state.value.updatedAtMillis)

        ages[context] = 9_000L
        ages["summary/$today"] = 9_000L
        ages["hrv/$today"] = 8_000L
        repo.errors["hrv/$today"] = broken
        vm.refresh()
        advanceUntilIdle()
        assertEquals("the HRV on hand", 3_000L, vm.state.value.updatedAtMillis)

        repo.errors.clear()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(8_000L, vm.state.value.updatedAtMillis)

        ages.clear()
        vm.refresh()
        advanceUntilIdle()
        assertNull("all final", vm.state.value.updatedAtMillis)
    }
}
