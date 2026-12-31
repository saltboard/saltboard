// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** How a part goes into the parts of a page, on a page of two parts of different types. */
class PagePartsTest {
    private enum class Key { Name, Count }

    private data class Page(
        val date: LocalDate = LocalDate.parse("2026-12-03"),
        val name: Part<String>? = null,
        val count: Part<Int>? = null,
        override val fetchedAt: Map<Key, Long> = emptyMap(),
    ) : PageParts<Page, Key> {
        override fun withAges(ages: Map<Key, Long>) = copy(fetchedAt = ages)
    }

    private val name = PartSlot<Page, Key, String>(Key.Name, { name }) { copy(name = it) }

    /** Reads the night of the page, so that it goes through the cache of the fake. */
    private val count = object : PartRequest<Page, Key, Int>(
        Key.Count,
        { count },
        { copy(count = it) },
    ) {
        override suspend fun load(
            repository: GarminRepository,
            parts: Page,
            refresh: Boolean,
        ): Fetched<Part<Int>> {
            val read = loadPart { repository.sleep(parts.date, refresh) }
            return Fetched(read.map { COUNT }, null)
        }
    }

    private val broken = GarminException.Http(500, "/synthetic")
    private val busy = GarminException.Http(503, "/synthetic")
    private val failed = Fetched(Part.Failed(broken), null)

    private fun loaded(value: String, at: Long? = null) = Fetched(Part.Loaded(value), at)

    @Test
    fun aValueReplacesWhatIsThereWithItsAge() {
        val first = name.merge(Page(), loaded("a", at = 1L))
        assertEquals(Page(name = Part.Loaded("a"), fetchedAt = mapOf(Key.Name to 1L)), first)
        assertEquals(
            Page(name = Part.Loaded("b"), fetchedAt = mapOf(Key.Name to 2L)),
            name.merge(first, loaded("b", at = 2L)),
        )
        assertEquals("final", Page(name = Part.Loaded("b")), name.merge(first, loaded("b")))
    }

    @Test
    fun aFailureReplacesOnlyAFailure() {
        val value = name.merge(Page(), loaded("a", at = 1L))
        assertSame(value, name.merge(value, failed))
        val failure = name.merge(Page(), failed)
        assertEquals(Page(name = Part.Failed(broken)), failure)
        val later = name.merge(failure, Fetched(Part.Failed(busy), null))
        assertEquals(Page(name = Part.Failed(busy)), later)
    }

    /**
     * Parts that arrive together do not undo each other: each goes into what is on hand by then.
     */
    @Test
    fun anArrivalGoesIntoThePartsOnHandByThen() = runTest {
        val asked = Page()
        val counted = count.arrive(FakeGarminRepository(), asked, refresh = false)
        val named = name.merge(asked, loaded("a", at = 1L))
        assertEquals(named.copy(count = Part.Loaded(COUNT)), counted.into(named))
        assertNull(counted.error)
        assertEquals(broken, name.arrival(failed).error)
    }

    @Test
    fun aGapIsFilledOnce() {
        val cached = name.arrival(loaded("cached", at = 1L))
        assertEquals(Part.Loaded("cached"), cached.intoGap(Page()).name)
        val value = name.merge(Page(), loaded("a", at = 2L))
        assertSame(value, cached.intoGap(value))
        val failure = name.merge(Page(), failed)
        assertSame(failure, cached.intoGap(failure))
    }

    @Test
    fun aPeekNeverAsksGarminAndNeverFails() = runTest {
        val repository = FakeGarminRepository()
        assertNull(count.peek(repository, Page()))
        assertEquals(emptyList<String>(), repository.network)
        count.arrive(repository, Page(), refresh = false)
        val peeked = count.peek(repository, Page())!!
        assertEquals(Part.Loaded(COUNT), peeked.into(Page()).count)
        assertEquals(1, repository.network.size)
    }

    private companion object {
        const val COUNT = 3
    }
}
