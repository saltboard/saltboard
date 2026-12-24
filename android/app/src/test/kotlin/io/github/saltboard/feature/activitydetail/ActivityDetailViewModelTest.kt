// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.GeoPolyline
import io.github.saltboard.testing.FakeOutings
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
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
 * Activity detail: the summary shows before the details download finishes, and a details failure
 * keeps the stats with its own Retry; a failed FIT download is explained with Retry (never silently
 * missing), and the screen refreshes on return by the cache policy, quietly, keeping what it shows.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private lateinit var dir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        dir = Files.createTempDirectory("saltboard-fit").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        dir.deleteRecursively()
    }

    private fun TestScope.viewModel(repo: DetailRepository) = ActivityDetailViewModel(
        7L,
        repo,
        FakeOutings(),
        ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher),
    )

    private suspend fun ActivityDetailViewModel.awaitFit(done: (FitExtrasState) -> Boolean) =
        state.first { s -> s.data?.fit?.let(done) == true }.data!!

    private fun fixture(name: String): ByteArray =
        requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing $name"
        }.readBytes()

    @Test
    fun statsRenderWhileTheDetailsArePending() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { false }
            detailsGate = CompletableDeferred()
            details = TRACK
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val pending = vm.state.value
        assertFalse(pending.isLoading)
        val data = requireNotNull(pending.data) { "the summary shows before the details" }
        assertEquals("Wakesurf", data.ui.title)
        assertTrue(data.ui.stats.isNotEmpty())
        assertTrue(data.detailsPending)
        assertTrue("the map keeps its place", data.ui.expectsTrack && !data.ui.hasTrack)
        assertTrue("the heart-rate chart keeps its place", data.ui.expectsHeartRate)
        assertNull(data.detailsNotice)
        // FIT extras and the wakesurf sessions do not wait for the details either.
        assertEquals(FitExtrasState.NoFile, data.fit)
        assertEquals(SessionCount(1, 1), data.sessions)

        repo.detailsGate!!.complete(Unit)
        advanceUntilIdle()
        val loaded = vm.state.value.data!!
        assertFalse(loaded.detailsPending)
        assertTrue(loaded.ui.hasTrack)
        assertEquals("one summary request", listOf(false), repo.activityRefreshes)
        assertEquals("one details request", listOf(false), repo.detailsRefreshes)
    }

    @Test
    fun aDetailsFailureLeavesTheStatsShownWithItsOwnRetry() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { false }
            detailsError = GarminException.Network(IOException("offline"))
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val state = vm.state.value
        assertNull("no screen error", state.error)
        val data = requireNotNull(state.data)
        assertEquals("Wakesurf", data.ui.title)
        assertTrue(data.ui.stats.isNotEmpty())
        assertFalse(data.detailsPending)
        assertEquals(DetailsNotice(FitReason.Offline, withMap = true), data.detailsNotice)

        repo.detailsError = null
        repo.details = TRACK
        vm.retryDetails()
        advanceUntilIdle()
        val loaded = vm.state.value.data!!
        assertNull(loaded.detailsNotice)
        assertTrue(loaded.ui.hasTrack)
        assertEquals("Retry asks only for the details", listOf(false), repo.activityRefreshes)
        assertEquals(listOf(false, false), repo.detailsRefreshes)
    }

    @Test
    fun aRetryKeepsTheNoticeWithRetryDisabledUntilItAnswers() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { false }
            detailsError = GarminException.Network(IOException("offline"))
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.detailsGate = CompletableDeferred()
        vm.retryDetails()
        advanceUntilIdle()
        assertEquals(
            DetailsNotice(FitReason.Offline, withMap = true, retrying = true),
            vm.state.value.data?.detailsNotice,
        )
        repo.detailsGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(
            DetailsNotice(FitReason.Offline, withMap = true),
            vm.state.value.data?.detailsNotice,
        )
    }

    @Test
    fun comingBackRetriesFailedDetailsOnlyAndNothingOnceLoaded() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { false }
            detailsError = GarminException.Network(IOException("offline"))
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertNotNull(vm.state.value.data?.detailsNotice)

        repo.detailsError = null
        repo.details = TRACK
        vm.refreshIfStale()
        advanceUntilIdle()
        assertTrue(vm.state.value.data!!.ui.hasTrack)
        assertEquals("no summary request", listOf(false), repo.activityRefreshes)
        assertEquals("one more details request", listOf(false, false), repo.detailsRefreshes)

        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals("nothing once loaded", listOf(false, false), repo.detailsRefreshes)
        assertEquals(listOf(false), repo.activityRefreshes)
    }

    @Test
    fun aPullWhoseSummaryFailsKeepsRetryDisabledUntilTheDetailsAnswer() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { false }
            detailsError = GarminException.Network(IOException("offline"))
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.activityError = GarminException.Network(IOException("offline"))
        repo.detailsGate = CompletableDeferred()
        vm.refresh()
        advanceUntilIdle()
        assertEquals(true, vm.state.value.data?.detailsNotice?.retrying)
        // A tap now does nothing: the pull's details request is in flight.
        vm.retryDetails()
        advanceUntilIdle()
        assertEquals(listOf(false, true), repo.detailsRefreshes)

        repo.detailsGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(false, vm.state.value.data?.detailsNotice?.retrying)
    }

    @Test
    fun slowSessionsNeverHoldTheDetailsRetry() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { false }
            detailsError = GarminException.Network(IOException("offline"))
            sessionsGate = CompletableDeferred()
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertEquals(false, vm.state.value.data?.detailsNotice?.retrying)

        repo.detailsError = null
        repo.details = TRACK
        vm.retryDetails()
        advanceUntilIdle()
        assertTrue("Retry ran while the sessions load", vm.state.value.data!!.ui.hasTrack)
        assertEquals(listOf(false, false), repo.detailsRefreshes)
        repo.sessionsGate!!.complete(Unit)
    }

    @Test
    fun withoutAPromisedMapTheNoticeNamesOnlyTheCharts() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            activity = activity!!.copy(
                summaryDTO = activity!!.summaryDTO!!.copy(averageHR = 110.0),
            )
            download = { false }
            detailsError = GarminException.Http(500, "activity/7/details")
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val notice = requireNotNull(vm.state.value.data?.detailsNotice)
        assertEquals(DetailsNotice(FitReason.Failed, withMap = false), notice)
        assertEquals(R.string.act_details_title_charts, notice.titleRes)
        assertEquals(R.string.act_details_failed_charts, notice.bodyRes)
    }

    @Test
    fun withoutAPromisedMapOrChartADetailsFailureShowsNothing() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            download = { false }
            detailsError = GarminException.Network(IOException("offline"))
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val data = requireNotNull(vm.state.value.data)
        assertTrue(data.detailsState is DetailsState.Failed)
        assertNull(data.detailsNotice)
    }

    @Test
    fun aFailedDetailsPullKeepsTheShownTrackAndReportsTheError() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { false }
            details = TRACK
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.state.value.data!!.ui.hasTrack)

        val offline = GarminException.Network(IOException("offline"))
        repo.detailsError = offline
        vm.refresh()
        advanceUntilIdle()
        val state = vm.state.value
        assertTrue("the track stays", state.data!!.ui.hasTrack)
        assertNull(state.data!!.detailsNotice)
        assertEquals("the pull reports it", offline, state.error)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun failedDetailsWithAFitTrackNeverSayTheMapDidNotLoad() = runTest(dispatcher) {
        // Offline with no details cached while the FIT file has the positions (#226).
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { target ->
                target.writeBytes(fixture("fit_wakesurf_synthetic.zip"))
                true
            }
            detailsError = GarminException.Network(IOException("offline"))
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val data = vm.awaitFit { it == FitExtrasState.Loaded }
        assertTrue(data.detailsState is DetailsState.Failed)
        assertTrue("the map draws the FIT track", data.ui.hasTrack)
        assertFalse("the card never names the shown map", data.detailsNotice?.withMap == true)
        val layout = DetailsLayout.of(data.ui, pending = false, failed = data.detailsNotice != null)
        assertFalse(layout.mapFailed)
    }

    @Test
    fun detailsMissingOnGarminDrawTheFitTrackAndAPullSaysNothing() = runTest(dispatcher) {
        // Garmin answers the details with 404 while the FIT file has the positions (#221); the
        // repository returns that as no details (#225), so nothing is a failure.
        val repo = DetailRepository().apply {
            withGpsAndHeartRate()
            download = { target ->
                target.writeBytes(fixture("fit_wakesurf_synthetic.zip"))
                true
            }
            details = null
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val data = vm.awaitFit { it == FitExtrasState.Loaded }
        assertTrue("the map draws the FIT track", data.ui.hasTrack)
        assertNull(data.detailsNotice)
        assertNull(vm.state.value.error)

        vm.refresh()
        advanceUntilIdle()
        val state = vm.state.value
        assertNull("a details 404 is not \"Not available for this account\"", state.error)
        assertTrue("the track stays", state.data!!.ui.hasTrack)
        assertEquals(DetailsState.Loaded, state.data!!.detailsState)
        assertFalse(state.isRefreshing)
    }

    @Test
    fun aPullKeepsItsIndicatorUntilTheDetailsAreIn() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            download = { false }
            details = TRACK
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        repo.detailsGate = CompletableDeferred()
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.state.value.isRefreshing)
        assertTrue("the shown track stays", vm.state.value.data!!.ui.hasTrack)
        repo.detailsGate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.state.value.isRefreshing)
        assertEquals(listOf(false, true), repo.detailsRefreshes)
    }

    private companion object {
        /** A made-up two-point track in open sea ("Lagoon Bay"). */
        val TRACK = ActivityDetails(
            geoPolylineDTO = GeoPolyline(
                polyline = listOf(GeoPoint(-33.05, 68.25), GeoPoint(-33.051, 68.252)),
            ),
        )
    }
}
