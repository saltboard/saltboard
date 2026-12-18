// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The single [ActivityRunsStore] serialises loads of the same activity: Activity detail and Share
 * opening it together download the FIT file once and both get the parsed result. A cancelled load
 * leaves no temp file behind.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityRunsStoreTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("saltboard-fit-runs").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun twoConcurrentLoadsDownloadOnceAndBothGetTheRuns() = runTest {
        val fit = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/fit_wakesurf_synthetic.zip"),
        ) { "missing fixture" }.readBytes()
        val release = CompletableDeferred<Unit>()
        var downloads = 0
        val repo = object : GarminRepository by FakeGarminRepository() {
            override suspend fun downloadActivityFile(
                id: Long,
                target: File,
            ): ActivityFileDownload {
                downloads++
                target.parentFile?.mkdirs()
                // Writes in two halves around a suspension, so an interleaved second download
                // into the same temp file would corrupt it.
                target.writeBytes(fit.copyOfRange(0, fit.size / 2))
                release.await()
                target.appendBytes(fit.copyOfRange(fit.size / 2, fit.size))
                return ActivityFileDownload.Saved
            }
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)

        val first = async { store.load(ACTIVITY_ID) }
        val second = async { store.load(ACTIVITY_ID) }
        runCurrent()
        release.complete(Unit)

        val a = first.await()
        val b = second.await()
        assertEquals(1, downloads)
        assertTrue(a is FitFileResult.Loaded)
        assertEquals(a, b)
        assertEquals(5, (a as FitFileResult.Loaded).runs.runs.size)
        assertEquals(
            listOf("$ACTIVITY_ID.json"),
            dir.walkTopDown().filter { it.isFile }.map { it.name }.toList(),
        )
    }

    @Test
    fun aLoadCancelledMidDownloadStillDeletesTheTempFile() = runTest {
        val downloading = CompletableDeferred<Unit>()
        val repo = object : GarminRepository by FakeGarminRepository() {
            override suspend fun downloadActivityFile(
                id: Long,
                target: File,
            ): ActivityFileDownload {
                target.parentFile?.mkdirs()
                target.writeBytes(byteArrayOf(1, 2, 3))
                downloading.complete(Unit)
                awaitCancellation()
            }
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)

        val load = launch { store.load(ACTIVITY_ID) }
        runCurrent()
        assertTrue(downloading.isCompleted)
        assertTrue(File(dir, "$ACTIVITY_ID.download.tmp").isFile)

        load.cancelAndJoin()

        assertTrue(load.isCancelled)
        assertEquals(
            emptyList<String>(),
            dir.walkTopDown().filter { it.isFile }.map { it.name }.toList(),
        )
    }

    private companion object {
        const val ACTIVITY_ID = 7L
    }
}
