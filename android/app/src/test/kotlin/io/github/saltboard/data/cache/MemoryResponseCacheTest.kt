// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The memory level's eviction policy: bounded by body size and entry count, LRU order. */
class MemoryResponseCacheTest {
    private fun body(chars: Int) = "x".repeat(chars)

    @Test
    fun theLeastRecentlyUsedBodiesAreDroppedAboveTheSizeBudget() = runBlocking {
        val cache = MemoryResponseCache(maxChars = 100)
        cache.put("a", body(40), 1)
        cache.put("b", body(40), 2)
        cache.get("a") // a is now used more recently than b
        cache.put("c", body(40), 3)
        assertNull(cache.get("b"))
        assertNotNull(cache.get("a"))
        assertNotNull(cache.get("c"))
        assertEquals(80L, cache.sizeChars)
    }

    @Test
    fun severalSmallEntriesMakeRoomForOneLargeBody() = runBlocking {
        val cache = MemoryResponseCache(maxChars = 100)
        repeat(10) { cache.put("small$it", body(10), it.toLong()) }
        cache.put("large", body(75), 20)
        assertNotNull(cache.get("large"))
        // 75 + 2 × 10 fit; the 8 oldest small ones went.
        assertNull(cache.get("small7"))
        assertNotNull(cache.get("small8"))
        assertNotNull(cache.get("small9"))
        assertEquals(95L, cache.sizeChars)
    }

    @Test
    fun aBodyLargerThanTheBudgetIsNotKeptInMemory() = runBlocking {
        val cache = MemoryResponseCache(maxChars = 100)
        cache.put("a", body(10), 1)
        cache.put("huge", body(101), 2)
        assertNull(cache.get("huge"))
        assertNotNull(cache.get("a"))
        assertEquals(10L, cache.sizeChars)
    }

    /** A year of daily summaries is read once: it must not push out what the screens need. */
    @Test
    fun aWholeYearIsNotKeptInMemory() = runBlocking {
        val cache = MemoryResponseCache()
        cache.put("today", body(3_000), 1)
        cache.put("details", body(400_000), 2)
        cache.put("year", body(900_000), 3)
        assertNull(cache.get("year"))
        assertNotNull(cache.get("today"))
        assertNotNull(cache.get("details"))
    }

    @Test
    fun replacingAnEntryCountsOnlyTheNewBody() = runBlocking {
        val cache = MemoryResponseCache(maxChars = 100)
        cache.put("a", body(60), 1)
        cache.put("a", body(30), 2)
        assertEquals(30L, cache.sizeChars)
        assertEquals(2L, cache.get("a")?.storedAtMillis)
        // A replacement too large for the budget drops the old body as well (it is outdated).
        cache.put("a", body(200), 3)
        assertNull(cache.get("a"))
        assertEquals(0L, cache.sizeChars)
    }

    @Test
    fun noDataEntriesCountAsOneAndTheEntryLimitStillApplies() = runBlocking {
        val cache = MemoryResponseCache(maxChars = 1_000, maxEntries = 2)
        cache.put("a", null, 1)
        cache.put("b", null, 2)
        cache.put("c", null, 3)
        assertNull(cache.get("a"))
        assertNotNull(cache.get("b"))
        assertEquals(2L, cache.sizeChars)
    }

    @Test
    fun removeAndClearReleaseTheSize() = runBlocking {
        val cache = MemoryResponseCache(maxChars = 100)
        cache.put("a", body(20), 1)
        cache.put("b", body(30), 2)
        cache.remove(listOf("a", "missing"))
        assertEquals(30L, cache.sizeChars)
        cache.clear()
        assertEquals(0L, cache.sizeChars)
        assertNull(cache.get("b"))
    }
}
