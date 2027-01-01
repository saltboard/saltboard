// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.cache.CachePolicy
import io.github.saltboard.data.cache.CachedResponse
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.devlog.NetworkLogEntry.Kind
import io.github.saltboard.data.devlog.loadFailed
import io.github.saltboard.data.devlog.logName
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import io.github.saltboard.data.request.CacheOnlyRequest
import io.github.saltboard.data.request.DataAgeCollector
import io.github.saltboard.data.request.PrefetchRequest
import io.github.saltboard.data.request.QuietRequest
import io.github.saltboard.data.request.SyncStatusTracker
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/**
 * Runs one Garmin call with:
 * - a valid bearer token (exchanged on demand; on 401 the token is re-exchanged once),
 * - `204` / empty / `null` bodies mapped to "no data" (null),
 * - `429` handled with Retry-After (or exponential) backoff, at most [maxRateLimitRetries] times,
 *   and a shared cooldown afterwards so other requests do not hammer Garmin either; a Retry-After
 *   longer than a request may wait (60 s) starts the cooldown at once instead of retrying before
 *   Garmin allows it,
 * - a cache lookup/store around it ([cacheKey] + [Freshness], see [CachePolicy]); the store goes
 *   through [fence], so a response that arrives after a sign-out is not cached,
 * - in-flight deduplication: concurrent requests for the same key make one call,
 * - stale-while-revalidate fallback: when Garmin cannot be reached (offline, rate limited) the
 *   stale cached body is served instead of failing, and [status] says so,
 * - auth failures reported once, here: every error that needs a new login
 *   ([GarminException.requiresLogin]: key rejected by the token exchange, 401 after a re-exchange,
 *   no key) goes to [onAuthFailure] (`SessionManager.reportAuthFailure`) before it is thrown, with
 *   the session the request was sent in.
 */
class GarminApiExecutor(
    private val tokens: TokenManager,
    private val cache: ResponseCache,
    /** The session fence; the generation is captured when a request starts. */
    private val fence: SessionFence,
    private val clock: AppClock = SystemAppClock,
    private val maxRateLimitRetries: Int = 3,
    private val status: SyncStatusTracker = SyncStatusTracker(),
    /** Where requests run and backoffs wait; tests pass a test dispatcher (virtual time). */
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Where responses are decoded (activity details are large); tests pass a test dispatcher. */
    private val compute: CoroutineDispatcher = Dispatchers.Default,
    /**
     * Told about every error that needs a new login and the session ([SessionFence.session]) its
     * request began in, then the error is thrown as usual. Must return at once (the session signs
     * out in its own scope).
     */
    private val onAuthFailure: (GarminException, Long) -> Unit = { _, _ -> },
    /** The developer options' log: cache decisions and failed loads (#224); null logs nothing. */
    private val log: NetworkLog? = null,
) {
    /** One lock per cache key: the second caller waits for the first and reuses its response. */
    private val locks = KeyedLocks()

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
    fun isCoolingDown(): Boolean = cooldownUntilMillis > clock.nowMillis()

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
    ): T? {
        val body = getRaw(cacheKey, freshness, refresh, call)
        return try {
            // Decode off the main thread: activity details are large.
            withContext(compute) { GarminJson.decodeGarmin(deserializer, body) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw GarminException.Parse(cacheKey, e).also { log?.loadFailed(cacheKey, it) }
        }
    }

    /**
     * [get] for a call whose 404 means "no data here" (a day without a fitness age, a weigh-in
     * search block): the 404 is turned into a 204 before anything else sees it, so it is cached
     * like one (null) under the usual data-age rules and a settled day or range is never asked
     * again; a cache-only peek finds it too. Any other error status still throws.
     */
    suspend fun <T> getOrEmpty(
        cacheKey: String,
        freshness: Freshness,
        refresh: Boolean,
        deserializer: DeserializationStrategy<T>,
        call: suspend () -> Response<ResponseBody>,
    ): T? = get(cacheKey, freshness, refresh, deserializer) {
        val response = call()
        if (response.code() == HTTP_NOT_FOUND) {
            response.errorBody()?.close()
            Response.success<ResponseBody>(HTTP_NO_CONTENT, null)
        } else {
            response
        }
    }

    /**
     * [getOrEmpty] for data that does not change once Garmin has it (activity details, #225): a
     * 404 is cached as no data the same way, so it is asked again only when the entry is stale or
     * on a pull-to-refresh, but it never replaces a cached body that has data. That body is
     * stored again with the new time, so a 404 neither loses data already on the phone nor makes
     * every later open ask again. The cache is read inside the request, which runs under the
     * key's lock.
     */
    suspend fun <T> getOrEmptyKeepingData(
        cacheKey: String,
        freshness: Freshness,
        refresh: Boolean,
        deserializer: DeserializationStrategy<T>,
        call: suspend () -> Response<ResponseBody>,
    ): T? = getOrEmpty(cacheKey, freshness, refresh, deserializer) {
        val response = call()
        val kept = if (response.code() == HTTP_NOT_FOUND) cachedOrNull(cacheKey)?.body else null
        if (kept == null) {
            response
        } else {
            response.errorBody()?.close()
            Response.success(kept.toResponseBody())
        }
    }

    /** Raw body (cached), null when Garmin has no data. */
    suspend fun getRaw(
        cacheKey: String,
        freshness: Freshness,
        refresh: Boolean,
        call: suspend () -> Response<ResponseBody>,
    ): String? {
        currentCoroutineContext()[CacheOnlyRequest]?.let { cacheOnly ->
            // A peek (GarminRepository.cachedOnly): the cached body, stale or not, never the
            // network.
            val entry = cachedOrNull(cacheKey) ?: run {
                cacheOnly.onMiss()
                throw GarminException.Network(IOException("Not cached"))
            }
            return served(entry, freshness)
        }
        val requestedAt = clock.nowMillis()
        val session = fence.generation()
        if (!refresh) {
            cachedOrNull(cacheKey)?.let {
                if (isFresh(it, freshness)) return served(it, freshness, cacheKey, Kind.CacheFresh)
            }
        }
        return locks.withLock(cacheKey) {
            val cached = cachedOrNull(cacheKey)
            // Dedupe: a request for this key finished while we waited for the lock; reuse its
            // response.
            if (cached != null &&
                cached.storedAtMillis >= requestedAt
            ) {
                return@withLock served(cached, freshness, cacheKey, Kind.CacheShared)
            }
            if (!refresh && cached != null &&
                isFresh(cached, freshness)
            ) {
                return@withLock served(cached, freshness, cacheKey, Kind.CacheFresh)
            }
            val body = try {
                fetch(cacheKey, call)
            } catch (e: GarminException) {
                // Stale-while-revalidate: keep showing what we have when Garmin cannot be reached.
                val unreachable = e is GarminException.Network || e is GarminException.RateLimited
                if (unreachable && cached != null) {
                    log?.event(Kind.CacheStale, cacheKey, e.logName())
                    return@withLock served(cached, freshness)
                }
                log?.loadFailed(cacheKey, e)
                throw e
            }
            val now = clock.nowMillis()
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
        CachePolicy.isFresh(entry, freshness, clock.nowMillis(), clock.zone)

    private suspend fun cachedOrNull(key: String): CachedResponse? = try {
        cache.get(key)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** [entry]'s body, recorded in the developer options' log as [kind] of [key] when given. */
    private suspend fun served(
        entry: CachedResponse,
        freshness: Freshness,
        key: String? = null,
        kind: Kind? = null,
    ): String? {
        if (key != null && kind != null) log?.event(kind, key)
        reportAge(entry.storedAtMillis, freshness)
        return entry.body
    }

    /**
     * Tells a [DataAgeCollector] (if the caller installed one) how old the live data it gets is.
     */
    private suspend fun reportAge(storedAtMillis: Long, freshness: Freshness) {
        val collector = currentCoroutineContext()[DataAgeCollector] ?: return
        collector.reportFetch(storedAtMillis)
        if (freshness !is Freshness.Days ||
            CachePolicy.isFinal(storedAtMillis, freshness, clock.zone)
        ) {
            return
        }
        collector.report(storedAtMillis)
    }

    /**
     * Uncached call returning the open response (for streaming downloads). Caller must close the
     * body.
     */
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
    ): R? {
        val session = fence.session()
        return try {
            val context = currentCoroutineContext()
            when {
                context[PrefetchRequest] != null -> send(name, call, onSuccess, shown = false)

                context[QuietRequest] != null ->
                    asForeground { send(name, call, onSuccess, shown = false) }

                else -> asForeground { send(name, call, onSuccess, shown = true) }
            }
        } catch (e: GarminException) {
            // The one place that routes a lost login to the session (no screen does it itself).
            if (e.requiresLogin) onAuthFailure(e, session)
            throw e
        }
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
     * Sends one request; the status handling is the same for every request, only a 429 and the
     * sync status depend on [shown]:
     * - a screen's request ([shown]) waits out a short cooldown, retries a 429 with backoff, starts
     *   the shared cooldown when it gives up and updates the sync status;
     * - a prefetch request or a quiet read (architecture.md section 10.2) fails at once on a
     *   cooldown or a 429 (which starts the shared cooldown) and never updates the sync status, so
     *   neither shows.
     *
     * Every request re-exchanges the token once on a 401.
     */
    private suspend fun <R> send(
        name: String,
        call: suspend () -> Response<ResponseBody>,
        onSuccess: (Response<ResponseBody>) -> R?,
        shown: Boolean,
    ): R? = withContext(io) {
        var reauthenticated = false
        var rateLimitRetries = 0
        // Time this request already waited (cooldowns + 429 backoffs), capped at
        // MAX_TOTAL_WAIT_MILLIS: parallel callers never sleep through minutes of backoff one after
        // another.
        var waitedMillis = 0L
        while (true) {
            waitedMillis += awaitCooldown(shown, waitedMillis)
            val usedToken = validToken()
            val response = response(call, shown)
            val code = response.code()
            if (code == HTTP_NO_CONTENT) return@withContext null
            if (response.isSuccessful) return@withContext onSuccess(response)
            response.errorBody()?.close()
            when {
                code == HTTP_UNAUTHORIZED && !reauthenticated -> {
                    // Invalidate only the token that failed, so parallel 401s cause one exchange.
                    tokens.invalidate(usedToken)
                    reauthenticated = true
                }

                code == HTTP_TOO_MANY_REQUESTS -> {
                    val retryAfter = response.headers()["Retry-After"]?.trim()?.toLongOrNull()
                    val wait = rateLimitWait(retryAfter, shown, rateLimitRetries, waitedMillis)
                        ?: throw GarminException.RateLimited(retryAfter)
                    rateLimitRetries++
                    delay(wait)
                    waitedMillis += wait
                }

                else -> throw failure(code, name)
            }
        }
        @Suppress("UNREACHABLE_CODE")
        null
    }

    /**
     * Waits out a running shared cooldown when a screen's request ([shown]) may (short, and within
     * its total wait after [waitedMillis]) and returns the time waited; otherwise fails fast, and
     * the caller falls back to the cache.
     */
    private suspend fun awaitCooldown(shown: Boolean, waitedMillis: Long): Long {
        val cooldown = cooldownUntilMillis - clock.nowMillis()
        if (cooldown <= 0) return 0
        if (!shown || cooldown > MAX_INLINE_WAIT_MILLIS ||
            waitedMillis + cooldown > MAX_TOTAL_WAIT_MILLIS
        ) {
            throw GarminException.RateLimited((cooldown + 999) / 1000)
        }
        delay(cooldown)
        return cooldown
    }

    /** A valid bearer token; a failure other than a [GarminException] is wrapped. */
    private suspend fun validToken(): String = try {
        tokens.validToken()
    } catch (e: CancellationException) {
        throw e
    } catch (e: GarminException) {
        throw e
    } catch (e: Exception) {
        throw GarminException.Unexpected(e) // e.g. Keystore failure while saving the token
    }

    /**
     * The response of [call]; no connection is a [GarminException.Network]. A screen's request
     * ([shown]) tells the sync status whether Garmin was reached.
     */
    private suspend fun response(
        call: suspend () -> Response<ResponseBody>,
        shown: Boolean,
    ): Response<ResponseBody> = try {
        call().also { if (shown) status.onReachedGarmin() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        if (shown) status.onOffline()
        throw GarminException.Network(e)
    }

    /** The error of a failed response with [code] (a 401 after the re-exchange) to [name]. */
    private fun failure(code: Int, name: String): GarminException = when (code) {
        HTTP_UNAUTHORIZED -> GarminException.Unauthorized()
        HTTP_NOT_FOUND -> GarminException.NotFound(name)
        else -> GarminException.Http(code, name)
    }

    /**
     * How long a request waits before it retries a 429, or null when it gives up. A prefetch
     * request or a quiet read never retries: it starts the shared cooldown but not the sync status,
     * so prefetch stays invisible (rule 8). A screen's request retries with backoff ([retries]
     * retries so far, [waitedMillis] waited in total), with the shared cooldown started for the
     * wait, and gives up with the longer give-up cooldown.
     */
    private fun rateLimitWait(
        retryAfter: Long?,
        shown: Boolean,
        retries: Int,
        waitedMillis: Long,
    ): Long? {
        if (!shown) {
            val until = clock.nowMillis() +
                (retryAfter ?: PREFETCH_COOLDOWN_SECONDS).coerceIn(1, 15 * 60) * 1000
            if (until > cooldownUntilMillis) cooldownUntilMillis = until
            return null
        }
        // Garmin asks for a longer pause than a request may wait: retrying after the capped wait
        // would only hit the limit again, so give up and start the cooldown.
        val pauseTooLong = retryAfter != null && retryAfter * 1000 > MAX_INLINE_WAIT_MILLIS
        val waitSeconds = (retryAfter ?: (2L shl retries)).coerceIn(1, 60)
        val waitedTooLong = waitedMillis + waitSeconds * 1000 > MAX_TOTAL_WAIT_MILLIS
        if (retries >= maxRateLimitRetries || pauseTooLong || waitedTooLong) {
            // Back off for everyone: automatic refreshes serve the cache until the cooldown ends.
            startCooldown((retryAfter ?: GIVE_UP_COOLDOWN_SECONDS).coerceIn(60, 15 * 60) * 1000)
            return null
        }
        startCooldown(waitSeconds * 1000)
        return waitSeconds * 1000
    }

    private fun startCooldown(millis: Long) {
        val until = clock.nowMillis() + millis
        if (until > cooldownUntilMillis) cooldownUntilMillis = until
        status.onRateLimited(until)
    }

    private companion object {
        const val HTTP_NO_CONTENT = 204
        const val HTTP_UNAUTHORIZED = 401
        const val HTTP_NOT_FOUND = 404
        const val HTTP_TOO_MANY_REQUESTS = 429

        /** A cooldown shorter than this is waited out inside the request (like the 429 retries). */
        const val MAX_INLINE_WAIT_MILLIS = 60_000L

        /**
         * The most one request waits in total (shared cooldowns plus its own 429 backoffs) before
         * it gives up with [GarminException.RateLimited] and the caller falls back to the cache.
         */
        const val MAX_TOTAL_WAIT_MILLIS = 60_000L

        /** Cooldown after the retries are used up and Garmin sent no Retry-After. */
        const val GIVE_UP_COOLDOWN_SECONDS = 300L

        /**
         * Cooldown after a prefetch 429 without Retry-After: prefetch stops, the screens keep
         * working.
         */
        const val PREFETCH_COOLDOWN_SECONDS = 60L
    }
}
