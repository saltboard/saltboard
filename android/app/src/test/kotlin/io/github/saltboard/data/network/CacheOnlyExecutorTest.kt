// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.request.runCacheOnly
import io.github.saltboard.testing.fakeTokens
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A cache-only peek (GarminRepository.cachedOnly) serves the cache, stale or not, and never calls
 * Garmin.
 */
class CacheOnlyExecutorTest {
    private val day = LocalDate.parse("2026-12-03")

    @Test
    fun servesStaleCacheWithoutCallingGarmin() = runTest {
        val cache = MemoryResponseCache()
        // Stored long ago for a live day: stale for a normal request.
        cache.put("sleep/day/$day", "{}", nowMillis = 0L)
        val executor = GarminApiExecutor(fakeTokens(), cache, SessionFence())
        var calls = 0
        val body = runCacheOnly {
            executor.getRaw("sleep/day/$day", Freshness.Days(day), refresh = false) {
                calls++
                error("no network in a peek")
            }
        }
        assertEquals("{}", body)
        assertEquals(0, calls)
    }

    @Test
    fun missIsNullAndCallsNothing() = runTest {
        val executor = GarminApiExecutor(fakeTokens(), MemoryResponseCache(), SessionFence())
        var calls = 0
        val body = runCacheOnly {
            executor.getRaw("sleep/day/$day", Freshness.Days(day), refresh = false) {
                calls++
                error("no network in a peek")
            }
        }
        assertNull(body)
        assertTrue(calls == 0)
    }
}
