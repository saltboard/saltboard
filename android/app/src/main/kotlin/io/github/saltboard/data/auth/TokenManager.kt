// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.network.GarminEndpoints
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Exchanges a Personal API key for an access token. */
fun interface TokenExchanger {
    suspend fun exchange(apiKey: String): AccessToken
}

/**
 * `POST .../personal-api-key/token` with `Authorization: ApiKey <key>`.
 * [client] must NOT carry the bearer-token interceptor.
 */
class HttpTokenExchanger(
    private val client: OkHttpClient,
    private val clock: AppClock = SystemAppClock,
    private val url: String = GarminEndpoints.TOKEN_URL,
    /** The blocking HTTP call; tests pass a test dispatcher. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : TokenExchanger {
    override suspend fun exchange(apiKey: String): AccessToken = withContext(io) {
        val request = Request.Builder()
            .url(url)
            .post(ByteArray(0).toRequestBody(null))
            .header("Authorization", "ApiKey ${apiKey.trim()}")
            .header("Accept", "*/*")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                val body = response.body.string()
                when (response.code) {
                    in 200..299 -> runCatching { TokenParser.parse(body, clock.nowMillis()) }
                        .getOrElse {
                            // The parser's message can quote the body, which holds the token: keep
                            // neither the message nor the original exception, only its type.
                            throw GarminException.Parse(
                                "token",
                                IllegalArgumentException(
                                    "Unreadable token response (${it.javaClass.simpleName})",
                                ),
                            )
                        }

                    401, 403 -> throw GarminException.InvalidApiKey(response.code)

                    429 -> throw GarminException.RateLimited(
                        response.header("Retry-After")?.toLongOrNull(),
                    )

                    else -> throw GarminException.Http(response.code, "token")
                }
            }
        } catch (e: IOException) {
            throw GarminException.Network(e)
        }
    }
}

/**
 * Hands out a valid access token: memory -> encrypted store -> exchange with the stored key.
 * Thread-safe; concurrent callers share one exchange.
 */
class TokenManager(
    private val credentials: CredentialStore,
    private val exchanger: TokenExchanger,
    private val clock: AppClock = SystemAppClock,
) {
    private val mutex = Mutex()

    @Volatile
    private var cached: AccessToken? = null

    /** Token currently in memory if still valid (used by the OkHttp interceptor, never blocks). */
    fun currentToken(): String? =
        cached?.takeIf { it.isValidAt(clock.nowMillis(), marginMillis = 0) }?.value

    /** Returns a valid token, exchanging the stored key if needed. Throws [GarminException]. */
    suspend fun validToken(): String = mutex.withLock {
        val now = clock.nowMillis()
        cached?.takeIf { it.isValidAt(now) }?.let { return@withLock it.value }
        credentials.token()?.takeIf { it.isValidAt(now) }?.let {
            cached = it
            return@withLock it.value
        }
        val key = credentials.apiKey() ?: throw GarminException.NoApiKey()
        val fresh = exchanger.exchange(key)
        credentials.saveToken(fresh)
        cached = fresh
        fresh.value
    }

    /**
     * Forget the token (after a 401); the next [validToken] exchanges the key again.
     * With [stale], only that token is dropped: when parallel calls all get 401, the first one
     * re-exchanges and the others keep the fresh token (one exchange instead of N).
     */
    suspend fun invalidate(stale: String? = null) = mutex.withLock {
        val current = cached
        if (stale == null || current == null || current.value == stale) {
            cached = null
            credentials.clearToken()
        }
    }

    /** Validates [apiKey] by exchanging it; on success stores key and token (login). */
    suspend fun signIn(apiKey: String) = mutex.withLock {
        val token = exchanger.exchange(apiKey.trim())
        credentials.saveApiKey(apiKey.trim())
        credentials.saveToken(token)
        cached = token
    }

    /** Logout: wipes key and token. */
    suspend fun signOut() = mutex.withLock {
        cached = null
        credentials.clear()
    }
}
