// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.request

import java.time.LocalDate
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext

/**
 * Marks the repository calls made inside it as cache-only (`GarminRepository.cachedOnly`): each one
 * is answered from the cache, stale or not, and never goes to Garmin. A call whose key is not
 * cached fails and sets [missed], so the caller knows the result is incomplete.
 *
 * @property asOf the day that stands for today in every range, so the calls find what was cached on
 *   that day (`GarminRepository.newestCached`); null = today.
 */
class CacheOnlyRequest(val asOf: LocalDate? = null) : AbstractCoroutineContextElement(Key) {
    /** True once any call inside missed the cache. */
    @Volatile
    var missed = false
        private set

    /** Called by the network layer (or a fake) when a key is not cached. */
    fun onMiss() {
        missed = true
    }

    companion object Key : CoroutineContext.Key<CacheOnlyRequest>
}

/**
 * Runs [block] with a [CacheOnlyRequest]: its value when every call was answered from the cache,
 * null when any call missed it or [block] failed. A read inside another one keeps its day ([asOf]).
 */
suspend fun <T> runCacheOnly(asOf: LocalDate? = null, block: suspend () -> T): T? {
    val request = CacheOnlyRequest(asOf ?: currentCoroutineContext()[CacheOnlyRequest]?.asOf)
    val value = try {
        withContext(request) { block() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        return null
    }
    return if (request.missed) null else value
}
