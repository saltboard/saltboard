// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The single [ActivityRunsStore] serialises loads of the same activity: Activity detail and Share
 * opening it together download the FIT file once and both get the parsed result. A cancelled load
 * leaves no temp file behind.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivityRunsStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir get() = folder.root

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

    /** The parts of joined sessions load side by side: a slow one holds up only itself. */
    @Test
    fun aRunningDownloadDoesNotBlockAnotherActivity() = runTest {
        cacheVersion8("fit_run_laps_synthetic.zip")
        val repo = object : GarminRepository by FakeGarminRepository() {
            override suspend fun downloadActivityFile(
                id: Long,
                target: File,
            ): ActivityFileDownload = awaitCancellation()
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)
        val slow = launch { store.load(ACTIVITY_ID + 1) }
        runCurrent()
        val cached = async { store.load(ACTIVITY_ID) }
        runCurrent()
        assertTrue(cached.isCompleted)
        assertTrue(cached.await() is FitFileResult.Loaded)
        slow.cancelAndJoin()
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

    /** Version 8 of the cache has no pool unit. */
    private fun cacheVersion8(fixture: String) {
        val zip = javaClass.classLoader!!.getResource("fixtures/$fixture")!!.readBytes()
        val runs = FitRuns.fromFit(FitRuns.fitBytes(zip.inputStream())!!)
        dir.mkdirs()
        File(dir, "$ACTIVITY_ID.json").writeText(
            ActivityRuns.encodeCache(runs.copy(poolUnit = null, version = 8)),
        )
    }

    /** Counts the downloads; each writes the yard pool's file, or fails without [online]. */
    private class YardPoolRepository(private val online: Boolean) :
        GarminRepository by FakeGarminRepository() {
        var downloads = 0

        override suspend fun downloadActivityFile(id: Long, target: File): ActivityFileDownload {
            downloads++
            if (!online) throw GarminException.Network(IOException("offline"))
            target.parentFile?.mkdirs()
            val fixture = javaClass.classLoader!!.getResource(YARD_POOL)!!
            target.writeBytes(fixture.readBytes())
            return ActivityFileDownload.Saved
        }
    }

    @Test
    fun aRunCachedWithoutAPoolUnitIsNotDownloadedAgain() = runTest {
        cacheVersion8("fit_run_laps_synthetic.zip")
        val repo = YardPoolRepository(online = false)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)
        assertTrue(store.runs().laps.isNotEmpty())
        assertEquals(0, repo.downloads)
    }

    @Test
    fun aPoolSwimCachedWithoutItsUnitIsDownloadedOnce() = runTest {
        cacheVersion8("fit_pool_yards_synthetic.zip")
        val repo = YardPoolRepository(online = true)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)
        repeat(2) { assertEquals(LengthUnit.Yards, store.runs().poolUnit) }
        assertEquals(1, repo.downloads)
    }

    /** Offline or after a 429, the old file still gives the laps, in meters. */
    @Test
    fun aPoolSwimCachedWithoutItsUnitKeepsItsLapsWhenTheDownloadFails() = runTest {
        cacheVersion8("fit_pool_yards_synthetic.zip")
        val repo = YardPoolRepository(online = false)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)
        val runs = store.runs()
        assertEquals(5, runs.laps.size)
        assertNull(runs.poolUnit)
        assertEquals(1, repo.downloads)
    }

    /** A full disk: the file is read and shown, only the next opening downloads it again. */
    @Test
    fun aFileThatCannotBeStoredStillGivesItsRuns() = runTest {
        // A folder where the store writes makes every write fail, as a full disk does.
        val blocked = File(dir, "$ACTIVITY_ID.json.tmp")
        assertTrue(File(blocked, "in the way").mkdirs())
        val repo = YardPoolRepository(online = true)
        val dispatcher = StandardTestDispatcher(testScheduler)
        val store = ActivityRunsStore(repo, dir, SessionFence(), dispatcher, dispatcher)
        assertEquals(5, store.runs().laps.size)
        assertNull("nothing is stored", store.cached(ACTIVITY_ID))

        blocked.deleteRecursively()
        repeat(2) { assertEquals(5, store.runs().laps.size) }
        assertEquals(2, repo.downloads)
    }

    private suspend fun ActivityRunsStore.runs() = (load(ACTIVITY_ID) as FitFileResult.Loaded).runs

    private companion object {
        const val YARD_POOL = "fixtures/fit_pool_yards_synthetic.zip"

        const val ACTIVITY_ID = 7L
    }
}
