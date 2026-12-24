// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.testing.FakeActivityExtras
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.RecordingDispatcher
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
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
 * Activity detail: a failed FIT download is explained with Retry (never silently missing), the
 * screen refreshes on return by the cache policy, quietly, keeping what it shows, and the unit and
 * surf settings rebuild it without reloading. The summary and details are in
 * [ActivityDetailViewModelTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityDetailFitAndReturnTest {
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

    private fun poolSwim(extras: FakeActivityExtras): ActivityDetailViewModel {
        val repo = DetailRepository()
        repo.activity = Activity(
            activityId = 7L,
            activityTypeDTO = ActivityType(typeKey = "lap_swimming"),
            summaryDTO = ActivitySummary(distance = 274.32, duration = 360.0),
        )
        return ActivityDetailViewModel(7L, repo, FakeOutings(), extras)
    }

    private fun yardPool(): ActivityRuns = FitRuns.fromFit(
        FitRuns.fitBytes(fixture("fit_pool_yards_synthetic.zip").inputStream())!!,
    )

    private fun ActivityDetailViewModel.distance() = state.value.data!!.ui.stats.first().value

    /** The first thing drawn is already in yards: the cached file is read before it. */
    @Test
    fun aCachedYardSwimOpensInYards() = runTest(dispatcher) {
        val extras = FakeActivityExtras { awaitCancellation() }
        extras.onPhone = yardPool()
        val vm = poolSwim(extras)
        assertEquals(StatValue("300", "yd"), vm.distance())
        assertEquals(FitExtrasState.Loaded, vm.state.value.data!!.fit)
        assertEquals(0, extras.loads.size)
    }

    /** Extras cached without the unit show their laps while the file is downloaded again. */
    @Test
    fun anOutdatedPoolSwimShowsItsLapsDuringTheDownload() = runTest(dispatcher) {
        val download = CompletableDeferred<FitFileResult>()
        val extras = FakeActivityExtras { download.await() }
        extras.onPhone = yardPool().copy(poolUnit = null, version = 8)
        val vm = poolSwim(extras)
        assertEquals(StatValue("274", "m"), vm.distance())
        assertNotNull(vm.state.value.data!!.ui.laps)
        assertEquals(1, extras.loads.size)
        download.complete(FitFileResult.Loaded(yardPool()))
        assertEquals(StatValue("300", "yd"), vm.distance())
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
            FakeOutings(),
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

    /** With a dispatcher to build on, the screen gets the same data with its model built. */
    @Test
    fun theModelIsBuiltOnTheGivenDispatcher() = runTest(dispatcher) {
        val compute = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val vm = ActivityDetailViewModel(7L, DetailRepository(), FakeOutings(), compute = compute)
        val shown = vm.state.first { it.data != null }
        assertEquals("wakesurfing", shown.data!!.ui.typeKey)
        assertTrue("nothing was built there", compute.dispatches > 0)
    }

    /** The FIT extras come from the extras repository alone: the screen never downloads a file. */
    @Test
    fun fitExtrasComeFromTheExtrasRepository() = runTest(dispatcher) {
        val repo = DetailRepository()
        val runs = ActivityRuns(activeSeconds = 600.0)
        val extras = FakeActivityExtras { FitFileResult.Loaded(runs) }
        val vm = ActivityDetailViewModel(7L, repo, FakeOutings(), extras)
        val data = vm.awaitFit { it == FitExtrasState.Loaded }
        assertEquals(runs, data.runs)
        assertEquals(listOf(7L to false), extras.loads)
        assertEquals(0, repo.downloads)
    }
}
