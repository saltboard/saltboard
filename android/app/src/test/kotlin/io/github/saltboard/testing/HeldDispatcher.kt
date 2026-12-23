// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

/** Holds the work given to it until the test runs it, as a busy machine does. */
class HeldDispatcher : CoroutineDispatcher() {
    private val held = ArrayDeque<Runnable>()

    val waiting: Int get() = held.size

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        held += block
    }

    /** Runs what waits now, oldest first. */
    fun runAll() = repeat(held.size) { held.removeFirst().run() }
}
