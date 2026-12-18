// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

/**
 * The pages a paged screen has built (days, weeks, months), newest last and at most [capacity],
 * so swiping back shows a page at once and the pager draws the neighbours of the shown page
 * ([pick]) instead of skeletons. Putting a page makes it the newest; the oldest beyond
 * [capacity] is dropped and handed to [onEvict]. Not thread-safe: ViewModels use it on the main
 * thread.
 */
class PageCache<K, V>(
    private val capacity: Int,
    private val onEvict: (K) -> Unit = {},
) {
    private val entries = LinkedHashMap<K, V>()

    operator fun get(key: K): V? = entries[key]

    operator fun contains(key: K): Boolean = key in entries

    /** Keeps [value] as the newest page [key] and drops the oldest beyond [capacity]. */
    operator fun set(key: K, value: V) {
        entries.remove(key)
        entries[key] = value
        while (entries.size > capacity) {
            val oldest = entries.keys.first()
            entries.remove(oldest)
            onEvict(oldest)
        }
    }

    /** The pages of [keys] that are kept, in the order of [keys]. */
    fun pick(keys: Iterable<K>): Map<K, V> =
        keys.mapNotNull { key -> entries[key]?.let { key to it } }.toMap()
}
