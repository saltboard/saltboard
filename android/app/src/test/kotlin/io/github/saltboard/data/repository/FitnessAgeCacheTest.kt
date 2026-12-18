// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.network.HttpClients
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.fakeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A day Garmin has no fitness age for answers 404 (architecture.md §3 "No data"): it is cached as
 * no data under the usual data-age rules, so a settled day is never asked again, today's answer is
 * asked again once it is stale, and a cache-only peek finds both (a screen draws its fitness age
 * from the cache). Any other error still fails and is not cached. Real repository, executor and
 * OkHttp clients over a fake transport that answers [status] to every request.
 */
class FitnessAgeCacheTest {
    private val today = LocalDate.parse("2026-12-05")
    private var clock = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli()
    private var requests = 0

    /** What the fake Garmin answers, with an empty body. */
    private var status = 404

    private fun repository(): DefaultGarminRepository {
        val tokens = fakeTokens()
        val base = HttpClients.base("Saltboard-test", debugLogging = false)
        val client = HttpClients.api(base, tokens)
            .newBuilder()
            .addInterceptor { chain ->
                requests++
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(status)
                    .message("HTTP $status")
                    .body("".toResponseBody())
                    .build()
            }
            .build()
        val cache = MemoryResponseCache()
        return DefaultGarminRepository(
            api = HttpClients.retrofit(client),
            executor = GarminApiExecutor(
                tokens,
                cache,
                SessionFence(),
                clock = FakeClock(millisAt = { clock }, zoneAt = { ZoneOffset.UTC }),
            ),
            cache = cache,
            clock = FakeClock({ today }, { clock }, { ZoneOffset.UTC }),
        )
    }

    @Test
    fun aFitnessAge404IsCachedAsNoData() = runBlocking {
        val repo = repository()
        val start = today.minusDays(SETTLED_DAYS_AGO)
        assertNull(repo.fitnessAge(today))
        assertNull(repo.fitnessAge(start))
        assertEquals(2, requests)
        // The earlier day is settled: never asked again.
        assertNull(repo.fitnessAge(start))
        assertEquals(2, requests)
        // Six minutes later today's "no data" is stale: the peek still finds it (no request) ...
        clock += 6 * 60_000L
        val peeked = repo.cachedOnly {
            repo.fitnessAge(today)
            repo.fitnessAge(start)
            true
        }
        assertEquals(true, peeked)
        assertEquals(2, requests)
        // ... and the next load asks Garmin again; the settled day still is not.
        assertNull(repo.fitnessAge(today))
        assertNull(repo.fitnessAge(start))
        assertEquals(3, requests)
    }

    @Test
    fun anotherErrorStillFailsAndIsNotCached() = runBlocking {
        val repo = repository()
        status = 500
        val start = today.minusDays(SETTLED_DAYS_AGO)
        assertTrue(runCatching { repo.fitnessAge(start) }.exceptionOrNull() is GarminException.Http)
        assertEquals(1, requests)
        assertNull(repo.cachedOnly { repo.fitnessAge(start) })
        // Garmin answers 404 now: asked again, then cached as no data.
        status = 404
        assertNull(repo.fitnessAge(start))
        assertEquals(2, requests)
    }

    private companion object {
        /** A past day whose fitness age is settled. */
        const val SETTLED_DAYS_AGO = 90L
    }
}
