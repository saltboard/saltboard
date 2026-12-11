// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Marks the calls made inside it as prefetch (docs: android/docs/architecture.md section 10), or
 * as a quiet read ([io.github.saltboard.data.repository.GarminRepository.quietly]): the executor
 * then never retries a 429 or waits out a cooldown (it fails at once and starts the shared cooldown), leaves the
 * sync status alone (prefetch is invisible) and reports every request that really goes to Garmin through
 * [onNetworkRequest], so cache hits never count against the prefetch budget (nor wait for it). The hook may
 * suspend (waiting for the per-minute budget) or throw to stop the request before it is sent.
 */
class PrefetchRequest(private val onNetworkRequest: suspend () -> Unit) :
    AbstractCoroutineContextElement(Key) {
    /** Called by the executor right before a request is sent to Garmin. */
    suspend fun recordNetworkRequest() = onNetworkRequest()

    companion object Key : CoroutineContext.Key<PrefetchRequest>
}
