// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.request

import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Coroutine context element that collects the age of the live data served while it is installed
 * (`GarminRepository.withDataAge`): the oldest fetch time of every response that can still change.
 * Final data (settled days) is not reported, so a past week has no "updated" time at all.
 *
 * @param outer the collector this one is installed under, which learns everything too.
 */
class DataAgeCollector(private val outer: DataAgeCollector? = null) :
    AbstractCoroutineContextElement(Key) {
    companion object Key : CoroutineContext.Key<DataAgeCollector>

    private val oldest = AtomicLong(Long.MAX_VALUE)
    private val oldestFetch = AtomicLong(Long.MAX_VALUE)

    /** A live response stored at [storedAtMillis] was used. */
    fun report(storedAtMillis: Long) {
        oldest.getAndUpdate { if (storedAtMillis < it) storedAtMillis else it }
        outer?.report(storedAtMillis)
    }

    /** Any response (live or final) stored at [storedAtMillis] was used. */
    fun reportFetch(storedAtMillis: Long) {
        oldestFetch.getAndUpdate { if (storedAtMillis < it) storedAtMillis else it }
        outer?.reportFetch(storedAtMillis)
    }

    val oldestMillis: Long? get() = oldest.get().takeIf { it != Long.MAX_VALUE }

    /** Oldest fetch time of every response used; null when none was reported. */
    val oldestFetchMillis: Long? get() = oldestFetch.get().takeIf { it != Long.MAX_VALUE }
}
