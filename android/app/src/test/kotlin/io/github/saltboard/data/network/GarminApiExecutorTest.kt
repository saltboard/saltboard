// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.CredentialStore
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.cache.CachedResponse
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.repository.DataAgeCollector
import io.github.saltboard.data.repository.SyncStatusTracker
import io.github.saltboard.data.repository.runCacheOnly
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.RecordingDispatcher
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * Safety net for [GarminApiExecutor]: token exchange and the one
 * re-exchange after a 401, the 429 backoff with Retry-After and the shared cooldown, no-data
 * bodies, the cache around a call (fresh hits, refresh, stale fallback, in-flight dedupe), the
 * prefetch and cache-only modes, and that the key and token never end up in an error. Backoffs run
 * on virtual time: the executor's dispatcher and clock follow the test scheduler.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GarminApiExecutorTest {
    private val cache = MemoryResponseCache()
    private val status = SyncStatusTracker()
    private val store = KeyStore()
    private var exchanges = 0

    /** When set, the token endpoint fails with it (a rejected key, offline, ...). */
    private var exchangeError: GarminException? = null

    /** What the executor reported to the session ([GarminApiExecutor] `onAuthFailure`). */
    private val reported = mutableListOf<GarminException>()

    private val tokens = TokenManager(
        store,
        { key ->
            exchangeError?.let { throw it }
            check(key == API_KEY)
            exchanges++
            AccessToken("$TOKEN_PREFIX$exchanges", Long.MAX_VALUE)
        },
    )

    /** A stored key, no stored token: the first request exchanges the key. */
    private class KeyStore : CredentialStore {
        var token: AccessToken? = null
        override val hasApiKey: Flow<Boolean> = MutableStateFlow(true)

        override suspend fun apiKey() = API_KEY

        override suspend fun saveApiKey(key: String) = Unit

        override suspend fun token() = token

        override suspend fun saveToken(token: AccessToken) {
            this.token = token
        }

        override suspend fun clearToken() {
            token = null
        }

        override suspend fun clear() {
            token = null
        }
    }

    /** Answers with [responses] in order and records the bearer token each request carried. */
    private inner class Calls(vararg responses: () -> Response<ResponseBody>) {
        private val queue = ArrayDeque(responses.toList())
        val tokensSent = mutableListOf<String?>()
        val count get() = tokensSent.size

        val call: suspend () -> Response<ResponseBody> = {
            tokensSent += tokens.currentToken()
            check(queue.isNotEmpty()) { "Unexpected request #${tokensSent.size}" }
            queue.removeFirst()()
        }
    }

    private fun TestScope.executor(
        maxRetries: Int = 3,
        cache: ResponseCache = this@GarminApiExecutorTest.cache,
        compute: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
    ) = GarminApiExecutor(
        tokens = tokens,
        cache = cache,
        fence = SessionFence(),
        clock = FakeClock(millisAt = { START + testScheduler.currentTime }),
        maxRateLimitRetries = maxRetries,
        status = status,
        io = StandardTestDispatcher(testScheduler),
        compute = compute,
        onAuthFailure = { reported += it },
    )

    private val TestScope.elapsed: Long get() = testScheduler.currentTime

    // ------------------------------------------------------------------ token exchange and 401

    @Test
    fun theKeyIsExchangedOnceAndTheTokenReused() = runTest {
        val executor = executor()
        val calls = Calls({ ok("a") }, { ok("b") })
        assertEquals("a", executor.getRaw("one", FRESH, refresh = false, calls.call))
        assertEquals("b", executor.getRaw("two", FRESH, refresh = false, calls.call))
        assertEquals(1, exchanges)
        assertEquals(listOf("${TOKEN_PREFIX}1", "${TOKEN_PREFIX}1"), calls.tokensSent)
    }

    @Test
    fun a401ExchangesTheKeyAgainOnceAndRetries() = runTest {
        val executor = executor()
        val calls = Calls({ httpError(401) }, { ok("data") })
        assertEquals("data", executor.getRaw("k", FRESH, refresh = false, calls.call))
        assertEquals(2, exchanges)
        assertEquals(listOf("${TOKEN_PREFIX}1", "${TOKEN_PREFIX}2"), calls.tokensSent)
        assertEquals("${TOKEN_PREFIX}2", store.token?.value)
    }

    @Test
    fun aSecond401IsUnauthorizedAndNeedsALogin() = runTest {
        val executor = executor()
        val calls = Calls({ httpError(401) }, { httpError(401) })
        val error = failure<GarminException.Unauthorized> {
            executor.getRaw("k", FRESH, refresh = false, calls.call)
        }
        assertTrue(error.requiresLogin)
        assertEquals(2, calls.count)
        assertEquals(2, exchanges)
    }

    @Test
    fun parallel401sCauseOneReExchange() = runTest {
        val executor = executor()
        val arrived = mutableSetOf<String>()
        val allFailed = CompletableDeferred<Unit>()
        val keys = listOf("a", "b", "c")
        fun call(key: String): suspend () -> Response<ResponseBody> = {
            if (arrived.add(key)) {
                // Every request is sent with the first token before any of them sees its 401.
                if (arrived.size == keys.size) allFailed.complete(Unit)
                allFailed.await()
                httpError(401)
            } else {
                ok(key)
            }
        }
        val results = keys.map { key ->
            async { executor.getRaw(key, FRESH, refresh = false, call(key)) }
        }.map { it.await() }
        assertEquals(keys, results)
        assertEquals(2, exchanges)
    }

    @Test
    fun aRejectedKeyFailsBeforeAnyDataRequest() = runTest {
        exchangeError = GarminException.InvalidApiKey(401)
        val executor = executor()
        val calls = Calls()
        val error = failure<GarminException.InvalidApiKey> {
            executor.getRaw("k", FRESH, refresh = false, calls.call)
        }
        assertTrue(error.requiresLogin)
        assertEquals(0, calls.count)
    }

    // ---------------------------------------------------------- auth failures reach the session

    @Test
    fun aKeyRejectedByTheTokenExchangeIsReportedOnce() = runTest {
        for (code in listOf(401, 403)) {
            reported.clear()
            exchangeError = GarminException.InvalidApiKey(code)
            val error = failure<GarminException.InvalidApiKey> {
                executor().getRaw("k$code", FRESH, refresh = false, Calls().call)
            }
            assertEquals(listOf<GarminException>(error), reported)
        }
    }

    @Test
    fun a401AfterTheReExchangeIsReported() = runTest {
        val calls = Calls({ httpError(401) }, { httpError(401) })
        val error = failure<GarminException.Unauthorized> {
            executor().getRaw("k", FRESH, refresh = false, calls.call)
        }
        assertEquals(listOf<GarminException>(error), reported)
    }

    @Test
    fun a401FixedByTheReExchangeIsNotReported() = runTest {
        val calls = Calls({ httpError(401) }, { ok("data") })
        assertEquals("data", executor().getRaw("k", FRESH, refresh = false, calls.call))
        assertTrue(reported.isEmpty())
    }

    @Test
    fun errorsThatKeepTheLoginAreNotReported() = runTest {
        val executor = executor(maxRetries = 0)
        failure<GarminException.Http> {
            executor.getRaw("a", FRESH, refresh = false, Calls({ httpError(403) }).call)
        }
        failure<GarminException.NotFound> {
            executor.getRaw("b", FRESH, refresh = false, Calls({ httpError(404) }).call)
        }
        failure<GarminException.Http> {
            executor.getRaw("c", FRESH, refresh = false, Calls({ httpError(500) }).call)
        }
        failure<GarminException.Network> {
            executor.getRaw("d", FRESH, refresh = false) { throw IOException("offline") }
        }
        failure<GarminException.RateLimited> {
            executor.getRaw("e", FRESH, refresh = false, Calls({ httpError(429, "120") }).call)
        }
        assertTrue(reported.isEmpty())
    }

    @Test
    fun aPrefetchAuthFailureIsReportedToo() = runTest {
        val calls = Calls({ httpError(401) }, { httpError(401) })
        failure<GarminException.Unauthorized> {
            withContext(PrefetchRequest {}) {
                executor().getRaw("k", FRESH, refresh = false, calls.call)
            }
        }
        assertEquals(1, reported.size)
    }

    @Test
    fun anUnexpectedTokenFailureIsWrapped() = runTest {
        val executor = GarminApiExecutor(
            TokenManager(KeyStore(), { throw IllegalStateException("keystore") }),
            cache,
            SessionFence(),
            io = StandardTestDispatcher(testScheduler),
        )
        failure<GarminException.Unexpected> {
            executor.getRaw("k", FRESH, refresh = false) { ok("x") }
        }
    }

    // ------------------------------------------------------------------ 429

    @Test
    fun retryAfterIsWaitedOutThenTheRequestIsRetried() = runTest {
        val executor = executor()
        val calls = Calls({ httpError(429, retryAfter = "2") }, { ok("x") })
        assertEquals("x", executor.getRaw("k", FRESH, refresh = false, calls.call))
        assertEquals(2, calls.count)
        assertEquals(2_000L, elapsed)
        // The short wait is shared: the status shows it, and it is over now.
        assertEquals(START + 2_000L, status.status.value.rateLimitedUntilMillis)
        assertFalse(executor.isCoolingDown())
    }

    @Test
    fun withoutRetryAfterItBacksOffTwoFourEightSecondsThenGivesUp() = runTest {
        val executor = executor()
        val calls =
            Calls({ httpError(429) }, { httpError(429) }, { httpError(429) }, { httpError(429) })
        val error = failure<GarminException.RateLimited> {
            executor.getRaw("k", FRESH, refresh = false, calls.call)
        }
        assertNull(error.retryAfterSeconds)
        assertEquals(4, calls.count)
        assertEquals(14_000L, elapsed)
        // Five minutes of shared cooldown after giving up.
        assertTrue(executor.isCoolingDown())
        assertEquals(START + 14_000L + 300_000L, status.status.value.rateLimitedUntilMillis)
    }

    @Test
    fun aRetryAfterLongerThanAMinuteIsNotRetriedEarly() = runTest {
        val executor = executor()
        val calls = Calls({ httpError(429, retryAfter = "300") })
        val error = failure<GarminException.RateLimited> {
            executor.getRaw("k", FRESH, refresh = false, calls.call)
        }
        assertEquals(300L, error.retryAfterSeconds)
        assertEquals(1, calls.count)
        assertEquals(0L, elapsed)
        assertEquals(START + 300_000L, status.status.value.rateLimitedUntilMillis)
        assertTrue(executor.isCoolingDown())
    }

    @Test
    fun aRetryAfterOfAMinuteIsStillWaitedOut() = runTest {
        val executor = executor()
        val calls = Calls({ httpError(429, retryAfter = "60") }, { ok("x") })
        assertEquals("x", executor.getRaw("k", FRESH, refresh = false, calls.call))
        assertEquals(60_000L, elapsed)
    }

    @Test
    fun oneRequestWaitsAtMostAMinuteInTotal() = runTest {
        val executor = executor()
        // 40 s waited, then a second 40 s would pass the 60 s total: give up instead.
        val calls = Calls({ httpError(429, "40") }, { httpError(429, "40") })
        failure<GarminException.RateLimited> {
            executor.getRaw("k", FRESH, refresh = false, calls.call)
        }
        assertEquals(2, calls.count)
        assertEquals(40_000L, elapsed)
        assertTrue(executor.isCoolingDown())
    }

    @Test
    fun aSharedCooldownWaitCountsTowardsTheTotalWait() = runTest {
        val executor = executor()
        val firstCalls = Calls({ httpError(429, "50") }, { ok("1") })
        val first = async { executor.getRaw("first", FRESH, refresh = false, firstCalls.call) }
        runCurrent()
        // The second request waits out the first one's 50 s, then gets a 429 of its own asking for
        // 20 s more: 70 s in total is over the cap, so it gives up at once.
        val secondCalls = Calls({ httpError(429, "20") })
        val second = async {
            runCatching { executor.getRaw("second", FRESH, refresh = false, secondCalls.call) }
        }
        assertEquals("1", first.await())
        assertTrue(second.await().exceptionOrNull() is GarminException.RateLimited)
        assertEquals(1, secondCalls.count)
        assertEquals(50_000L, elapsed)
    }

    @Test
    fun aLongCooldownFailsOtherRequestsFastUntilItEnds() = runTest {
        val executor = executor(maxRetries = 0)
        failure<GarminException.RateLimited> {
            executor.getRaw("first", FRESH, refresh = false) { httpError(429, retryAfter = "120") }
        }
        val calls = Calls({ ok("later") })
        val error = failure<GarminException.RateLimited> {
            executor.getRaw("second", FRESH, refresh = false, calls.call)
        }
        assertEquals(120L, error.retryAfterSeconds)
        assertEquals(0, calls.count)
        assertEquals(0L, elapsed)

        delay(120_000L)
        assertFalse(executor.isCoolingDown())
        assertEquals("later", executor.getRaw("second", FRESH, refresh = false, calls.call))
    }

    @Test
    fun aShortCooldownIsWaitedOutByOtherRequests() = runTest {
        val executor = executor()
        val firstCalls = Calls({ httpError(429, "5") }, { ok("1") })
        val first = async { executor.getRaw("first", FRESH, refresh = false, firstCalls.call) }
        runCurrent()
        var sentAt = -1L
        val second = async {
            executor.getRaw("second", FRESH, refresh = false) {
                sentAt = elapsed
                ok("2")
            }
        }
        assertEquals("1", first.await())
        assertEquals("2", second.await())
        assertEquals(5_000L, sentAt)
    }

    @Test
    fun aRateLimitWithACachedBodyServesTheStaleBody() = runTest {
        cache.put("k", "old", nowMillis = START - 3_600_000L)
        val executor = executor(maxRetries = 0)
        assertEquals("old", executor.getRaw("k", FRESH, refresh = false) { httpError(429, "60") })
        assertTrue(executor.isCoolingDown())
    }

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

    // ------------------------------------------------------------------ secrets

    @Test
    fun errorsNeverContainTheKeyOrTheToken() = runTest {
        val executor = executor(maxRetries = 0)
        val errors = mutableListOf<Throwable>()
        suspend fun collect(key: String, call: suspend () -> Response<ResponseBody>) {
            try {
                executor.getRaw(key, FRESH, refresh = false, call)
            } catch (e: GarminException) {
                errors += e
            }
        }
        collect("unauthorized", Calls({ httpError(401) }, { httpError(401) }).call)
        collect("missing") { httpError(404) }
        collect("server") { httpError(503) }
        collect("offline") { throw IOException("connection reset") }
        collect("limited") { httpError(429, "60") }
        delay(60_000L)
        exchangeError = GarminException.InvalidApiKey(403)
        tokens.invalidate()
        collect("rejected") { ok("never") }
        assertEquals(6, errors.size)
        val secrets = listOf(API_KEY, TOKEN_PREFIX)
        errors.forEach { error ->
            generateSequence(error) { it.cause }.forEach { e ->
                secrets.forEach { secret ->
                    assertFalse("$e leaks a secret", e.toString().contains(secret))
                    assertFalse("$e leaks a secret", e.message.orEmpty().contains(secret))
                }
            }
        }
        assertFalse(AccessToken("${TOKEN_PREFIX}9", 0L).toString().contains(TOKEN_PREFIX))
    }

    private companion object {
        const val API_KEY = "synthetic-personal-api-key-0001"
        const val TOKEN_PREFIX = "synthetic-jwt-"
        val START: Long = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli()
        val TODAY: LocalDate = LocalDate.parse("2026-12-05")
        val FRESH = Freshness.MaxAge(60_000L)

        fun ok(body: String): Response<ResponseBody> = Response.success(body.toResponseBody())

        fun noContent(): Response<ResponseBody> = Response.success(204, "".toResponseBody())

        fun httpError(code: Int, retryAfter: String? = null): Response<ResponseBody> {
            val raw = okhttp3.Response.Builder()
                .request(Request.Builder().url("https://example.invalid/").build())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("HTTP $code")
                .apply { if (retryAfter != null) header("Retry-After", retryAfter) }
                .build()
            return Response.error("".toResponseBody(), raw)
        }

        /** Runs [block] and returns its failure, which must be a [T]. */
        suspend inline fun <reified T : Throwable> failure(block: suspend () -> Unit): T {
            try {
                block()
            } catch (e: Throwable) {
                if (e is T) return e
                throw AssertionError("Expected ${T::class.simpleName}, got $e", e)
            }
            throw AssertionError("Expected ${T::class.simpleName}, nothing was thrown")
        }
    }
}
