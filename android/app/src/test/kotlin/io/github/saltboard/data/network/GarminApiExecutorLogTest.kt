// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.devlog.NetworkLogEntry.Kind
import io.github.saltboard.data.devlog.NetworkLogLevel
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.fakeTokens
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * The basic level of the developer options' log records the cache decisions and the failed loads
 * of [GarminApiExecutor] (#224), with the cache key redacted.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GarminApiExecutorLogTest {
    private val log = NetworkLog(FakeClock(LocalDate.of(2026, 12, 18))).apply {
        setLevel(NetworkLogLevel.Basic)
    }
    private val cache = MemoryResponseCache()

    private fun TestScope.executor() = GarminApiExecutor(
        tokens = fakeTokens(),
        cache = cache,
        fence = SessionFence(),
        clock = FakeClock(millisAt = { testScheduler.currentTime }),
        io = StandardTestDispatcher(testScheduler),
        compute = StandardTestDispatcher(testScheduler),
        log = log,
    )

    private fun kinds() = log.entries.value.map { it.kind }

    @Test
    fun aFreshCacheHitIsLogged() = runTest {
        val executor = executor()
        executor.getRaw("sleep/2026-12-01", FRESH, refresh = false) { ok("{}") }
        executor.getRaw("sleep/2026-12-01", FRESH, refresh = false) { error("no request") }
        assertEquals(listOf(Kind.CacheFresh), kinds())
        assertEquals("sleep/{date}", log.entries.value.single().target)
    }

    @Test
    fun aFailedLoadIsLoggedWithItsStatus() = runTest {
        val executor = executor()
        val load = runCatching {
            executor.getRaw("hrv/2026-12-01", FRESH, refresh = false) { httpError(500) }
        }
        assertTrue(load.isFailure)
        val entry = log.entries.value.single()
        assertEquals(Kind.LoadFailed, entry.kind)
        assertEquals("Http 500", entry.detail)
        assertEquals("hrv/{date}", entry.target)
    }

    @Test
    fun aStaleAnswerWhenOfflineIsLogged() = runTest {
        val executor = executor()
        executor.getRaw("hr/2026-12-01", FRESH, refresh = false) { ok("{}") }
        advanceTimeBy(1_000)
        val body = executor.getRaw("hr/2026-12-01", FRESH, refresh = true) {
            throw IOException("offline")
        }
        assertEquals("{}", body)
        val entry = log.entries.value.first()
        assertEquals(Kind.CacheStale, entry.kind)
        assertEquals(GarminException.Network::class.java.simpleName, entry.detail)
    }

    @Test
    fun nothingIsLoggedWhileTheLogIsOff() = runTest {
        log.setLevel(NetworkLogLevel.Off)
        val executor = executor()
        executor.getRaw("sleep/2026-12-01", FRESH, refresh = false) { ok("{}") }
        executor.getRaw("sleep/2026-12-01", FRESH, refresh = false) { ok("{}") }
        assertTrue(kinds().isEmpty())
    }

    private companion object {
        val FRESH = Freshness.MaxAge(60_000L)

        fun ok(body: String): Response<ResponseBody> = Response.success(body.toResponseBody())

        fun httpError(code: Int): Response<ResponseBody> {
            val raw = okhttp3.Response.Builder()
                .request(Request.Builder().url("https://example.invalid/").build())
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("HTTP $code")
                .build()
            return Response.error("".toResponseBody(), raw)
        }
    }
}
