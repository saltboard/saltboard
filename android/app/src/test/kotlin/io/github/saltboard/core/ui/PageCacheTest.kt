// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pages a paged screen keeps: bounded, newest last, the oldest handed to the evict hook. */
class PageCacheTest {
    @Test
    fun keepsAtMostItsCapacityAndDropsTheOldest() {
        val evicted = mutableListOf<Int>()
        val cache = PageCache<Int, String>(capacity = 2) { evicted += it }
        cache[1] = "a"
        cache[2] = "b"
        cache[3] = "c"
        assertEquals(listOf(1), evicted)
        assertFalse(1 in cache)
        assertNull(cache[1])
        assertEquals("c", cache[3])
    }

    @Test
    fun puttingAPageAgainMakesItTheNewest() {
        val evicted = mutableListOf<Int>()
        val cache = PageCache<Int, String>(capacity = 2) { evicted += it }
        cache[1] = "a"
        cache[2] = "b"
        cache[1] = "a2"
        cache[3] = "c"
        assertEquals(listOf(2), evicted)
        assertEquals("a2", cache[1])
        assertTrue(3 in cache)
    }

    @Test
    fun pickReturnsTheKeptPagesInTheGivenOrder() {
        val cache = PageCache<Int, String>(capacity = 5)
        cache[1] = "a"
        cache[3] = "c"
        assertEquals(mapOf(3 to "c", 1 to "a"), cache.pick(listOf(3, 2, 1)))
        assertEquals(listOf(3, 1), cache.pick(listOf(3, 2, 1)).keys.toList())
    }
}
