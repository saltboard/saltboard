// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.coroutines

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [suspendRunCatching] turns failures into [Result.failure] like `runCatching`, but lets a
 * cancellation through, also one that ends in another exception, so a cancelled coroutine stops
 * instead of carrying on.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SuspendRunCatchingTest {
    @Test
    fun aValueIsASuccess() = runTest {
        val result = suspendRunCatching {
            yield()
            42
        }
        assertEquals(42, result.getOrNull())
    }

    @Test
    fun aFailureIsReturnedNotThrown() = runTest {
        val error = IOException("synthetic")
        val result = suspendRunCatching {
            yield()
            throw error
        }
        assertTrue(result.isFailure)
        assertEquals(error, result.exceptionOrNull())
    }

    @Test
    fun cancellationIsRethrown() = runTest {
        try {
            suspendRunCatching { throw CancellationException("synthetic") }
            fail("Expected the cancellation to be rethrown")
        } catch (e: CancellationException) {
            assertEquals("synthetic", e.message)
        }
    }

    @Test
    fun aCancelledCoroutineStopsInsteadOfCarryingOn() = runTest {
        val started = CompletableDeferred<Unit>()
        var carriedOn = false
        val job = launch {
            suspendRunCatching {
                started.complete(Unit)
                awaitCancellation()
            }
            // runCatching would reach this line with a failure and go on as if nothing happened.
            carriedOn = true
        }
        runCurrent()
        assertTrue(started.isCompleted)
        job.cancel()
        runCurrent()
        assertTrue(job.isCancelled)
        assertFalse(carriedOn)
    }

    @Test
    fun aFailureAfterTheCoroutineWasCancelledStopsIt() = runTest {
        var carriedOn = false
        val job = launch {
            suspendRunCatching {
                // A cancelled call that fails with something other than a cancellation.
                coroutineContext.job.cancel()
                throw IOException("synthetic")
            }
            carriedOn = true
        }
        job.join()
        assertTrue(job.isCancelled)
        assertFalse(carriedOn)
    }
}
