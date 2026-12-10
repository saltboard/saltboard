// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.coroutines

import kotlin.coroutines.cancellation.CancellationException

/**
 * [runCatching] for a [block] that calls suspend functions: every failure becomes
 * [Result.failure], except a [CancellationException], which is rethrown.
 *
 * [runCatching] would catch the cancellation too, so a cancelled coroutine (a closed screen, a
 * replaced load) would carry on as if the call had merely failed, and its caller would never
 * stop. Use this one whenever the block suspends; plain [runCatching] stays fine for blocking or
 * pure code.
 *
 * Like [runCatching], it catches every [Throwable] (an out-of-memory error while building an
 * image is a failure, not a crash).
 */
@Suppress("TooGenericExceptionCaught") // The point of the helper: every failure but cancellation.
inline fun <T> suspendRunCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Result.failure(e)
}
