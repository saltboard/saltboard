// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.cache.CachePolicy
import io.github.saltboard.data.cache.CachedResponse
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.DataAgeCollector
import io.github.saltboard.data.repository.SyncStatusTracker
import java.io.IOException
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import okhttp3.ResponseBody
import retrofit2.Response

/**
 * Runs one Garmin call with:
 * - a valid bearer token (exchanged on demand; on 401 the token is re-exchanged once),
 * - `204` / empty / `null` bodies mapped to "no data" (null),
 * - `429` handled with Retry-After (or exponential) backoff, at most [maxRateLimitRetries] times, and a shared
 *   cooldown afterwards so other requests do not hammer Garmin either; a Retry-After longer than a request
 *   may wait (60 s) starts the cooldown at once instead of retrying before Garmin allows it,
 * - a cache lookup/store around it ([cacheKey] + [Freshness], see [CachePolicy]); the store goes
 *   through [fence], so a response that arrives after a sign-out is not cached,
 * - in-flight deduplication: concurrent requests for the same key make one call,
 * - stale-while-revalidate fallback: when Garmin cannot be reached (offline, rate limited) the stale cached
 *   body is served instead of failing, and [status] says so,
 * - auth failures reported once, here: every error that needs a new login
 *   ([GarminException.requiresLogin]: key rejected by the token exchange, 401 after a re-exchange,
 *   no key) goes to [onAuthFailure] (`SessionManager.reportAuthFailure`) before it is thrown.
 */
class GarminApiExecutor(
    private val tokens: TokenManager,
    private val cache: ResponseCache,
    /** The session fence; the generation is captured when a request starts. */
    private val fence: SessionFence,
    private val clock: () -> Long = System::currentTimeMillis,
    private val maxRateLimitRetries: Int = 3,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val status: SyncStatusTracker = SyncStatusTracker(),
    /** Where requests run and backoffs wait; tests pass a test dispatcher (virtual time). */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Where responses are decoded (activity details are large); tests pass a test dispatcher. */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    /**
     * Told about every error that needs a new login, then the error is thrown as usual. Must return
     * at once (the session signs out in its own scope).
     */
    private val onAuthFailure: (GarminException) -> Unit = {},
) {
    /** One lock per cache key: the second caller waits for the first and reuses its response. Keys are few (hundreds). */
    private val locks = ConcurrentHashMap<String, Mutex>()

    /** After a 429, no request starts before this time (epoch millis). */
    @Volatile
    private var cooldownUntilMillis = 0L

    private val foregroundRequests = MutableStateFlow(0)

    /**
     * Requests of the screens in flight right now, quiet reads ([QuietRequest]) included, prefetch
     * not. Prefetch waits until this is 0, so it never competes with what the user is looking at
     * (architecture.md section 10.2, rule 2).
     */
    val foregroundInFlight: StateFlow<Int> = foregroundRequests.asStateFlow()

    /** True while a 429 cooldown is running: prefetch does not start then (rule 5). */
    fun isCoolingDown(): Boolean = cooldownUntilMillis > clock()

    /**
     * Fetches and decodes. Returns null when Garmin has no data.
     * @param refresh true skips the cache lookup (pull-to-refresh); the result is still cached.
     */
    suspend fun <T> get(
        cacheKey: String,
        freshness: Freshness,
        refresh: Boolean,
        deserializer: DeserializationStrategy<T>,
        call: suspend () -> Response<ResponseBody>,
    ): T? = decoded(cacheKey, deserializer) {
        getRaw(cacheKey, freshness, refresh, call)
    }

    private suspend fun <T> decoded(
        cacheKey: String,
        deserializer: DeserializationStrategy<T>,
        raw: suspend () -> String?,
    ): T? {
        val body = raw()
        return try {
            // Decode off the main thread: activity details are large.
            withContext(compute) { GarminJson.decodeGarmin(deserializer, body) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw GarminException.Parse(cacheKey, e)
        }
    }

    /**
     * [get] for a call whose 404 means "no data here" (a day without a fitness age, a weigh-in
     * search block): the 404 is cached like a 204 (null) under the usual data-age rules, so a
     * settled day or range is never asked again; a cache-only peek finds it too. Any other error
     * status still throws.
     */
    suspend fun <T> getOrEmpty(
        cacheKey: String,
        freshness: Freshness,
        refresh: Boolean,
        deserializer: DeserializationStrategy<T>,
        call: suspend () -> Response<ResponseBody>,
    ): T? = decoded(cacheKey, deserializer) {
        getRaw(cacheKey, freshness, refresh, call, NotFoundRule.Empty)
    }

    /**
     * [getOrEmpty] for data that does not change once Garmin has it (activity details): a 404 is
     * cached as no data the same way, so it is asked again only when the entry is stale or on a
     * pull-to-refresh, but it never replaces a cached body that has data. That body is kept and
     * stored again with the new time, so a 404 neither loses data already on the phone nor makes
     * every later open ask again (#225).
     */
    suspend fun <T> getOrEmptyKeepingData(
        cacheKey: String,
        freshness: Freshness,
        refresh: Boolean,
        deserializer: DeserializationStrategy<T>,
        call: suspend () -> Response<ResponseBody>,
    ): T? = decoded(cacheKey, deserializer) {
        getRaw(cacheKey, freshness, refresh, call, NotFoundRule.KeepData)
    }

    /** What a 404 from Garmin means for one call. */
    private enum class NotFoundRule {
        /** An error ([GarminException.NotFound]), not cached. */
        Throw,

        /** No data: cached like a 204. */
        Empty,

        /** No data, unless the cache has data for the key: then that is kept and served. */
        KeepData,
    }

    /** Raw body (cached), null when Garmin has no data. */
    suspend fun getRaw(
        cacheKey: String,
        freshness: Freshness,
        refresh: Boolean,
        call: suspend () -> Response<ResponseBody>,
    ): String? = getRaw(cacheKey, freshness, refresh, call, NotFoundRule.Throw)

    private suspend fun getRaw(
        cacheKey: String,
        freshness: Freshness,
        refresh: Boolean,
        call: suspend () -> Response<ResponseBody>,
        notFound: NotFoundRule,
    ): String? {
        currentCoroutineContext()[CacheOnlyRequest]?.let { cacheOnly ->
            // A peek (GarminRepository.cachedOnly): the cached body, stale or not, never the network.
            val entry = cachedOrNull(cacheKey) ?: run {
                cacheOnly.onMiss()
                throw GarminException.Network(IOException("Not cached"))
            }
            return served(entry, freshness)
        }
        val requestedAt = clock()
        val session = fence.generation()
        if (!refresh) {
            cachedOrNull(cacheKey)?.let { if (isFresh(it, freshness)) return served(it, freshness) }
        }
        val lock = locks.getOrPut(cacheKey) { Mutex() }
        return lock.withLock {
            val cached = cachedOrNull(cacheKey)
            // Dedupe: a request for this key finished while we waited for the lock; reuse its response.
            if (cached != null &&
                cached.storedAtMillis >= requestedAt
            ) {
                return@withLock served(cached, freshness)
            }
            if (!refresh && cached != null &&
                isFresh(cached, freshness)
            ) {
                return@withLock served(cached, freshness)
            }
            val body = try {
                fetch(cacheKey, call)
            } catch (e: GarminException) {
                // Stale-while-revalidate: keep showing what we have when Garmin cannot be reached.
                val unreachable = e is GarminException.Network || e is GarminException.RateLimited
                if (unreachable && cached != null) return@withLock served(cached, freshness)
                if (e !is GarminException.NotFound || notFound == NotFoundRule.Throw) throw e
                // Garmin has nothing here: stored below like a 204, or the cached data is kept.
                if (notFound == NotFoundRule.KeepData) cached?.body else null
            }
            val now = clock()
            // Cache writes are best effort: never fail a fetch because the disk is full. A response
            // to a request that started before a sign-out is not stored (the caller still gets it).
            try {
                fence.write(session) { cache.put(cacheKey, body, now) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // ignored
            }
            reportAge(now, freshness)
            body
        }
    }

    private fun isFresh(entry: CachedResponse, freshness: Freshness) =
        CachePolicy.isFresh(entry, freshness, clock(), zone())

    private suspend fun cachedOrNull(key: String): CachedResponse? = try {
        cache.get(key)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend fun served(entry: CachedResponse, freshness: Freshness): String? {
        reportAge(entry.storedAtMillis, freshness)
        return entry.body
    }

    /** Tells a [DataAgeCollector] (if the caller installed one) how old the live data it gets is. */
    private suspend fun reportAge(storedAtMillis: Long, freshness: Freshness) {
        val collector = currentCoroutineContext()[DataAgeCollector] ?: return
        collector.reportFetch(storedAtMillis)
        if (freshness !is Freshness.Days ||
            CachePolicy.isFinal(storedAtMillis, freshness, zone())
        ) {
            return
        }
        collector.report(storedAtMillis)
    }

    /** Uncached call returning the open response (for streaming downloads). Caller must close the body. */
    suspend fun stream(name: String, call: suspend () -> Response<ResponseBody>): ResponseBody? =
        execute(name, call) { response -> response.body() }

    private suspend fun fetch(name: String, call: suspend () -> Response<ResponseBody>): String? =
        execute(name, call) { response ->
            response.body()?.use { it.string() }
                ?.takeUnless { it.isBlank() || it.trim() == "null" }
        }

    private suspend fun <R> execute(
        name: String,
        call: suspend () -> Response<ResponseBody>,
        onSuccess: (Response<ResponseBody>) -> R?,
    ): R? = try {
        val context = currentCoroutineContext()
        val prefetch = context[PrefetchRequest]
        when {
            prefetch != null -> executeOnce(name, call, onSuccess, prefetch::recordNetworkRequest)
            context[QuietRequest] != null -> asForeground { executeOnce(name, call, onSuccess) {} }
            else -> asForeground { executeWithRetries(name, call, onSuccess) }
        }
    } catch (e: GarminException) {
        // The one place that routes a lost login to the session (no screen does it itself).
        if (e.requiresLogin) onAuthFailure(e)
        throw e
    }

    /** Runs [block] counted in [foregroundInFlight]. */
    private suspend fun <R> asForeground(block: suspend () -> R): R {
        foregroundRequests.update { it + 1 }
        return try {
            block()
        } finally {
            foregroundRequests.update { it - 1 }
        }
    }

    /**
     * A prefetch request or a quiet read (architecture.md section 10.2): no 429 retry and no waiting
     * out a cooldown (both fail at once; a 429 starts the shared cooldown), one re-exchange on 401
     * like any request, and no sync-status updates, so neither shows. [onNetworkRequest] runs right
     * before a request is sent.
     */
    private suspend fun <R> executeOnce(
        name: String,
        call: suspend () -> Response<ResponseBody>,
        onSuccess: (Response<ResponseBody>) -> R?,
        onNetworkRequest: suspend () -> Unit,
    ): R? = withContext(io) {
        var reauthenticated = false
        while (true) {
            val cooldown = cooldownUntilMillis - clock()
            if (cooldown > 0) throw GarminException.RateLimited((cooldown + 999) / 1000)
            val usedToken = try {
                tokens.validToken()
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                throw e
            } catch (e: Exception) {
                throw GarminException.Unexpected(e)
            }
            onNetworkRequest()
            val response = try {
                call()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                throw GarminException.Network(e)
            }
            val code = response.code()
            when {
                code == 204 -> return@withContext null

                response.isSuccessful -> return@withContext onSuccess(response)

                code == 401 && !reauthenticated -> {
                    response.errorBody()?.close()
                    tokens.invalidate(usedToken)
                    reauthenticated = true
                }

                code == 401 -> {
                    response.errorBody()?.close()
                    throw GarminException.Unauthorized()
                }

                code == 429 -> {
                    response.errorBody()?.close()
                    val retryAfter = response.headers()["Retry-After"]?.trim()?.toLongOrNull()
                    // The shared cooldown, but not the sync status: prefetch stays invisible (rule 8).
                    val until =
                        clock() +
                            (retryAfter ?: PREFETCH_COOLDOWN_SECONDS).coerceIn(1, 15 * 60) * 1000
                    if (until > cooldownUntilMillis) cooldownUntilMillis = until
                    throw GarminException.RateLimited(retryAfter)
                }

                code == 404 -> {
                    response.errorBody()?.close()
                    throw GarminException.NotFound(name)
                }

                else -> {
                    response.errorBody()?.close()
                    throw GarminException.Http(code, name)
                }
            }
        }
        @Suppress("UNREACHABLE_CODE")
        null
    }

    private suspend fun <R> executeWithRetries(
        name: String,
        call: suspend () -> Response<ResponseBody>,
        onSuccess: (Response<ResponseBody>) -> R?,
    ): R? = withContext(io) {
        var reauthenticated = false
        var rateLimitRetries = 0
        // Time this request already waited (cooldowns + 429 backoffs), capped at
        // MAX_TOTAL_WAIT_MILLIS: parallel callers never sleep through minutes of backoff one after
        // another.
        var waitedMillis = 0L
        while (true) {
            val cooldown = cooldownUntilMillis - clock()
            if (cooldown > 0) {
                // Short waits are absorbed here; a long cooldown fails fast (callers fall back to the cache).
                if (cooldown > MAX_INLINE_WAIT_MILLIS ||
                    waitedMillis + cooldown > MAX_TOTAL_WAIT_MILLIS
                ) {
                    throw GarminException.RateLimited((cooldown + 999) / 1000)
                }
                delay(cooldown)
                waitedMillis += cooldown
            }
            val usedToken = try {
                tokens.validToken()
            } catch (e: CancellationException) {
                throw e
            } catch (e: GarminException) {
                throw e
            } catch (e: Exception) {
                throw GarminException.Unexpected(e) // e.g. Keystore failure while saving the token
            }
            val response = try {
                call()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                status.onOffline()
                throw GarminException.Network(e)
            }
            status.onReachedGarmin()
            val code = response.code()
            when {
                code == 204 -> return@withContext null

                response.isSuccessful -> return@withContext onSuccess(response)

                code == 401 && !reauthenticated -> {
                    response.errorBody()?.close()
                    // Invalidate only the token that failed, so parallel 401s cause one exchange.
                    tokens.invalidate(usedToken)
                    reauthenticated = true
                }

                code == 401 -> {
                    response.errorBody()?.close()
                    throw GarminException.Unauthorized()
                }

                code == 429 -> {
                    response.errorBody()?.close()
                    val retryAfter = response.headers()["Retry-After"]?.trim()?.toLongOrNull()
                    // Garmin asks for a longer pause than a request may wait: retrying after the
                    // capped wait would only hit the limit again, so give up and start the cooldown.
                    val pauseTooLong =
                        retryAfter != null && retryAfter * 1000 > MAX_INLINE_WAIT_MILLIS
                    val waitSeconds = (retryAfter ?: (2L shl rateLimitRetries)).coerceIn(1, 60)
                    val waitedTooLong = waitedMillis + waitSeconds * 1000 > MAX_TOTAL_WAIT_MILLIS
                    if (rateLimitRetries >= maxRateLimitRetries || pauseTooLong || waitedTooLong) {
                        // Back off for everyone: automatic refreshes serve the cache until the cooldown ends.
                        startCooldown(
                            (retryAfter ?: GIVE_UP_COOLDOWN_SECONDS).coerceIn(60, 15 * 60) * 1000,
                        )
                        throw GarminException.RateLimited(retryAfter)
                    }
                    rateLimitRetries++
                    startCooldown(waitSeconds * 1000)
                    delay(waitSeconds * 1000)
                    waitedMillis += waitSeconds * 1000
                }

                code == 404 -> {
                    response.errorBody()?.close()
                    throw GarminException.NotFound(name)
                }

                else -> {
                    response.errorBody()?.close()
                    throw GarminException.Http(code, name)
                }
            }
        }
        @Suppress("UNREACHABLE_CODE")
        null
    }

    private fun startCooldown(millis: Long) {
        val until = clock() + millis
        if (until > cooldownUntilMillis) cooldownUntilMillis = until
        status.onRateLimited(until)
    }

    private companion object {
        /** A cooldown shorter than this is waited out inside the request (like the 429 retries). */
        const val MAX_INLINE_WAIT_MILLIS = 60_000L

        /**
         * The most one request waits in total (shared cooldowns plus its own 429 backoffs) before
         * it gives up with [GarminException.RateLimited] and the caller falls back to the cache.
         */
        const val MAX_TOTAL_WAIT_MILLIS = 60_000L

        /** Cooldown after the retries are used up and Garmin sent no Retry-After. */
        const val GIVE_UP_COOLDOWN_SECONDS = 300L

        /** Cooldown after a prefetch 429 without Retry-After: prefetch stops, the screens keep working. */
        const val PREFETCH_COOLDOWN_SECONDS = 60L
    }
}
