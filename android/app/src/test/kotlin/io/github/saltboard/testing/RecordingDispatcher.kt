// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Runnable

/**
 * Runs everything on [delegate] (a test dispatcher, or a real one) and counts how often work was
 * handed to it, so a test can check that a class switches to the dispatcher it was given.
 * `delay` inside it is not virtual (it does not implement `Delay`, so the delegate's virtual
 * time does not carry over): use it only around work that does not wait.
 */
class RecordingDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    private val count = AtomicInteger()

    /** How many blocks were dispatched so far. */
    val dispatches: Int get() = count.get()

    override fun isDispatchNeeded(context: CoroutineContext): Boolean =
        delegate.isDispatchNeeded(context)

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        count.incrementAndGet()
        delegate.dispatch(context, block)
    }
}
