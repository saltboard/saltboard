// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsEdit
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PartState
import io.github.saltboard.testing.FakeActivityExtras
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.FakeShareExporter
import io.github.saltboard.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Joining sessions on the Share screen (docs/ux-activity-extras.md 3.5): the offer, "Add session",
 * "Separate" and "Undo", parts that load late, fail or no longer exist. Robolectric for the
 * [Bitmap]; made-up data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class ShareSessionsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val offline = GarminException.Network(IOException("offline"))

    /** Wakesurf sessions of 45 min at 08:00, 09:00 and 10:00, and one at 16:00. */
    private class Repo : GarminRepository by FakeGarminRepository() {
        val starts = mutableMapOf(1L to "08", 2L to "09", 3L to "10", 4L to "16")
        val errors = mutableMapOf<Long, GarminException>()
        val refreshed = mutableListOf<Long>()
        var listError: GarminException? = null

        override suspend fun activity(id: Long, refresh: Boolean): Activity? {
            if (refresh) refreshed += id
            errors[id]?.let { throw it }
            return Activity(
                activityId = id,
                activityName = "Session $id",
                activityTypeDTO = ActivityType(typeKey = "wakesurfing"),
                summaryDTO = ActivitySummary(
                    startTimeLocal = "2031-03-05 ${HOURS.getValue(id)}:00:00",
                    startTimeGMT = "2031-03-05 ${HOURS.getValue(id)}:00:00",
                    duration = 2_400.0,
                    elapsedDuration = 2_700.0,
                ),
            )
        }

        override suspend fun activityDetails(id: Long, refresh: Boolean): ActivityDetails? = null

        override suspend fun activitiesIn(
            range: DateRange,
            refresh: Boolean,
        ): List<ActivityListItem> {
            listError?.let { throw it }
            return starts.map { (id, hour) ->
                ActivityListItem(
                    activityId = id,
                    activityType = ActivityType(typeKey = "wakesurfing"),
                    startTimeLocal = "2031-03-05 $hour:00:00",
                    startTimeGMT = "2031-03-05 $hour:00:00",
                    duration = 2_400.0,
                    elapsedDuration = 2_700.0,
                )
            }
        }

        private companion object {
            val HOURS = mapOf(1L to "08", 2L to "09", 3L to "10", 4L to "16")
        }
    }

    private object NoOptions : ShareOptionsStore {
        override suspend fun load(sport: String): String? = null

        override suspend fun save(sport: String, encoded: String) = Unit

        override suspend fun wipe() = Unit
    }

    private val repo = Repo()
    private val outings = FakeOutings()
    private val exporter = FakeShareExporter()

    /** Session n has n waves. */
    private val extras = FakeActivityExtras { id -> file(id) }

    private fun file(id: Long) = FitFileResult.Loaded(
        ActivityRuns(
            runs = List(id.toInt()) { ActivityRun(it + 1, distanceMeters = 100.0) },
            activeSeconds = 60.0 * id,
        ),
    )

    private fun TestScope.open(id: Long = 1L): ShareViewModel =
        ShareViewModel(id, repo, extras, NoOptions, exporter, outings).also { advanceUntilIdle() }

    private val ShareViewModel.sessions get() = state.value.sessions
    private val ShareViewModel.waves get() = state.value.content?.hero?.number

    @Test
    fun threeInARowAreOfferedAndJoinedWithOneTap() = runTest(dispatcher) {
        val vm = open(id = 2L)
        assertEquals("2", vm.waves)
        assertEquals(3, vm.sessions.offer)
        assertEquals(listOf(1L, 3L, 4L), vm.sessions.addable.map { it.activityId })
        assertFalse(vm.sessions.joined)

        vm.join()
        advanceUntilIdle()
        assertEquals("6", vm.waves)
        assertEquals(3, vm.state.value.content?.parts?.size)
        assertEquals(0, vm.sessions.offer)
        assertEquals(listOf(4L), vm.sessions.addable.map { it.activityId })
        assertEquals(OutingsEdit.Joined, vm.sessions.changed)
        assertFalse(vm.sessions.waiting)
        assertEquals(setOf(1L, 2L, 3L), outings.stored.partsOf(1).toSet())

        vm.undo()
        advanceUntilIdle()
        assertEquals("2", vm.waves)
        assertEquals(3, vm.sessions.offer)
        assertNull(vm.sessions.changed)
        assertEquals(Outings(), outings.stored)
    }

    @Test
    fun aRememberedJoinOpensJoinedFromEveryPart() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(1, 2))
        listOf(1L, 2L).forEach { id ->
            val vm = open(id)
            assertEquals("3", vm.waves)
            // In the order they were recorded, whichever was opened.
            val parts = vm.state.value.content?.parts.orEmpty()
            assertEquals(listOf("1", "2"), parts.map { it.metrics.first().number })
            assertNull(vm.sessions.changed)
            // The third one still follows within the hour.
            assertEquals(3, vm.sessions.offer)
        }
    }

    @Test
    fun aSessionAddedByHandAndSeparatedAgain() = runTest(dispatcher) {
        val vm = open(id = 4L)
        assertEquals(0, vm.sessions.offer)
        vm.addSession(1L)
        advanceUntilIdle()
        assertEquals("5", vm.waves)
        assertTrue(vm.sessions.joined)

        vm.separate()
        advanceUntilIdle()
        assertEquals("4", vm.waves)
        assertEquals(OutingsEdit.Separated, vm.sessions.changed)
        assertEquals(emptyList<Long>(), outings.stored.partsOf(4))

        vm.undo()
        advanceUntilIdle()
        assertEquals("5", vm.waves)
        assertEquals(setOf(1L, 4L), outings.stored.partsOf(4).toSet())
    }

    @Test
    fun aJoinThatCannotBeStoredStillMakesTheImage() = runTest(dispatcher) {
        outings.failure = IOException("disk full")
        val vm = open()
        vm.join()
        advanceUntilIdle()
        assertEquals("6", vm.waves)
        vm.undo()
        advanceUntilIdle()
        assertEquals("1", vm.waves)
    }

    /** The sky of the image does not change under the eyes of the person. */
    @Test
    fun aPartWhoseTimeComesLateLeavesTheLightAsItWas() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(1, 4))
        // No list of the day, so the time of a part comes with the part itself.
        repo.listError = offline
        val gate = CompletableDeferred<Unit>()
        extras.result = { id ->
            if (id == 1L) gate.await()
            file(id)
        }
        val vm = open(id = 4L)
        val light = { vm.state.value.content?.timeOfDay }
        // 16:00 to 16:45, by the clock.
        assertEquals(SceneLight.LowSun, light())
        assertTrue(vm.sessions.waiting)

        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.sessions.waiting)
        assertEquals(SceneLight.LowSun, light())

        // Joined anew it is another image, whose times are known: the middle of 8:00 to 16:45.
        vm.separate()
        advanceUntilIdle()
        assertEquals(SceneLight.LowSun, light())
        vm.addSession(1L)
        advanceUntilIdle()
        assertEquals(SceneLight.HighSun, light())
    }

    /** A part that has not loaded is never left out silently: nothing can be shared meanwhile. */
    @Test
    fun aSlowPartHoldsUpOnlyItselfAndTheExport() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(1, 2))
        val gate = CompletableDeferred<Unit>()
        extras.result = { id ->
            if (id == 2L) gate.await()
            file(id)
        }
        val vm = open()
        val parts = vm.state.value.content?.parts.orEmpty()
        assertEquals(listOf(PartState.Ready, PartState.Loading), parts.map { it.state })
        assertEquals("–", vm.waves)
        assertTrue(vm.sessions.waiting)
        assertNull(vm.sessions.missingPart)
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        vm.export(bitmap, ShareTarget.Pictures)
        assertEquals(0, exporter.saves.size)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals("3", vm.waves)
        assertFalse(vm.sessions.waiting)
        vm.export(bitmap, ShareTarget.Pictures)
        assertEquals(1, exporter.saves.size)
    }

    @Test
    fun aPartWithoutItsFileOfflineIsNamedAndLoadsOnRetry() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(1, 2))
        extras.result = { id -> if (id == 1L) throw offline else file(id) }
        val vm = open(id = 2L)
        assertEquals(1, vm.sessions.missingPart)
        assertTrue(vm.sessions.waiting)
        // Offline never takes a part out of the outing.
        assertEquals(setOf(1L, 2L), outings.stored.partsOf(2).toSet())

        extras.result = { id -> file(id) }
        vm.retryParts()
        advanceUntilIdle()
        assertNull(vm.sessions.missingPart)
        assertEquals("3", vm.waves)
    }

    /** An image of one activity shows less without its file, as before any join. */
    @Test
    fun aSingleActivityWithoutItsFileCanBeShared() = runTest(dispatcher) {
        extras.result = { throw offline }
        val vm = open()
        assertEquals(SessionMetricKind.Duration, vm.state.value.content?.hero?.kind)
        assertFalse(vm.sessions.waiting)
        assertNull(vm.sessions.missingPart)
    }

    @Test
    fun aDeletedPartLeavesTheOutingForGood() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(1, 2, 3))
        repo.errors[3L] = GarminException.NotFound("activity/3")
        repo.starts -= 3L
        val vm = open()
        assertEquals("3", vm.waves)
        assertEquals(2, vm.state.value.content?.parts?.size)
        assertEquals(listOf(1L, 2L), outings.stored.partsOf(1))

        // With one left there is no outing any more.
        repo.errors[2L] = GarminException.NotFound("activity/2")
        repo.starts -= 2L
        val alone = open()
        assertTrue(alone.state.value.content?.parts.orEmpty().isEmpty())
        assertFalse(alone.sessions.joined)
        assertEquals(Outings(), outings.stored)
    }

    /** Only the 404 counts: a list without a part makes the app ask, and a 429 changes nothing. */
    @Test
    fun aPartMissingFromTheListIsAskedForAgain() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(1, 2))
        repo.starts -= 2L
        val vm = open()
        assertEquals(listOf(2L), repo.refreshed)
        assertEquals("3", vm.waves)
        assertEquals(listOf(1L, 2L), outings.stored.partsOf(1))
    }

    /** The day's list from the cache can still have an activity that was deleted since. */
    @Test
    fun aDeletedSessionIsNotOfferedAgain() = runTest(dispatcher) {
        repo.errors[2L] = GarminException.NotFound("activity/2")
        val vm = open()
        assertEquals(3, vm.sessions.offer)
        vm.join()
        advanceUntilIdle()
        assertEquals("4", vm.waves)
        assertFalse(vm.sessions.waiting)
        assertEquals(0, vm.sessions.offer)
        assertEquals(listOf(4L), vm.sessions.addable.map { it.activityId })
        assertEquals(listOf(1L, 3L), outings.stored.partsOf(1))
    }

    @Test
    fun theOfferCountsWhatASessionIsAlreadyJoinedWith() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(2, 4))
        repo.starts -= 3L
        val vm = open()
        assertEquals(3, vm.sessions.offer)
        vm.join()
        advanceUntilIdle()
        assertEquals(3, vm.state.value.content?.parts?.size)
        assertEquals("7", vm.waves)
    }

    /** People who join nothing cause no request beyond those of the activity detail. */
    @Test
    fun aSingleActivityIsNeverAskedForAgain() = runTest(dispatcher) {
        repo.starts -= 1L
        val vm = open()
        assertEquals("1", vm.waves)
        assertEquals(emptyList<Long>(), repo.refreshed)
    }

    @Test
    fun withoutTheDaysListThereIsNoOfferButTheJoinWorks() = runTest(dispatcher) {
        outings.stored = Outings().join(listOf(1, 2))
        repo.listError = GarminException.RateLimited(60)
        val vm = open()
        assertEquals("3", vm.waves)
        assertEquals(0, vm.sessions.offer)
        assertTrue(vm.sessions.addable.isEmpty())
        assertEquals(emptyList<Long>(), repo.refreshed)
    }

    /** "Undo" takes back the join made here and leaves the one made meanwhile elsewhere. */
    @Test
    fun undoLeavesAJoinOfAnotherScreenAlone() = runTest(dispatcher) {
        val vm = open()
        vm.join()
        advanceUntilIdle()
        outings.stored = outings.stored.join(listOf(21, 22))
        advanceUntilIdle()
        assertEquals(OutingsEdit.Joined, vm.sessions.changed)
        vm.undo()
        advanceUntilIdle()
        assertEquals(Outings().join(listOf(21, 22)), outings.stored)
        assertEquals("1", vm.waves)
    }

    /** Joined or separated in the list or the joined view, the open Share screen follows. */
    @Test
    fun theImageFollowsAnEditOnAnotherScreen() = runTest(dispatcher) {
        val vm = open()
        outings.stored = Outings().join(listOf(1, 2))
        advanceUntilIdle()
        assertEquals("3", vm.waves)
        assertTrue(vm.sessions.joined)
        assertNull("nothing to undo here", vm.sessions.changed)
        outings.stored = outings.stored.separate(1)
        advanceUntilIdle()
        assertEquals("1", vm.waves)
        assertFalse(vm.sessions.joined)
        assertEquals("kept apart", 0, vm.sessions.offer)
    }

    /** What was joined here and separated elsewhere has nothing left to undo. */
    @Test
    fun undoGoesOnceItsChangeIsNoLongerThere() = runTest(dispatcher) {
        val vm = open()
        vm.join()
        advanceUntilIdle()
        val separated = outings.stored.separate(1)
        outings.stored = separated
        advanceUntilIdle()
        assertNull(vm.sessions.changed)
        vm.undo()
        advanceUntilIdle()
        assertEquals(separated, outings.stored)
    }
}
