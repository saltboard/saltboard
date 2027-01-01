// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsNotice
import io.github.saltboard.testing.FakeAccountCodes
import io.github.saltboard.testing.FakeClock
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The file the user's joined sessions are kept in, and the flow every screen follows. */
@OptIn(ExperimentalCoroutinesApi::class)
class OutingStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir get() = folder.root
    private val file get() = File(dir, "outings.json")
    private val fence = SessionFence()

    private suspend fun OutingStore.now() = outings.first()

    private fun TestScope.store() = OutingStore(
        file,
        fence,
        FakeAccountCodes(),
        FakeClock(),
        StandardTestDispatcher(testScheduler),
    )

    @Test
    fun joinsAreReadBackByAnotherInstance() = runTest {
        assertEquals(Outings(), store().now())
        val change = store().edit { it.join(listOf(11, 12)) }
        assertEquals(Outings(), change.before)
        assertEquals(listOf(11L, 12L), change.after.partsOf(11))
        assertEquals(listOf(11L, 12L), store().now().partsOf(11))
        store().edit { it.separate(12) }
        assertEquals(Outings().keepApart(listOf(11, 12)), store().now())
        assertEquals(listOf("outings.json"), dir.list().orEmpty().toList())
    }

    /** Activity ids only: no name, time or place of an activity is in the file. */
    @Test
    fun theFileHoldsIdsOnly() = runTest {
        store().edit { it.join(listOf(11, 12)).keepApart(listOf(13, 14)) }
        val ids = """{"version":1,"joined":[[11,12]],"apart":[[13,14]]}"""
        assertEquals(ids, file.readText())
    }

    /** A file from before sessions could be kept separate has its joins. */
    @Test
    fun aFileWithoutKeptSessionsIsRead() = runTest {
        file.writeText("""{"version":1,"joined":[[11,12]]}""")
        assertEquals(Outings().join(listOf(11, 12)), store().now())
    }

    /** The list, Today and the detail change together: they all follow the same store. */
    @Test
    fun everyCollectorSeesEveryEditAndTheWipe() = runTest {
        val store = store()
        val seen = mutableListOf<Outings>()
        val collecting = launch { store.outings.collect { seen += it } }
        advanceUntilIdle()
        store.edit { it.join(listOf(1, 2)) }
        advanceUntilIdle()
        store.edit { it }
        advanceUntilIdle()
        store.setNotice(OutingsNotice.NotStored)
        store.wipe()
        advanceUntilIdle()
        assertEquals(listOf(Outings(), Outings().join(listOf(1, 2)), Outings()), seen)
        assertNull(store.notice.value)
        collecting.cancel()
    }

    @Test
    fun aDamagedOrNewerFileHasNoJoinsAndIsReplacedByTheNextOne() = runTest {
        listOf("", "{\"version\":1,\"joi", "[]", """{"version":2,"joined":[[1,2]]}""").forEach {
            file.writeText(it)
            assertEquals(it, Outings(), store().now())
            store().edit { joins -> joins.join(listOf(3, 4)) }
            assertEquals(it, listOf(3L, 4L), store().now().partsOf(3))
        }
    }

    /** A join made while a reset or "Clear saved data" runs is the person's own work. */
    @Test
    fun anEditThatWaitedWhileSavedDataWasClearedIsKept() = runTest {
        val store = store()
        val clearing = CompletableDeferred<Unit>()
        val clear = launch { fence.clear { clearing.await() } }
        runCurrent()
        val edit = launch { store.edit { it.join(listOf(1, 2)) } }
        runCurrent()
        clearing.complete(Unit)
        clear.join()
        edit.join()
        assertEquals(listOf(listOf(1L, 2L)), store.now().joined)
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
        assertEquals(listOf(listOf(5L, 6L)), store.now().joined)
    }
}
