// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.request.CacheOnlyRequest
import io.github.saltboard.testing.FakeGarminRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the parts of a page are loaded, on pages of three parts whose requests the test answers. */
@OptIn(ExperimentalCoroutinesApi::class)
class PartLoaderTest {
    private enum class Key { A, B, C }

    private data class Page(
        val name: String,
        val values: Map<Key, Part<Int>> = emptyMap(),
        override val fetchedAt: Map<Key, Long> = emptyMap(),
    ) : PageParts<Page, Key> {
        override fun withAges(ages: Map<Key, Long>) = copy(fetchedAt = ages)
    }

    /** Waits for the test's answer, or reads [cached]. */
    private inner class Request(key: Key) :
        PartRequest<Page, Key, Int>(key, { values[key] }, { copy(values = values + (key to it)) }) {
        override suspend fun load(
            repository: GarminRepository,
            parts: Page,
            refresh: Boolean,
        ): Fetched<Part<Int>> {
            if (currentCoroutineContext()[CacheOnlyRequest] != null) {
                duringPeek()
                return Fetched(cached[key]?.let { Part.Loaded(it) } ?: Part.Failed(broken), null)
            }
            asked += "${parts.name}/$key/$refresh"
            return Fetched(answers.getValue(key).await(), null)
        }
    }

    private val broken = GarminException.Http(500, "/synthetic")
    private val busy = GarminException.Http(503, "/synthetic")
    private val asked = mutableListOf<String>()
    private val answers = Key.entries.associateWithTo(mutableMapOf()) { newAnswer() }
    private val cached = mutableMapOf<Key, Int>()
    private var duringPeek: () -> Unit = {}
    private var requests = Key.entries.map { Request(it) }

    /** What each rebuild saw, and the gate it waits at while set. */
    private val rebuilt = mutableListOf<Page>()
    private var gate: CompletableDeferred<Unit>? = null

    private val loader = PartLoader<String, Page, Key>(
        FakeGarminRepository(),
        empty = { Page(it) },
        requests = { requests },
        rebuild = { page ->
            rebuilt += loaderPage(page)
            gate?.await()
        },
    )

    private fun loaderPage(page: String): Page = loader[page]

    private fun newAnswer() = CompletableDeferred<Part<Int>>()

    private fun answer(key: Key, value: Int) = answers.getValue(key).complete(Part.Loaded(value))

    private fun fail(key: Key, error: GarminException) =
        answers.getValue(key).complete(Part.Failed(error))

    private fun valuesOf(page: String) = loader[page].values.mapValues { it.value.valueOrNull }

    @Test
    fun anArrivalIsMergedThenToldAndRebuiltAlone() = runTest {
        val told = mutableListOf<Pair<Key, Int?>>()
        launch { loader.load("one", refresh = true) { told += it to valuesOf("one")[it] } }
        runCurrent()
        assertEquals(listOf("one/A/true", "one/B/true", "one/C/true"), asked)
        assertTrue(rebuilt.isEmpty())
        answer(Key.B, 2)
        runCurrent()
        assertEquals(listOf<Pair<Key, Int?>>(Key.B to 2), told)
        assertEquals(listOf(loader["one"]), rebuilt)
        assertEquals(mapOf<Key, Int?>(Key.B to 2), valuesOf("one"))
        answer(Key.A, 1)
        answer(Key.C, 3)
    }

    @Test
    fun arrivalsDuringARebuildShareTheNextAndTheLastIsShown() = runTest {
        val slow = CompletableDeferred<Unit>().also { gate = it }
        val load = launch { loader.load("one", refresh = false) }
        runCurrent()
        for (key in Key.entries) {
            answer(key, key.ordinal)
            runCurrent()
        }
        assertEquals(1, rebuilt.size)
        assertTrue("until the last one is shown", load.isActive)
        gate = null
        slow.complete(Unit)
        runCurrent()
        assertEquals(listOf(setOf(Key.A), Key.entries.toSet()), rebuilt.map { it.values.keys })
        assertTrue(load.isCompleted)
    }

    /** A failure that kept a value on hand is one all the same: a pull reports it. */
    @Test
    fun theFailuresComeBackInTheOrderTheyArrive() = runTest {
        loader["one"] = Page("one", mapOf(Key.A to Part.Loaded(1)))
        val told = mutableListOf<Key>()
        val failures = async { loader.load("one", refresh = false) { told += it } }
        runCurrent()
        fail(Key.C, busy)
        runCurrent()
        answer(Key.B, 2)
        runCurrent()
        fail(Key.A, broken)
        assertEquals(listOf(Key.C to busy, Key.A to broken), failures.await().toList())
        assertEquals(mapOf(Key.A to 1, Key.B to 2, Key.C to null), valuesOf("one"))
        assertEquals("failures too", listOf(Key.C, Key.B, Key.A), told)
    }

    @Test
    fun aLostLoginCancelsTheCallerOnly() = runTest {
        var reached = false
        val load = launch {
            loader.load("one", refresh = false)
            reached = true
        }
        runCurrent()
        answer(Key.A, 1)
        runCurrent()
        fail(Key.B, GarminException.InvalidApiKey(401))
        runCurrent()
        assertTrue(load.isCancelled)
        assertFalse(reached)
        answer(Key.C, 3)
        runCurrent()
        assertEquals("neither a failure nor a later value", setOf(Key.A), valuesOf("one").keys)
        answers[Key.B] = newAnswer()
        answer(Key.B, 2)
        assertTrue("the next load works", loader.load("one", refresh = false).isEmpty())
        assertEquals(Key.entries.toSet(), valuesOf("one").keys)
    }

    /** What is written to the page meanwhile stays, and another page is not touched. */
    @Test
    fun anArrivalGoesIntoThePartsOnHandByThen() = runTest {
        val other = Page("two", mapOf(Key.C to Part.Loaded(9)))
        loader["two"] = other
        requests = listOf(Request(Key.A))
        val load = launch { loader.load("one", refresh = false) }
        runCurrent()
        loader["one"] = Page("one", mapOf(Key.B to Part.Loaded(2)))
        answer(Key.A, 1)
        load.join()
        assertEquals(mapOf<Key, Int?>(Key.B to 2, Key.A to 1), valuesOf("one"))
        assertEquals(listOf("one/A/false"), asked)
        assertEquals(other, loader["two"])
        assertEquals(setOf("one", "two"), loader.pages.toSet())
        loader.forget("two")
        assertEquals(Page("two"), loader["two"])
        assertEquals(listOf("one"), loader.pages)
    }

    @Test
    fun aPeekFillsOnlyTheGapsAndLeavesTheRebuildToItsCaller() = runTest {
        loader["one"] = Page("one", mapOf(Key.A to Part.Loaded(1)))
        cached += mapOf(Key.A to 10, Key.B to 20)
        assertTrue(loader.peek("one"))
        assertEquals(mapOf<Key, Int?>(Key.A to 1, Key.B to 20), valuesOf("one"))
        assertFalse("nothing new", loader.peek("one"))
        assertTrue(rebuilt.isEmpty() && asked.isEmpty())
    }

    @Test
    fun aPartThatArrivesDuringAPeekStays() = runTest {
        cached += Key.A to 10
        duringPeek = { loader["one"] = Page("one", mapOf(Key.A to Part.Loaded(1))) }
        assertFalse(loader.peek("one"))
        assertEquals(mapOf<Key, Int?>(Key.A to 1), valuesOf("one"))
    }

    /** A page nothing is known of takes no memory, so it needs no [PartLoader.forget]. */
    @Test
    fun aPeekThatFindsNothingKeepsNoPage() = runTest {
        assertFalse(loader.peek("one"))
        assertTrue(loader.pages.isEmpty())
        assertNull(valuesOf("one")[Key.A])
    }
}
