// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeActivityExtras
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.FakeShareExporter
import io.github.saltboard.testing.finish
import java.io.IOException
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
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * "Save image" and "Share…" (docs/ux-activity-extras.md 3.4): the screen hands the rendered
 * bitmap to [ShareViewModel.export], which writes it through the exporter and reports progress,
 * success and failure as state; a second tap during an export is ignored and closing the screen
 * cancels it without a failure. Robolectric for the [Bitmap]; synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class ShareExportTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val bitmap: Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
    private val sheet = ShareTarget.Sheet(summary = "Morning run, 7.32 km", chooserTitle = "Share")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Answers a synthetic run (or nothing) from memory. */
    private class Repo(
        private val activity: Activity?,
        fake: FakeGarminRepository = FakeGarminRepository(),
    ) : GarminRepository by fake {
        override suspend fun activity(id: Long, refresh: Boolean): Activity? = activity

        override suspend fun activityDetails(id: Long, refresh: Boolean): ActivityDetails? = null
    }

    /** Remembers no options: every sport starts with the defaults. */
    private object NoOptions : ShareOptionsStore {
        override suspend fun load(sport: String): String? = null

        override suspend fun save(sport: String, encoded: String) = Unit

        override suspend fun wipe() = Unit
    }

    private suspend fun TestScope.viewModel(
        exporter: FakeShareExporter,
        activity: Activity? = RUN,
    ): ShareViewModel {
        val vm = ShareViewModel(
            activityId = 11L,
            repository = Repo(activity),
            runsStore = FakeActivityExtras(),
            optionsStore = NoOptions,
            exporter = exporter,
            outings = FakeOutings(),
        )
        vm.state.first { it.content != null || it.failed }
        advanceUntilIdle()
        return vm
    }

    @Test
    fun saveImageReportsSaved() = runTest(dispatcher) {
        val exporter = FakeShareExporter()
        val vm = viewModel(exporter)
        vm.export(bitmap, ShareTarget.Pictures)
        assertEquals(ShareExport.Saved, vm.state.value.export)
        assertEquals(1, exporter.saves.size)
        assertEquals(0, exporter.shares.size)

        vm.exportHandled()
        assertEquals(ShareExport.Idle, vm.state.value.export)
    }

    @Test
    fun shareHandsTheChooserToTheScreen() = runTest(dispatcher) {
        val exporter = FakeShareExporter()
        val vm = viewModel(exporter)
        vm.export(bitmap, sheet)
        val ready = vm.state.value.export as ShareExport.Ready
        assertSame(exporter.sheet, ready.chooser)
        assertEquals(1, exporter.shares.size)
    }

    @Test
    fun aFailedWriteReportsFailed() = runTest(dispatcher) {
        val exporter = FakeShareExporter().apply { failure = IOException("disk full") }
        val vm = viewModel(exporter)
        vm.export(bitmap, sheet)
        assertEquals(ShareExport.Failed, vm.state.value.export)

        vm.exportHandled()
        exporter.failure = null
        exporter.saved = false
        vm.export(bitmap, ShareTarget.Pictures)
        assertEquals(ShareExport.Failed, vm.state.value.export)
    }

    @Test
    fun aSecondTapDuringAnExportIsIgnored() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val exporter = FakeShareExporter().apply { this.gate = gate }
        val vm = viewModel(exporter)
        vm.export(bitmap, ShareTarget.Pictures)
        assertEquals(ShareExport.Running, vm.state.value.export)
        vm.export(bitmap, ShareTarget.Pictures)
        vm.export(bitmap, sheet)
        // The screen cannot clear a running export either.
        vm.exportHandled()
        assertEquals(ShareExport.Running, vm.state.value.export)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(ShareExport.Saved, vm.state.value.export)
        assertEquals(1, exporter.saves.size)
        assertEquals(0, exporter.shares.size)

        // Once it has finished, the next tap exports again.
        vm.exportHandled()
        vm.export(bitmap, sheet)
        assertEquals(1, exporter.shares.size)
    }

    @Test
    fun closingTheScreenCancelsTheExportWithoutAFailure() = runTest(dispatcher) {
        val exporter = FakeShareExporter().apply { gate = CompletableDeferred() }
        val vm = viewModel(exporter)
        vm.export(bitmap, ShareTarget.Pictures)

        vm.finish()

        assertEquals(ShareExport.Running, vm.state.value.export)
    }

    @Test
    fun nothingIsExportedWithoutContent() = runTest(dispatcher) {
        val exporter = FakeShareExporter()
        val vm = viewModel(exporter, activity = null)
        vm.export(bitmap, ShareTarget.Pictures)
        assertEquals(ShareExport.Idle, vm.state.value.export)
        assertEquals(0, exporter.saves.size)
    }

    private companion object {
        val RUN = Activity(
            activityId = 11L,
            activityName = "Morning run",
            activityTypeDTO = ActivityType(typeKey = "running"),
            summaryDTO = ActivitySummary(
                startTimeLocal = "2031-03-05 06:41:00",
                distance = 7320.0,
                duration = 3712.0,
            ),
        )
    }
}
