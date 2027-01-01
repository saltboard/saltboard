// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps a signed-out account's data from coming back: work that started in one session must not
 * write to the device after that session ended ("Sign out wipes everything", PRIVACY.md).
 *
 * The fence counts sessions in a generation. A writer reads [generation] when its work starts
 * (before the request, download or sync that produces the data) and stores the result through
 * [write], which drops it when the generation has moved on. [SessionManager.signOut] wipes inside
 * [end]: it holds the same lock as [write], so no write interleaves with the wipe, and it moves the
 * generation on only after the key is gone, so even a request that started during the wipe with the
 * old token is dropped.
 *
 * Lock order: a writer may hold its own lock (a store mutex, a per-key lock) while it calls
 * [write]; the block passed to [end] or [clear] must never take such a lock, or a sync waiting for
 * the network would block the sign-out.
 *
 * Clearing data while the person stays signed in ([clear]) moves the generation on too, so no
 * answer that was asked for before brings the old data back. What the person made themselves is not
 * part of that data: it is stored through [writeOwn], which only the end of the session drops.
 */
class SessionFence {
    private val lock = Mutex()

    @Volatile
    private var current = 0L

    /** Counts the sessions that ended; unlike [current], [clear] leaves it as it is. */
    @Volatile
    private var ended = 0L

    /** The session generation now; a writer captures it when its work starts. */
    fun generation(): Long = current

    /** True while the session of [started] has not ended. */
    fun isCurrent(started: Long): Boolean = current == started

    /**
     * Runs [block] if the session of [started] has not ended; drops it otherwise. Returns true when
     * [block] ran. Never runs at the same time as an [end] block.
     */
    suspend fun write(started: Long, block: suspend () -> Unit): Boolean = lock.withLock {
        if (current != started) return@withLock false
        block()
        true
    }

    /** The session now, for [writeOwn] and [endIf]. */
    fun session(): Long = ended

    /**
     * [write] for what the person made themselves (joined sessions): it is kept when saved data is
     * cleared, so only the end of [session] drops it.
     */
    suspend fun writeOwn(session: Long, block: suspend () -> Unit): Boolean = lock.withLock {
        if (ended != session) return@withLock false
        block()
        true
    }

    /**
     * Clears saved data within the session: runs [wipe] while no write can run, then moves the
     * generation on (also when [wipe] throws), so every [write] captured before is dropped.
     */
    suspend fun <T> clear(wipe: suspend () -> T): T = lock.withLock {
        try {
            wipe()
        } finally {
            current++
        }
    }

    /**
     * Ends the session: runs [wipe] while no [write] can run, then moves the generation on (also
     * when [wipe] throws), so every write captured before the end is dropped.
     */
    suspend fun <T> end(wipe: suspend () -> T): T = lock.withLock { endNow(wipe) }

    /**
     * [end] for a reason that belongs to [session]: nothing happens when that session has already
     * ended, so a late reason never ends the next one.
     */
    suspend fun endIf(session: Long, wipe: suspend () -> Unit) = lock.withLock {
        if (ended == session) endNow(wipe)
    }

    private suspend fun <T> endNow(wipe: suspend () -> T): T = try {
        wipe()
    } finally {
        current++
        ended++
    }
}
