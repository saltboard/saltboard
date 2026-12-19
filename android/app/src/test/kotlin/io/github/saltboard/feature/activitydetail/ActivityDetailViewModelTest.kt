// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.GeoPolyline
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeActivityExtras
import io.github.saltboard.testing.FakeGarminRepository
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

    /** A repository with one wakesurf activity of today and a scriptable FIT download. */
    private class DetailRepository(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var activity: Activity? = Activity(
            activityId = 7L,
            activityName = "Wakesurf",
            activityTypeDTO = ActivityType(typeKey = "wakesurfing"),
            summaryDTO = ActivitySummary(
                startTimeLocal = "2026-12-05T08:00:00.0",
                duration = 1800.0,
            ),
        )
        var activityError: GarminException? = null
        val activityRefreshes = mutableListOf<Boolean>()
        var download: (File) -> Boolean = { throw GarminException.Network(IOException("offline")) }
        var downloads = 0
        var details: ActivityDetails? = null
        var detailsError: GarminException? = null

        /** Details calls wait for this gate (the large download still in flight). */
        var detailsGate: CompletableDeferred<Unit>? = null
        val detailsRefreshes = mutableListOf<Boolean>()

        override suspend fun activity(id: Long, refresh: Boolean): Activity? {
            activityRefreshes += refresh
            activityError?.let { throw it }
            return activity
        }

        /** The sessions' same-day list waits for this gate (a slow sessions request). */
        var sessionsGate: CompletableDeferred<Unit>? = null

        override suspend fun activitiesIn(
            range: DateRange,
            refresh: Boolean,
        ): List<ActivityListItem> {
            sessionsGate?.await()
            return fake.activitiesIn(range, refresh)
        }

        override suspend fun activityDetails(id: Long, refresh: Boolean): ActivityDetails? {
            detailsRefreshes += refresh
            detailsGate?.await()
            detailsError?.let { throw it }
            return details
        }

        /** The activity with a start position and an average heart rate: a map and a chart. */
        fun withGpsAndHeartRate() {
            activity = activity!!.copy(
                summaryDTO = activity!!.summaryDTO!!.copy(
                    startLatitude = -33.05,
                    startLongitude = 68.25,
                    averageHR = 120.0,
                ),
            )
        }

        override suspend fun downloadActivityFile(id: Long, target: File): ActivityFileDownload {
            downloads++
            target.parentFile?.mkdirs()
            return if (download(target)) ActivityFileDownload.Saved else ActivityFileDownload.NoFile
        }
    }

    private fun TestScope.viewModel(repo: DetailRepository) = ActivityDetailViewModel(
        7L,
        repo,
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

    @Test
    fun offlineDownloadShowsARetryNoticeAndRetryLoadsTheRuns() = runTest(dispatcher) {
        val repo = DetailRepository()
        val vm = viewModel(repo)
        val failed = vm.awaitFit { it is FitExtrasState.Failed }
        val notice = requireNotNull(failed.fitNotice)
        assertEquals(FitNotice(FitSubject.Runs, FitReason.Offline), notice)
        assertTrue(notice.retry)
        assertNull(failed.ui.runs)

        repo.download =
            { target -> target.writeBytes(fixture("fit_wakesurf_synthetic.zip")).let { true } }
        vm.retryFit()
        val loaded = vm.awaitFit { it == FitExtrasState.Loaded }
        assertNull(loaded.fitNotice)
        assertEquals(5, loaded.ui.runs?.rows?.size)
        assertEquals(2, repo.downloads)
    }

    @Test
    fun missingFileIsAQuietNoteWithoutRetry() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            download = { throw GarminException.NotFound("activity/7/file") }
        }
        val data = viewModel(repo).awaitFit { it == FitExtrasState.NoFile }
        assertEquals(FitNotice(FitSubject.Runs, FitReason.NoFile), data.fitNotice)
        assertFalse(data.fitNotice!!.retry)
    }

    @Test
    fun unreadableFileIsAQuietNote() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            download = { target -> target.writeText("not a fit file").let { true } }
        }
        val data = viewModel(repo).awaitFit { it == FitExtrasState.Unreadable }
        assertEquals(FitReason.Unreadable, data.fitNotice?.reason)
    }

    @Test
    fun comingBackRetriesAFailedDownload() = runTest(dispatcher) {
        val repo = DetailRepository()
        val vm = viewModel(repo)
        vm.awaitFit { it is FitExtrasState.Failed && !it.retrying }
        repo.download = { false }
        vm.refreshIfStale()
        vm.awaitFit { it == FitExtrasState.NoFile }
        assertEquals(2, repo.downloads)
        // A missing file is final: coming back again does not download again.
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(2, repo.downloads)
    }

    @Test
    fun comingBackToAFreshActivityRequestsNothing() = runTest(dispatcher) {
        val repo = DetailRepository().apply { download = { false } }
        val vm = viewModel(repo)
        vm.awaitFit { it == FitExtrasState.NoFile }
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(listOf(false), repo.activityRefreshes)
    }

    @Test
    fun comingBackToAStaleLiveActivityReloadsQuietly() = runTest(dispatcher) {
        val repo = DetailRepository().apply { download = { false } }
        val vm = viewModel(repo)
        vm.awaitFit { it == FitExtrasState.NoFile }
        repo.fake.stale = true
        repo.activity = repo.activity!!.copy(activityName = "Evening wakesurf")
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals("reloaded bypassing the cache", listOf(false, true), repo.activityRefreshes)
        val state = vm.state.value
        assertEquals("Evening wakesurf", state.data?.ui?.title)
        assertFalse("no pull spinner", state.isRefreshing)
        assertFalse("wavy bar gone", vm.revalidating.value)
        // The file is final and was not downloaded again.
        assertEquals("downloads", 1, repo.downloads)
    }

    @Test
    fun aFailedQuietReloadKeepsTheActivityAndShowsNoError() = runTest(dispatcher) {
        val repo = DetailRepository().apply { download = { false } }
        val vm = viewModel(repo)
        vm.awaitFit { it == FitExtrasState.NoFile }
        repo.fake.stale = true
        repo.activityError = GarminException.Network(IOException("offline"))
        vm.refreshIfStale()
        advanceUntilIdle()
        val state = vm.state.value
        assertEquals("Wakesurf", state.data?.ui?.title)
        assertNull(state.error)
    }

    @Test
    fun aFailedFirstLoadIsRetriedOnReturn() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            download = { false }
            activityError = GarminException.Network(IOException("offline"))
        }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)
        repo.activityError = null
        vm.refreshIfStale()
        vm.awaitFit { it == FitExtrasState.NoFile }
        assertEquals("Wakesurf", vm.state.value.data?.ui?.title)
    }

    @Test
    fun changingTheUnitsRebuildsTheStatsWithoutReloading() = runTest(dispatcher) {
        val repo = DetailRepository().apply {
            activity = activity?.copy(
                summaryDTO = activity?.summaryDTO?.copy(maxSpeed = 5.957),
            )
        }
        val units = MutableStateFlow(UnitSystem.Metric)
        val vm = ActivityDetailViewModel(
            7L,
            repo,
            ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher),
            unitSystem = units,
        )
        val metric = vm.state.first { it.data != null }.data!!
        assertEquals(
            "km/h",
            metric.ui.stats.first {
                it.label == R.string.act_stat_max_speed
            }.value.unit,
        )
        val loads = repo.activityRefreshes.size

        units.value = UnitSystem.Imperial
        val imperial = vm.state.first { it.data?.units == UnitSystem.Imperial }.data!!
        assertEquals(
            "mph",
            imperial.ui.stats.first {
                it.label == R.string.act_stat_max_speed
            }.value.unit,
        )
        assertEquals(UnitSystem.Imperial, imperial.ui.units)
        assertEquals(loads, repo.activityRefreshes.size)
    }

    /** "Surf mode" comes from the setting and follows its changes. */
    @Test
    fun surfModeFollowsTheSetting() = runTest(dispatcher) {
        val setting = MutableStateFlow(false)
        val vm = ActivityDetailViewModel(7L, DetailRepository(), surfMode = setting)
        val seen = mutableListOf<Boolean>()
        val job = launch { vm.surfMode.collect { seen += it } }
        setting.value = true
        assertEquals(listOf(false, true), seen)
        job.cancel()
    }

    /** The FIT extras come from the extras repository alone: the screen never downloads a file. */
    @Test
    fun fitExtrasComeFromTheExtrasRepository() = runTest(dispatcher) {
        val repo = DetailRepository()
        val runs = ActivityRuns(activeSeconds = 600.0)
        val extras = FakeActivityExtras { FitFileResult.Loaded(runs) }
        val vm = ActivityDetailViewModel(7L, repo, extras)
        val data = vm.awaitFit { it == FitExtrasState.Loaded }
        assertEquals(runs, data.runs)
        assertEquals(listOf(7L to false), extras.loads)
        assertEquals(0, repo.downloads)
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
