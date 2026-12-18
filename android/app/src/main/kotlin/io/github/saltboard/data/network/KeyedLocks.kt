// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One [Mutex] per key, held only while a caller uses it: the lock of a key exists while a caller
 * holds it or waits for it and is dropped when the last one leaves, so the map never grows with
 * every cache key the app has asked for.
 */
class KeyedLocks {
    private class Entry {
        val mutex = Mutex()

        /** Callers holding or waiting for [mutex]; guarded by the map's monitor. */
        var users = 0
    }

    private val entries = HashMap<String, Entry>()

    /** Keys with a lock right now: callers hold or wait for each. */
    val size: Int get() = synchronized(entries) { entries.size }

    /** Runs [block] holding the lock of [key]; callers with the same key run one after another. */
    suspend fun <T> withLock(key: String, block: suspend () -> T): T {
        val entry = synchronized(entries) { entries.getOrPut(key, ::Entry).also { it.users++ } }
        try {
            return entry.mutex.withLock { block() }
        } finally {
            synchronized(entries) {
                if (--entry.users == 0) entries.remove(key)
            }
        }
    }
}
