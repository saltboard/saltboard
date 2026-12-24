// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.error.GarminException
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * A loaded value and when its live (not yet final) data was fetched from Garmin; null = all final.
 * [fetchedAtMillis] is the oldest fetch time of every response used, final or not (null = none
 * reported): screens whose data has no day of its own in the cache policy (an activity) judge
 * freshness from it.
 */
data class Fetched<out T>(
    val value: T,
    val updatedAtMillis: Long?,
    val fetchedAtMillis: Long? = null,
)

/**
 * Coroutine context element that collects the age of the live data served while it is installed
 * ([GarminRepository.withDataAge]): the oldest fetch time of every response that can still change.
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

/** Connection state as seen by the last Garmin requests (for "Offline · saved 14:05"). */
data class SyncStatus(
    /** The last request failed without reaching Garmin (no connection, DNS, timeout). */
    val offline: Boolean = false,
    /** Garmin answered 429: no new requests until this time (epoch millis); 0 = none. */
    val rateLimitedUntilMillis: Long = 0,
) {
    fun isRateLimited(nowMillis: Long): Boolean = nowMillis < rateLimitedUntilMillis

    /**
     * Why a pull at [nowMillis] was answered from the cache: Garmin unreachable or in its 429
     * cool-down, so the screen still tells the user; null when neither.
     */
    fun unreachableError(nowMillis: Long): GarminException? = when {
        offline -> GarminException.Network(IOException("Garmin not reachable"))
        isRateLimited(nowMillis) -> GarminException.RateLimited(null)
        else -> null
    }
}

/** Written by the network layer, read by screens through [GarminRepository.syncStatus]. */
class SyncStatusTracker {
    private val _status = MutableStateFlow(SyncStatus())
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    fun onReachedGarmin() = _status.update { if (it.offline) it.copy(offline = false) else it }

    fun onOffline() = _status.update { if (it.offline) it else it.copy(offline = true) }

    fun onRateLimited(untilMillis: Long) = _status.update {
        if (untilMillis >
            it.rateLimitedUntilMillis
        ) {
            it.copy(rateLimitedUntilMillis = untilMillis)
        } else {
            it
        }
    }
}
