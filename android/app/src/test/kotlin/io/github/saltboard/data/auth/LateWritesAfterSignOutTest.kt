// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.ActivityIndexStore
import io.github.saltboard.data.cache.DiskResponseCache
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.TwoLevelResponseCache
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.InMemoryCredentialStore
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

/**
 * Regression tests for "Sign out wipes everything": a response, an index sync or a FIT download
 * that completes after `signOut()` leaves nothing behind, on disk or in memory.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LateWritesAfterSignOutTest {
    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("saltboard-signout").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private val fence = SessionFence()
    private val store = InMemoryCredentialStore()
    private val tokens = TokenManager(store, { AccessToken("t", Long.MAX_VALUE) })

    private fun TestScope.session(vararg wipers: LocalDataWiper) =
        SessionManager(store, tokens, backgroundScope, fence, wipers.toList())

    /** Every regular file left under [dir] (empty folders hold no data). */
    private fun filesLeft(): List<String> =
        dir.walkTopDown().filter { it.isFile }.map { it.relativeTo(dir).path }.toList()

    @Test
    fun aResponseArrivingAfterSignOutIsNotCached() = runTest {
        val memory = MemoryResponseCache()
        val cache = TwoLevelResponseCache(memory, DiskResponseCache(File(dir, "cache")), fence)
        val executor = GarminApiExecutor(
            tokens,
            cache,
            fence,
            io = StandardTestDispatcher(testScheduler),
        )
        val called = CompletableDeferred<Unit>()
        val respond = CompletableDeferred<Unit>()
        val request = async {
            executor.getRaw(KEY, Freshness.MaxAge(60_000L), refresh = false) {
                called.complete(Unit)
                respond.await()
                Response.success("""{"steps":1}""".toResponseBody())
            }
        }
        called.await()

        session(LocalDataWiper { cache.clear() }).signOut()
        respond.complete(Unit)

        // The old screen still gets its answer, but nothing is stored for the next account.
        assertEquals("""{"steps":1}""", request.await())
        assertEquals(emptyList<String>(), filesLeft())
        assertNull(memory.get(KEY))
        assertNull(cache.get(KEY))

        // The next session caches as usual.
        store.saveApiKey("next-key")
        executor.getRaw(KEY, Freshness.MaxAge(60_000L), refresh = false) {
            Response.success("""{"steps":2}""".toResponseBody())
        }
        assertEquals("""{"steps":2}""", memory.get(KEY)?.body)
    }

    @Test
    fun anIndexSyncFinishingAfterSignOutLeavesNoIndex() = runTest {
        val called = CompletableDeferred<Unit>()
        val respond = CompletableDeferred<Unit>()
        val repo = object : GarminRepository by FakeGarminRepository() {
            override suspend fun activities(
                start: Int,
                limit: Int,
                range: DateRange?,
                activityType: String?,
                refresh: Boolean,
            ): List<ActivityListItem> {
                called.complete(Unit)
                respond.await()
                return if (start == 0) listOf(ITEM) else emptyList()
            }
        }
        val index = ActivityIndexStore(
            repo,
            File(dir, "activity-index.json"),
            fence,
            StandardTestDispatcher(testScheduler),
        )
        val sync = async { index.sync() }
        called.await()

        session(index).signOut()
        respond.complete(Unit)
        sync.await()

        assertEquals(emptyList<String>(), filesLeft())
        assertNull(index.index.value)
    }

    @Test
    fun aFitDownloadFinishingAfterSignOutIsNotCached() = runTest {
        val called = CompletableDeferred<Unit>()
        val respond = CompletableDeferred<Unit>()
        val fit = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/fit_wakesurf_synthetic.zip"),
        ) { "missing fixture" }.readBytes()
        val repo = object : GarminRepository by FakeGarminRepository() {
            override suspend fun downloadActivityFile(
                id: Long,
                target: File,
            ): ActivityFileDownload {
                called.complete(Unit)
                respond.await()
                target.parentFile?.mkdirs()
                target.writeBytes(fit)
                return ActivityFileDownload.Saved
            }
        }
        val dispatcher = StandardTestDispatcher(testScheduler)
        val runs = ActivityRunsStore(repo, File(dir, "fit-runs"), fence, dispatcher, dispatcher)
        val load = async { runs.load(ACTIVITY_ID) }
        called.await()

        session(runs).signOut()
        respond.complete(Unit)

        assertTrue(load.await() is FitFileResult.Loaded)
        assertEquals(emptyList<String>(), filesLeft())
    }

    private companion object {
        const val KEY = "summary/day/2031-03-02"
        const val ACTIVITY_ID = 7L
        val ITEM =
            ActivityListItem(activityId = ACTIVITY_ID, startTimeLocal = "2031-03-02 08:00:00")
    }
}
