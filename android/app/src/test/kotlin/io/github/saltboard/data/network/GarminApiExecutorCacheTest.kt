// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.cache.CachedResponse
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.repository.DataAgeCollector
import io.github.saltboard.data.repository.runCacheOnly
import io.github.saltboard.testing.RecordingDispatcher
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * [GarminApiExecutor] around a call: no-data bodies and typed errors, the cache (fresh hits,
 * refresh, stale fallback, in-flight dedupe), the data age, the prefetch and cache-only modes and
 * streamed bodies.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GarminApiExecutorCacheTest : GarminApiExecutorTestBase() {
    // ------------------------------------------------------------------ bodies and HTTP errors

    @Test
    fun noContentEmptyAndNullBodiesAreNoDataAndCached() = runTest {
        val executor = executor()
        val calls = Calls({ noContent() }, { ok("") }, { ok(" null ") })
        listOf("a", "b", "c").forEach { key ->
            assertNull(executor.getRaw(key, FRESH, refresh = false, calls.call))
        }
        // Asked again: "no data" comes from the cache.
        listOf("a", "b", "c").forEach { key ->
            assertNull(executor.getRaw(key, FRESH, refresh = false, calls.call))
            assertEquals(CachedResponse(null, START), cache.get(key))
        }
        assertEquals(3, calls.count)
    }

    @Test
    fun notFoundAndOtherStatusesAreTypedErrors() = runTest {
        val executor = executor()
        val notFound = failure<GarminException.NotFound> {
            executor.getRaw("activity/1", FRESH, refresh = false) { httpError(404) }
        }
        assertEquals("activity/{id}", notFound.path)
        val http = failure<GarminException.Http> {
            executor.getRaw("summary/day", FRESH, refresh = false) { httpError(500) }
        }
        assertEquals(500, http.code)
        assertNull(cache.get("activity/1"))
    }

    @Test
    fun anUndecodableBodyIsAParseError() = runTest {
        val executor = executor()
        val error = failure<GarminException.Parse> {
            executor.get(
                "list",
                FRESH,
                refresh = false,
                ListSerializer(ActivityListItem.serializer()),
            ) {
                ok("{not json")
            }
        }
        assertEquals("list", error.path)
    }

    @Test
    fun getDecodesTheBodyOnTheComputeDispatcher() = runTest {
        val compute = RecordingDispatcher(StandardTestDispatcher(testScheduler))
        val executor = executor(compute = compute)
        val items = executor.get(
            "list",
            FRESH,
            refresh = false,
            ListSerializer(ActivityListItem.serializer()),
        ) {
            ok("""[{"activityId": 7, "startTimeLocal": "2026-12-01 08:00:00"}]""")
        }
        assertEquals(listOf(7L), items?.map { it.activityId })
        assertTrue(compute.dispatches > 0)
    }

    // ------------------------------------------------------------------ offline

    @Test
    fun offlineIsANetworkErrorAndTheStatusSaysSoUntilGarminAnswers() = runTest {
        val executor = executor()
        failure<GarminException.Network> {
            executor.getRaw("k", FRESH, refresh = false) { throw IOException("no route") }
        }
        assertTrue(status.status.value.offline)
        executor.getRaw("k", FRESH, refresh = false) { ok("x") }
        assertFalse(status.status.value.offline)
    }

    @Test
    fun offlineWithACachedBodyServesTheStaleBody() = runTest {
        cache.put("k", "old", nowMillis = START - 3_600_000L)
        val executor = executor()
        assertEquals(
            "old",
            executor.getRaw("k", FRESH, refresh = true) {
                throw IOException("offline")
            },
        )
    }

    // ------------------------------------------------------------------ cache and dedupe

    @Test
    fun aFreshCacheEntryIsServedAndRefreshBypassesIt() = runTest {
        cache.put("k", "cached", nowMillis = START - 1_000L)
        val executor = executor()
        val calls = Calls({ ok("new") })
        assertEquals("cached", executor.getRaw("k", FRESH, refresh = false, calls.call))
        assertEquals(0, calls.count)
        assertEquals("new", executor.getRaw("k", FRESH, refresh = true, calls.call))
        assertEquals("new", cache.get("k")?.body)
    }

    @Test
    fun aStaleCacheEntryIsFetchedAgain() = runTest {
        cache.put("k", "old", nowMillis = START - FRESH.millis - 1)
        val executor = executor()
        assertEquals("new", executor.getRaw("k", FRESH, refresh = false) { ok("new") })
    }

    @Test
    fun concurrentRequestsForOneKeyMakeOneCall() = runTest {
        val executor = executor()
        val gate = CompletableDeferred<Unit>()
        var count = 0
        val call: suspend () -> Response<ResponseBody> = {
            count++
            gate.await()
            ok("x")
        }
        // Pull-to-refresh on two screens at once: the second reuses the first one's answer.
        val first = async { executor.getRaw("k", FRESH, refresh = true, call) }
        val second = async { executor.getRaw("k", FRESH, refresh = true, call) }
        runCurrent()
        assertEquals(1, count)
        assertEquals(1, executor.foregroundInFlight.value)
        gate.complete(Unit)
        assertEquals("x", first.await())
        assertEquals("x", second.await())
        assertEquals(1, count)
        assertEquals(0, executor.foregroundInFlight.value)
    }

    @Test
    fun differentKeysAreNotDeduplicated() = runTest {
        val executor = executor()
        val calls = Calls({ ok("a") }, { ok("b") })
        val a = async { executor.getRaw("a", FRESH, refresh = false, calls.call) }
        val b = async { executor.getRaw("b", FRESH, refresh = false, calls.call) }
        assertEquals(setOf("a", "b"), setOf(a.await(), b.await()))
        assertEquals(2, calls.count)
    }

    @Test
    fun aFailingCacheWriteDoesNotFailTheRequest() = runTest {
        val broken = object : ResponseCache {
            override suspend fun get(key: String): CachedResponse? = throw IOException("disk")

            override suspend fun put(key: String, body: String?, nowMillis: Long): Unit =
                throw IOException("disk full")

            override suspend fun remove(keys: Collection<String>) = Unit

            override suspend fun clear() = Unit
        }
        val executor = executor(cache = broken)
        assertEquals("x", executor.getRaw("k", FRESH, refresh = false) { ok("x") })
    }

    @Test
    fun theDataAgeOfLiveDataIsReportedAndFinalDataOnlyAsFetched() = runTest {
        val executor = executor()
        val live = DataAgeCollector()
        withContext(live) {
            executor.getRaw("today", Freshness.Days(TODAY), refresh = false) { ok("x") }
        }
        assertEquals(START, live.oldestMillis)
        assertEquals(START, live.oldestFetchMillis)

        val settled = DataAgeCollector()
        withContext(settled) {
            executor.getRaw("past", Freshness.Days(TODAY.minusDays(30)), refresh = false) {
                ok("x")
            }
        }
        assertNull(settled.oldestMillis)
        assertEquals(START, settled.oldestFetchMillis)
    }

    // ------------------------------------------------------------------ prefetch mode

    @Test
    fun prefetchNeverRetriesA429AndStartsTheCooldownQuietly() = runTest {
        val executor = executor()
        var requests = 0
        val calls = Calls({ httpError(429) })
        failure<GarminException.RateLimited> {
            withContext(PrefetchRequest { requests++ }) {
                executor.getRaw("k", FRESH, refresh = false, calls.call)
            }
        }
        assertEquals(1, calls.count)
        assertEquals(1, requests)
        assertEquals(0L, elapsed)
        assertTrue(executor.isCoolingDown())
        // Prefetch is invisible: the screens' status does not change.
        assertEquals(0L, status.status.value.rateLimitedUntilMillis)
        delay(60_000L)
        assertFalse(executor.isCoolingDown())
    }

    @Test
    fun prefetchFailsFastInAShortCooldownWhileScreensWaitItOut() = runTest {
        val executor = executor()
        failure<GarminException.RateLimited> {
            withContext(PrefetchRequest {}) {
                executor.getRaw("a", FRESH, refresh = false) { httpError(429, "5") }
            }
        }
        var requests = 0
        val prefetchCalls = Calls()
        failure<GarminException.RateLimited> {
            withContext(PrefetchRequest { requests++ }) {
                executor.getRaw("b", FRESH, refresh = false, prefetchCalls.call)
            }
        }
        assertEquals(0, requests)
        assertEquals(0, prefetchCalls.count)
        assertEquals("c", executor.getRaw("c", FRESH, refresh = false) { ok("c") })
        assertEquals(5_000L, elapsed)
    }

    @Test
    fun aQuietReadCountsAsForegroundAndFailsAtOnceOnA429() = runTest {
        cache.put("cached", "x", nowMillis = START)
        val executor = executor()
        val statusBefore = status.status.value
        withContext(QuietRequest()) {
            // The cache first, as for any request.
            assertEquals("x", executor.getRaw("cached", FRESH, refresh = false) { httpError(500) })
            assertEquals(
                "y",
                executor.getRaw("missing", FRESH, refresh = false) {
                    // Prefetch pauses while it runs (architecture.md section 10.2, rule 2).
                    assertEquals(1, executor.foregroundInFlight.value)
                    ok("y")
                },
            )
            val calls = Calls({ httpError(429, "30") })
            val first = runCatching { executor.getRaw("a", FRESH, refresh = false, calls.call) }
            assertTrue(first.exceptionOrNull() is GarminException.RateLimited)
            // No retry, no wait: one request at once.
            assertEquals(1, calls.count)
            assertEquals(0L, elapsed)
            // The cooldown it started fails the next quiet read without a request.
            val next = Calls()
            val second = runCatching { executor.getRaw("b", FRESH, refresh = false, next.call) }
            assertTrue(second.exceptionOrNull() is GarminException.RateLimited)
            assertEquals(0, next.count)
        }
        assertTrue(executor.isCoolingDown())
        assertEquals(0, executor.foregroundInFlight.value)
        assertEquals(statusBefore, status.status.value)
    }

    @Test
    fun prefetchCountsOnlyRequestsThatGoToGarmin() = runTest {
        cache.put("cached", "x", nowMillis = START)
        val executor = executor()
        var requests = 0
        withContext(PrefetchRequest { requests++ }) {
            executor.getRaw("cached", FRESH, refresh = false) { httpError(500) }
            assertEquals(0, executor.foregroundInFlight.value)
            executor.getRaw("missing", FRESH, refresh = false) {
                // Prefetch never counts as a screen request.
                assertEquals(0, executor.foregroundInFlight.value)
                ok("y")
            }
        }
        assertEquals(1, requests)
    }

    @Test
    fun prefetchReExchangesOnceOnA401() = runTest {
        val executor = executor()
        var requests = 0
        val calls = Calls({ httpError(401) }, { ok("x") })
        val body = withContext(PrefetchRequest { requests++ }) {
            executor.getRaw("k", FRESH, refresh = false, calls.call)
        }
        assertEquals("x", body)
        assertEquals(2, requests)
        assertEquals(2, exchanges)
    }

    @Test
    fun prefetchOfflineLeavesTheStatusAlone() = runTest {
        val executor = executor()
        failure<GarminException.Network> {
            withContext(PrefetchRequest {}) {
                executor.getRaw("k", FRESH, refresh = false) { throw IOException("offline") }
            }
        }
        assertFalse(status.status.value.offline)
    }

    // ------------------------------------------------------------------ cache-only mode

    @Test
    fun aCacheOnlyPeekNeverExchangesTheKeyOrCallsGarmin() = runTest {
        cache.put("hit", "x", nowMillis = 0L)
        val executor = executor()
        val calls = Calls()
        assertEquals(
            "x",
            runCacheOnly {
                executor.getRaw("hit", FRESH, refresh = true, calls.call)
            },
        )
        assertNull(runCacheOnly { executor.getRaw("miss", FRESH, refresh = false, calls.call) })
        assertEquals(0, calls.count)
        assertEquals(0, exchanges)
    }

    // ------------------------------------------------------------------ streaming

    @Test
    fun streamReturnsTheOpenBodyAndNullForNoContent() = runTest {
        val executor = executor()
        assertEquals("zip", executor.stream("file") { ok("zip") }?.use { it.string() })
        assertNull(executor.stream("file") { noContent() })
        assertNull(cache.get("file"))
    }
}
