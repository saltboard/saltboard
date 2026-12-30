// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A write runs only in the session it started in, and never during the end of a session. */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionFenceTest {
    @Test
    fun aWriteInTheSameSessionRuns() = runTest {
        val fence = SessionFence()
        val log = mutableListOf<String>()
        assertTrue(fence.write(fence.generation()) { log += "write" })
        assertEquals(listOf("write"), log)
    }

    @Test
    fun aWriteStartedBeforeTheEndIsDropped() = runTest {
        val fence = SessionFence()
        val log = mutableListOf<String>()
        val started = fence.generation()
        fence.end { log += "wipe" }
        assertFalse(fence.isCurrent(started))
        assertFalse(fence.write(started) { log += "late write" })
        // The next session writes again.
        assertTrue(fence.write(fence.generation()) { log += "new session" })
        assertEquals(listOf("wipe", "new session"), log)
    }

    /** What Garmin sent before saved data was cleared is dropped; what the person made is kept. */
    @Test
    fun clearingDropsAnswersButNotThePersonsOwnWrites() = runTest {
        val fence = SessionFence()
        val log = mutableListOf<String>()
        val asked = fence.generation()
        val session = fence.session()
        val mayFinish = CompletableDeferred<Unit>()
        val clear = launch { fence.clear { mayFinish.await() } }
        runCurrent()
        val answer = async { fence.write(asked) { log += "old answer" } }
        val own = async { fence.writeOwn(session) { log += "own" } }
        runCurrent()
        assertTrue("written while it was cleared: $log", log.isEmpty())
        mayFinish.complete(Unit)
        clear.join()
        assertFalse(answer.await())
        assertTrue(own.await())
        assertEquals(listOf("own"), log)

        fence.end { }
        assertFalse(fence.writeOwn(session) { log += "of the last session" })
    }

    @Test
    fun aFailingClearStillDropsOldAnswers() = runTest {
        val fence = SessionFence()
        val asked = fence.generation()
        assertTrue(runCatching { fence.clear { throw IllegalStateException("disk") } }.isFailure)
        assertFalse(fence.write(asked) { })
    }

    @Test
    fun aFailingWipeStillEndsTheSession() = runTest {
        val fence = SessionFence()
        val started = fence.generation()
        assertTrue(runCatching { fence.end { throw IllegalStateException("disk") } }.isFailure)
        assertFalse(fence.isCurrent(started))
    }

    @Test
    fun aWriteWaitingForTheWipeIsDroppedAfterIt() = runTest {
        val fence = SessionFence()
        val log = mutableListOf<String>()
        val started = fence.generation()
        val wipeMayFinish = CompletableDeferred<Unit>()
        val end = launch {
            fence.end {
                log += "wipe started"
                wipeMayFinish.await()
                log += "wipe done"
            }
        }
        runCurrent()
        val write = async { fence.write(started) { log += "late write" } }
        runCurrent()
        wipeMayFinish.complete(Unit)
        end.join()
        assertFalse(write.await())
        assertEquals(listOf("wipe started", "wipe done"), log)
    }

    @Test
    fun aWriteStartedDuringTheWipeIsDroppedToo() = runTest {
        val fence = SessionFence()
        val log = mutableListOf<String>()
        var startedDuringWipe = -1L
        fence.end {
            // A request that starts while the key is still there (it is removed at the end).
            startedDuringWipe = fence.generation()
        }
        assertFalse(fence.write(startedDuringWipe) { log += "late write" })
        assertTrue(log.isEmpty())
    }
}
