// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** One lock per key while it is used, none left afterwards: the map stays as small as the work. */
@OptIn(ExperimentalCoroutinesApi::class)
class KeyedLocksTest {
    @Test
    fun callersOfOneKeyRunOneAfterAnotherAndTheLockIsDroppedAfterwards() = runTest {
        val locks = KeyedLocks()
        val gate = CompletableDeferred<Unit>()
        val order = mutableListOf<String>()
        val first = async {
            locks.withLock("k") {
                order += "first start"
                gate.await()
                order += "first end"
            }
        }
        val second = async { locks.withLock("k") { order += "second" } }
        runCurrent()
        assertEquals(listOf("first start"), order)
        assertEquals(1, locks.size)

        gate.complete(Unit)
        first.await()
        second.await()

        assertEquals(listOf("first start", "first end", "second"), order)
        assertEquals(0, locks.size)
    }

    @Test
    fun differentKeysDoNotWaitForEachOther() = runTest {
        val locks = KeyedLocks()
        val gate = CompletableDeferred<Unit>()
        val a = async { locks.withLock("a") { gate.await() } }
        val b = async { locks.withLock("b") { "b" } }
        runCurrent()
        assertEquals("b", b.await())
        assertEquals(1, locks.size)
        gate.complete(Unit)
        a.await()
        assertEquals(0, locks.size)
    }

    @Test
    fun aFailingOrCancelledCallerDropsItsLockToo() = runTest {
        val locks = KeyedLocks()
        val failure = runCatching { locks.withLock("k") { throw IOException("x") } }
        assertTrue(failure.exceptionOrNull() is IOException)
        assertEquals(0, locks.size)

        val waiting = async { locks.withLock("c") { CompletableDeferred<Unit>().await() } }
        runCurrent()
        assertEquals(1, locks.size)
        waiting.cancel()
        runCurrent()
        assertEquals(0, locks.size)
    }
}
