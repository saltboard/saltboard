// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.coroutines

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * [runCatching] for a [block] that calls suspend functions: every failure becomes
 * [Result.failure], except a [CancellationException], which is rethrown, or any failure when the
 * coroutine was cancelled meanwhile, which throws the cancellation instead.
 *
 * [runCatching] would catch the cancellation too, so a cancelled coroutine (a closed screen, a
 * replaced load) would carry on as if the call had merely failed, and its caller would never
 * stop. The same holds when a cancelled call fails with another exception (an `IOException` from
 * a cancelled read, a cancellation wrapped by a layer that catches `Exception`): the coroutine is
 * checked before the failure is returned. Use this one whenever the block suspends; plain
 * [runCatching] stays fine for blocking or pure code.
 *
 * Like [runCatching], it catches every [Throwable] (an out-of-memory error while building an
 * image is a failure, not a crash).
 */
@Suppress("TooGenericExceptionCaught") // The point of the helper: every failure but cancellation.
suspend inline fun <T> suspendRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    currentCoroutineContext().ensureActive()
    Result.failure(e)
}
