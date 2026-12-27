// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.request

import io.github.saltboard.data.error.GarminException
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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

/** Written by the network layer, read by screens through `GarminRepository.syncStatus`. */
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
