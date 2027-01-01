// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.CredentialStore
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.request.SyncStatusTracker
import io.github.saltboard.testing.FakeClock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/**
 * The executor of the [GarminApiExecutor] tests ([GarminApiExecutorTest],
 * [GarminApiExecutorCacheTest]) and what it talks to: a stored key without a token, a token
 * endpoint that counts its exchanges, the sync status, a memory cache and scripted responses.
 * Backoffs run on virtual time: the executor's dispatcher and clock follow the test scheduler.
 */
@OptIn(ExperimentalCoroutinesApi::class)
open class GarminApiExecutorTestBase {
    protected val cache = MemoryResponseCache()
    protected val status = SyncStatusTracker()
    protected val store = KeyStore()
    protected var exchanges = 0

    /** When set, the token endpoint fails with it (a rejected key, offline, ...). */
    protected var exchangeError: GarminException? = null

    /** What the executor reported to the session ([GarminApiExecutor] `onAuthFailure`). */
    protected val reported = mutableListOf<GarminException>()

    protected val tokens = TokenManager(
        store,
        { key ->
            exchangeError?.let { throw it }
            check(key == API_KEY)
            exchanges++
            AccessToken("$TOKEN_PREFIX$exchanges", Long.MAX_VALUE)
        },
    )

    /** A stored key, no stored token: the first request exchanges the key. */
    protected class KeyStore : CredentialStore {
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
    protected inner class Calls(vararg responses: () -> Response<ResponseBody>) {
        private val queue = ArrayDeque(responses.toList())
        val tokensSent = mutableListOf<String?>()
        val count get() = tokensSent.size

        val call: suspend () -> Response<ResponseBody> = {
            tokensSent += tokens.currentToken()
            check(queue.isNotEmpty()) { "Unexpected request #${tokensSent.size}" }
            queue.removeFirst()()
        }
    }

    protected fun TestScope.executor(
        maxRetries: Int = 3,
        cache: ResponseCache = this@GarminApiExecutorTestBase.cache,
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
        onAuthFailure = { error, _ -> reported += error },
    )

    protected val TestScope.elapsed: Long get() = testScheduler.currentTime

    protected companion object {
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
