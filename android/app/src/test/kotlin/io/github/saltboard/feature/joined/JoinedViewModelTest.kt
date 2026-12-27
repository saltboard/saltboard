// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsEdit
import io.github.saltboard.data.model.OutingsNotice
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PartState
import io.github.saltboard.testing.FakeActivityExtras
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** The joined view follows the joins and loads every part on its own. Made-up data. */
@OptIn(ExperimentalCoroutinesApi::class)
class JoinedViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val offline = GarminException.Network(IOException("offline"))

    /** Sessions of 45 min at 08:00, 09:15 and 16:00. */
    private class Repo : GarminRepository by FakeGarminRepository() {
        val starts = mapOf(1L to "08:00", 2L to "09:15", 3L to "16:00")
        val listed = starts.keys.toMutableSet()
        val errors = mutableMapOf<Long, GarminException>()
        val refreshed = mutableListOf<Long>()
        var listError: GarminException? = null

        /** The pages of the activity index on the phone. */
        var pages: List<ActivityListItem> = emptyList()

        override suspend fun activities(
            start: Int,
            limit: Int,
            range: DateRange?,
            activityType: String?,
            refresh: Boolean,
        ): List<ActivityListItem> = pages.drop(start).take(limit)

        private fun of(id: Long) =
            JoinedTestSessions.activity(id, "2031-03-05T${starts.getValue(id)}")

        override suspend fun activity(id: Long, refresh: Boolean): Activity? {
            if (refresh) refreshed += id
            errors[id]?.let { throw it }
            return of(id)
        }

        override suspend fun activityDetails(id: Long, refresh: Boolean): ActivityDetails? = null

        override suspend fun activitiesIn(
            range: DateRange,
            refresh: Boolean,
        ): List<ActivityListItem> {
            listError?.let { throw it }
            return listed.sortedDescending().map { JoinedTestSessions.listed(of(it)) }
        }
    }

    private val repo = Repo()
    private val outings = FakeOutings(Outings().join(listOf(1, 2)))
    private val extras = FakeActivityExtras { id -> file(id) }

    private fun file(id: Long) = FitFileResult.Loaded(
        JoinedTestSessions.file(
            "2031-03-05T${repo.starts.getValue(id)}",
            count = id.toInt(),
            longest = 100.0 * id,
            speed = 5.0,
        ),
    )

    private fun TestScope.open(id: Long = 1L) =
        JoinedViewModel(id, repo, extras, outings, compute = dispatcher)
            .also { advanceUntilIdle() }

    private val JoinedViewModel.waves get() = state.value.ui?.whole?.first()?.metric?.number
    private val JoinedViewModel.states get() = state.value.ui?.parts?.map { it.state }

    @Test
    fun everyPartOpensTheSameView() = runTest(dispatcher) {
        listOf(1L, 2L).forEach { id ->
            val vm = open(id)
            assertEquals("3", vm.waves)
            assertEquals(listOf(1L, 2L), vm.state.value.ui?.parts?.map { it.id })
            assertEquals(listOf(3L), vm.state.value.addable.map { it.activityId })
            assertNull(vm.state.value.end)
        }
    }

    /** The numbers do not wait for the largest download, nor one part for another. */
    @Test
    fun aSlowFileHoldsUpOnlyWhatComesFromIt() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        extras.result = { id ->
            if (id == 2L) gate.await()
            file(id)
        }
        val vm = open()
        assertEquals(listOf(PartState.Ready, PartState.Loading), vm.states)
        assertEquals(NO_VALUE, vm.waves)
        val distance = vm.state.value.ui?.whole?.get(2)?.metric?.number
        assertEquals("12.00", distance)
        assertNull("nothing failed", vm.state.value.ui?.missingPart)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("3", vm.waves)
    }

    @Test
    fun offlineAPartWithoutItsFileIsNamedAndComesOnRetry() = runTest(dispatcher) {
        extras.result = { id -> if (id == 2L) throw offline else file(id) }
        val vm = open()
        assertEquals(1, vm.state.value.ui?.missingPart)
        assertEquals("offline never ends an outing", listOf(1L, 2L), outings.stored.partsOf(1))

        extras.result = { id -> file(id) }
        vm.retryParts()
        advanceUntilIdle()
        assertNull(vm.state.value.ui?.missingPart)
        assertEquals("3", vm.waves)
    }

    /** Joined offline from the list, never opened: what the list knows is shown and adds up. */
    @Test
    fun offlineTheRowsOfTheListStandInForParts() = runTest(dispatcher) {
        listOf(1L, 2L).forEach { repo.errors[it] = offline }
        repo.listError = offline
        repo.pages = listOf(2L, 1L).map { id ->
            JoinedTestSessions.listed(
                JoinedTestSessions.activity(id, "2031-03-05T${repo.starts.getValue(id)}"),
            )
        }
        val ui = checkNotNull(open().state.value.ui)
        assertEquals(listOf(PartState.Missing, PartState.Missing), ui.parts.map { it.state })
        assertEquals("wakesurfing", ui.typeKey)
        assertEquals(4_800.0, ui.totals.durationSeconds!!, 0.0)
        assertEquals(1_800.0, ui.breaks.single().seconds, 0.0)
    }

    /** Retry keeps what is shown: only what comes from the file waits. */
    @Test
    fun retryKeepsThePartOnScreen() = runTest(dispatcher) {
        extras.result = { id -> if (id == 2L) throw offline else file(id) }
        val vm = open()
        val gate = CompletableDeferred<Unit>()
        extras.result = { id ->
            gate.await()
            file(id)
        }
        vm.retryParts()
        advanceUntilIdle()
        assertEquals(listOf(PartState.Ready, PartState.Loading), vm.states)
        assertEquals("12.00", vm.state.value.ui?.whole?.get(2)?.metric?.number)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("3", vm.waves)
    }

    /** Coming back to the screen is a retry too, and asks for nothing that is there. */
    @Test
    fun returningLoadsOnlyWhatIsMissing() = runTest(dispatcher) {
        extras.result = { id -> if (id == 2L) throw offline else file(id) }
        val vm = open()
        extras.result = { id -> file(id) }
        extras.loads.clear()
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(listOf(2L), extras.loads.map { it.first })
        assertEquals(emptyList<Long>(), repo.refreshed)
    }

    @Test
    fun separatingEndsTheViewAndUndoIsLeftToTheScreenBefore() = runTest(dispatcher) {
        val vm = open()
        vm.separate()
        advanceUntilIdle()
        assertEquals(JoinedEnd.Separated, vm.state.value.end)
        assertEquals(Outings().keepApart(listOf(1, 2)), outings.stored)
        val notice = outings.notice.value as OutingsNotice.Done
        assertEquals(OutingsEdit.Separated, notice.change.edit)

        vm.sessionEdits.undo(notice.change)
        advanceUntilIdle()
        assertEquals(Outings().join(listOf(1, 2)), outings.stored)
    }

    /** The Share screen on top can separate them: this view goes with it. */
    @Test
    fun separatedOnAnotherScreenItEndsToo() = runTest(dispatcher) {
        val vm = open()
        outings.stored = Outings()
        advanceUntilIdle()
        assertEquals(JoinedEnd.Separated, vm.state.value.end)
        // Undo there, before the way back: the view stays.
        outings.stored = Outings().join(listOf(1, 2))
        advanceUntilIdle()
        assertNull(vm.state.value.end)
    }

    @Test
    fun joiningAThirdByHandAddsAPart() = runTest(dispatcher) {
        val vm = open()
        vm.joinWith(3L)
        advanceUntilIdle()
        assertEquals(3, vm.state.value.ui?.parts?.size)
        assertEquals("6", vm.waves)
        assertEquals(emptyList<ActivityListItem>(), vm.state.value.addable)
        // Undo goes back to the two, and the view stays.
        val notice = outings.notice.value as OutingsNotice.Done
        vm.sessionEdits.undo(notice.change)
        advanceUntilIdle()
        assertEquals("3", vm.waves)
        assertNull(vm.state.value.end)
    }

    /** A list without a part makes the app ask; only the 404 takes it out, whichever was opened. */
    @Test
    fun aDeletedPartLeavesAndTheLastOneOpensAlone() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(1, 2, 3))
        repo.errors[1L] = GarminException.NotFound("activity/1")
        repo.listed -= 1L
        val vm = open(1L)
        assertEquals(listOf(2L, 3L), vm.state.value.ui?.parts?.map { it.id })
        assertNull(vm.state.value.end)
        assertEquals(listOf(2L, 3L), outings.stored.partsOf(2))

        repo.errors[3L] = GarminException.NotFound("activity/3")
        vm.refresh()
        advanceUntilIdle()
        assertEquals(JoinedEnd.OneLeft(2L), vm.state.value.end)
        assertEquals(Outings(), outings.stored)
    }

    @Test
    fun aRateLimitOnTheListTakesNothingAway() = runTest(dispatcher) {
        repo.listError = GarminException.RateLimited(60)
        val vm = open()
        assertEquals("3", vm.waves)
        assertEquals(emptyList<Long>(), repo.refreshed)
        assertNotNull(vm.state.value.ui)
    }

    /** The parts stay, and the screen says why they are not new. */
    @Test
    fun aFailedPullIsReportedAndKeepsTheParts() = runTest(dispatcher) {
        val vm = open()
        val busy = GarminException.RateLimited(60)
        repo.errors[2L] = busy
        vm.refresh()
        advanceUntilIdle()
        assertEquals(busy, vm.state.value.refreshError)
        assertEquals(listOf(PartState.Ready, PartState.Ready), vm.states)
        assertFalse(vm.state.value.isRefreshing)

        repo.errors.clear()
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.state.value.refreshError)
    }

    /** The card of the missing part is there before the failure is reported: it says it already. */
    @Test
    fun aFailedPullIsReportedOnlyOnceTheMissingPartIsNamed() = runTest(dispatcher) {
        repo.errors[2L] = offline
        val slow = StandardTestDispatcher(testScheduler)
        val vm = JoinedViewModel(1L, repo, extras, outings, compute = slow)
        advanceUntilIdle()
        val states = mutableListOf<JoinedUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }

        vm.refresh()
        advanceUntilIdle()
        val reported = states.filter { it.refreshError != null }
        assertEquals(offline, reported.last().refreshError)
        assertEquals(setOf<Int?>(1), reported.map { it.ui?.missingPart }.toSet())
        assertFalse(vm.state.value.isRefreshing)
    }

    /** Opened again after a restart, when the sessions are no longer joined. */
    @Test
    fun withoutAJoinThereIsNothingToShow() = runTest(dispatcher) {
        outings.stored = Outings()
        assertEquals(JoinedEnd.Separated, open().state.value.end)
        assertEquals(emptyList<Pair<Long, Boolean>>(), extras.loads)
    }
}
