// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.data.network.SafePath
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The on-device network log of the developer options (#224): a ring buffer of at most [capacity]
 * entries, newest first, **in memory only**. It is never written to disk, a backup, logcat or a
 * crash report, and never sent anywhere; it ends with the process. [clear] empties it, and so
 * does turning it off or leaving [NetworkLogLevel.Extended] ([setLevel]), so health values never
 * outlive the level that let them in.
 *
 * Everything added is masked first ([LogMasking]) with [secrets] (the token in memory), on top of
 * what the caller masked. An entry built for a request that started before the last clear is
 * dropped ([generation]), so a request in flight during a sign-out adds nothing afterwards.
 *
 * Thread-safe: requests add entries from OkHttp's threads.
 */
class NetworkLog(
    private val clock: AppClock,
    /** Secrets to mask in every entry, read when an entry is added. */
    private val secrets: () -> Collection<String> = { emptyList() },
    private val capacity: Int = CAPACITY,
) {
    private val lock = Any()
    private var nextId = 1L
    private var cleared = 0L

    private val _level = MutableStateFlow(NetworkLogLevel.Off)

    /** What the log keeps now; [NetworkLogLevel.Off] until the developer options turn it on. */
    val level: StateFlow<NetworkLogLevel> = _level.asStateFlow()

    private val _entries = MutableStateFlow<List<NetworkLogEntry>>(emptyList())

    /** The entries, newest first. */
    val entries: StateFlow<List<NetworkLogEntry>> = _entries.asStateFlow()

    /** Sets the level; turning it off or leaving [NetworkLogLevel.Extended] empties the log. */
    fun setLevel(level: NetworkLogLevel) = synchronized(lock) {
        val old = _level.value
        _level.value = level
        if (level == NetworkLogLevel.Off ||
            (old == NetworkLogLevel.Extended && level != NetworkLogLevel.Extended)
        ) {
            clearLocked()
        }
    }

    /** Empties the log. */
    fun clear() = synchronized(lock) { clearLocked() }

    private fun clearLocked() {
        cleared++
        _entries.value = emptyList()
    }

    /**
     * The mark of the last [clear]; a request takes it when it starts and passes it to [add], so
     * an entry of a request that outlived a clear is dropped.
     */
    fun generation(): Long = synchronized(lock) { cleared }

    /**
     * Adds [entry] (its id and time are set here) when the log is on, it was not cleared since
     * [generation] and [entry] was built for the current level; everything in it is masked.
     */
    fun add(entry: NetworkLogEntry, generation: Long = generation()) {
        val masked = LogMasking.mask(entry, secrets())
        synchronized(lock) {
            val level = _level.value
            if (level == NetworkLogLevel.Off || generation != cleared || entry.level != level) {
                return
            }
            val stamped = masked.copy(id = nextId++, atMillis = clock.nowMillis())
            _entries.value = (listOf(stamped) + _entries.value).take(capacity)
        }
    }

    /**
     * Records a cache decision or a failed load of [cacheKey] (redacted at the basic level) with
     * the technical [detail], when the log is on.
     */
    fun event(kind: NetworkLogEntry.Kind, cacheKey: String, detail: String? = null) {
        val level = _level.value
        if (level == NetworkLogLevel.Off) return
        val target = if (level == NetworkLogLevel.Extended) cacheKey else SafePath.redact(cacheKey)
        add(NetworkLogEntry(level = level, kind = kind, target = target, detail = detail))
    }

    /** The entry with [id], or null when it is gone (cleared, pushed out or a new process). */
    fun entry(id: Long): NetworkLogEntry? = _entries.value.firstOrNull { it.id == id }

    /** The text "Copy" puts on the clipboard for [entries], masked once more. */
    fun copyText(entries: List<NetworkLogEntry>): String =
        LogMasking.mask(NetworkLogText.format(entries, clock.zone), secrets())

    companion object {
        /** The most entries kept; older ones drop out. */
        const val CAPACITY = 300

        /** The most characters of a response body an extended entry keeps. */
        const val MAX_BODY_CHARS = 16_000
    }
}
