// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.network.HttpClients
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
import org.junit.Test

/**
 * A day Garmin has no fitness age for answers 404 (architecture.md §3 "No data"): it is cached as
 * no data under the usual data-age rules, so a settled day is never asked again and the Snapshot
 * peek finds it (the Fitness card draws from the cache). Real repository, executor and OkHttp
 * clients over a fake transport that answers 404 to every fitness-age request.
 */
class FitnessAgeCacheTest {
    private val today = LocalDate.parse("2026-12-05")
    private var clock = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli()
    private var requests = 0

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
                    .code(404)
                    .message("HTTP 404")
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
                clock = { clock },
                zone = { ZoneOffset.UTC },
            ),
            cache = cache,
            today = { today },
            nowMillis = { clock },
            zone = { ZoneOffset.UTC },
        )
    }

    @Test
    fun aFitnessAge404IsCachedAsNoData() = runBlocking {
        val repo = repository()
        val start = today.minusDays(SnapshotWindow.MONTHS.baselineDays.toLong())
        assertNull(repo.fitnessAge(today))
        assertNull(repo.fitnessAge(start))
        assertEquals(2, requests)
        // An hour later the window's start day is settled: never asked again.
        clock += 60 * 60_000L
        assertNull(repo.fitnessAge(start))
        assertEquals(2, requests)
        // The cache-only peek finds both days (today's stale one included), no request.
        val peeked = repo.cachedOnly {
            repo.fitnessAge(today)
            repo.fitnessAge(start)
            true
        }
        assertEquals(true, peeked)
        assertEquals(2, requests)
    }
}
