// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.model.Outings
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The user's joined sessions: the rules of the groups and the file they are kept in. */
@OptIn(ExperimentalCoroutinesApi::class)
class OutingStoreTest {
    private lateinit var dir: File
    private val file get() = File(dir, "outings.json")
    private val fence = SessionFence()

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("saltboard-outings").toFile()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun TestScope.store() = OutingStore(file, fence, StandardTestDispatcher(testScheduler))

    @Test
    fun joiningMergesTheGroupsItTouches() {
        val two = Outings().join(listOf(1, 2))
        assertEquals(listOf(1L, 2L), two.partsOf(2))
        assertEquals(emptyList<Long>(), two.partsOf(3))
        assertEquals(listOf(listOf(1L, 2L, 3L)), two.join(listOf(2, 3)).joined)
        val others = two.join(listOf(8, 9))
        assertEquals(listOf(listOf(1L, 2L), listOf(8L, 9L)), others.joined)
        assertEquals(1, others.join(listOf(1, 9)).joined.size)
        assertEquals(two, two.join(listOf(5)))
    }

    @Test
    fun anOutingOfOneIsNone() {
        val three = Outings().join(listOf(1, 2, 3))
        assertEquals(listOf(listOf(1L, 3L)), three.without(2).joined)
        assertEquals(Outings(), three.without(2).without(1))
        assertEquals(Outings(), three.separate(2))
        assertEquals(three, three.without(7))
    }

    @Test
    fun joinsAreReadBackByAnotherInstance() = runTest {
        assertEquals(Outings(), store().outings())
        val before = store().edit { it.join(listOf(11, 12)) }
        assertEquals(Outings(), before)
        assertEquals(listOf(11L, 12L), store().outings().partsOf(11))
        assertEquals(listOf(11L, 12L), store().edit { it.separate(12) }.partsOf(11))
        assertEquals(Outings(), store().outings())
        assertEquals(listOf("outings.json"), dir.list().orEmpty().toList())
    }

    /** Activity ids only: no name, time or place of an activity is in the file. */
    @Test
    fun theFileHoldsIdsOnly() = runTest {
        store().edit { it.join(listOf(11, 12)) }
        assertEquals("""{"version":1,"joined":[[11,12]]}""", file.readText())
    }

    @Test
    fun aDamagedOrNewerFileHasNoJoinsAndIsReplacedByTheNextOne() = runTest {
        listOf("", "{\"version\":1,\"joi", "[]", """{"version":2,"joined":[[1,2]]}""").forEach {
            file.writeText(it)
            assertEquals(it, Outings(), store().outings())
            store().edit { joins -> joins.join(listOf(3, 4)) }
            assertEquals(it, listOf(3L, 4L), store().outings().partsOf(3))
        }
    }

    @Test
    fun signOutDeletesTheFileAndDropsAnEditThatWaited() = runTest {
        val store = store()
        store.edit { it.join(listOf(1, 2)) }
        val wiping = CompletableDeferred<Unit>()
        val signOut = launch {
            fence.end {
                wiping.await()
                store.wipe()
            }
        }
        runCurrent()
        val late = launch { store.edit { it.join(listOf(3, 4)) } }
        runCurrent()
        assertTrue(file.exists())
        wiping.complete(Unit)
        signOut.join()
        late.join()
        assertFalse(file.exists())
        // The next account starts without joins and can make its own.
        store.edit { it.join(listOf(5, 6)) }
        assertEquals(listOf(listOf(5L, 6L)), store.outings().joined)
    }
}
