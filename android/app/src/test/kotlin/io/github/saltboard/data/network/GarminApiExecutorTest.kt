// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.request.PrefetchRequest
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * Safety net for [GarminApiExecutor]: token exchange and the one re-exchange after a 401, the 429
 * backoff with Retry-After and the shared cooldown, and that the key and token never end up in an
 * error. No-data bodies, the cache and the prefetch and cache-only modes are in
 * [GarminApiExecutorCacheTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GarminApiExecutorTest : GarminApiExecutorTestBase() {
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
            withContext(PrefetchRequest()) {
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
}
