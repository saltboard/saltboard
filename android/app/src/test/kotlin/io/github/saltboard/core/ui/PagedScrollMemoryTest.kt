// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PagedScrollMemoryTest {
    @Test
    fun startsAtTheTop() {
        val memory = PagedScrollMemory()
        assertEquals(0, memory.index)
        assertEquals(0, memory.offset)
    }

    @Test
    fun keepsTheLastPositionForTheNextPage() {
        val memory = PagedScrollMemory()
        memory.record(index = 4, offset = 120)
        memory.record(index = 5, offset = 30)
        assertEquals(5, memory.index)
        assertEquals(30, memory.offset)
    }

    @Test
    fun tabReselectResetsToTheTop() {
        val memory = PagedScrollMemory(index = 3, offset = 80)
        memory.reset()
        assertEquals(0, memory.index)
        assertEquals(0, memory.offset)
    }

    @Test
    fun negativeValuesAreClamped() {
        val memory = PagedScrollMemory()
        memory.record(index = -1, offset = -5)
        assertEquals(0, memory.index)
        assertEquals(0, memory.offset)
    }
}
