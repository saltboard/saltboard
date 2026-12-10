// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.testing.TestContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The share choices are wiped on sign-out, and a save queued behind the wipe writes nothing (the
 * keys name the user's sports).
 */
class DataStoreShareOptionsStoreTest {
    @Test
    fun aSaveQueuedBehindTheSignOutWipeIsDropped() = runBlocking {
        val fence = SessionFence()
        val store = DataStoreShareOptionsStore(TestContext.shared, fence)
        store.wipe()
        store.save(SPORT, "before")
        assertEquals("before", store.load(SPORT))

        val wiping = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val signOut = launch {
            fence.end {
                wiping.complete(Unit)
                release.await()
                store.wipe()
            }
        }
        wiping.await()
        // Starts in the ending session and waits for the fence until the wipe is done.
        val save = launch(start = CoroutineStart.UNDISPATCHED) { store.save(SPORT, "late") }
        release.complete(Unit)
        signOut.join()
        save.join()

        assertNull(store.load(SPORT))
        store.save(SPORT, "next")
        assertEquals("next", store.load(SPORT))
        store.wipe()
    }

    private companion object {
        const val SPORT = "share_test_sport"
    }
}
