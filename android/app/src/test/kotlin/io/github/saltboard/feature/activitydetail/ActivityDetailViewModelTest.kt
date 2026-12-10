// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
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
 * Activity detail: a failed FIT download is explained with Retry (never silently missing), and the
 * screen refreshes on return by the cache policy, quietly, keeping what it shows.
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

        override suspend fun activity(id: Long, refresh: Boolean): Activity? {
            activityRefreshes += refresh
            activityError?.let { throw it }
            return activity
        }

        override suspend fun downloadActivityFile(id: Long, target: File): Boolean {
            downloads++
            target.parentFile?.mkdirs()
            return download(target)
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
}
