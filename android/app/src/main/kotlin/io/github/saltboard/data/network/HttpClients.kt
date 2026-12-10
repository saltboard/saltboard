// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import android.util.Log
import io.github.saltboard.data.auth.TokenManager
import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit

object HttpClients {
    /**
     * Plain Garmin client: timeouts, an `Accept` header for any type (application/json gives
     * HTTP 406), User-Agent, safe logging. It talks only to [host] (normally
     * [GarminEndpoints.HOST], the Garmin host in `privacy/hosts.txt`): [HostGuardInterceptor]
     * refuses any other host before a connection is opened, and redirects are not followed, so a
     * 3xx reaches the caller as an HTTP error instead of sending the app (and the key or token)
     * to another host. The token and data clients build on it.
     */
    fun base(
        userAgent: String,
        debugLogging: Boolean,
        host: String = GarminEndpoints.HOST,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .addInterceptor(HostGuardInterceptor(host))
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("Accept", "*/*")
                    .header("User-Agent", userAgent)
                    .build(),
            )
        }
        // Request logging exists only in debug builds; release (nightly) builds never log requests.
        .apply { if (debugLogging) addInterceptor(SafeLoggingInterceptor()) }
        .build()

    /**
     * Data client: adds the bearer token held by [tokens] (the executor makes sure it is fresh),
     * only on requests to [host].
     */
    fun api(
        base: OkHttpClient,
        tokens: TokenManager,
        host: String = GarminEndpoints.HOST,
    ): OkHttpClient = base.newBuilder()
        .addInterceptor(BearerTokenInterceptor(host, tokens::currentToken))
        .build()

    fun retrofit(client: OkHttpClient): GarminApi = Retrofit.Builder()
        .baseUrl(GarminEndpoints.BASE_URL)
        .client(client)
        .build()
        .create(GarminApi::class.java)
}

/**
 * Fails every request whose host is not [host] with an [IOException], before OkHttp resolves or
 * connects to it. The message names neither the URL nor its path, which can hold ids or dates.
 */
internal class HostGuardInterceptor(private val host: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!request.url.host.equals(host, ignoreCase = true)) {
            throw IOException("Refused a request to a host other than $host")
        }
        return chain.proceed(request)
    }
}

/**
 * Adds `Authorization: Bearer <token>` from [token] to requests for [host] only, so a request
 * to any other host never carries the token, even if it got past [HostGuardInterceptor].
 */
internal class BearerTokenInterceptor(private val host: String, private val token: () -> String?) :
    Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val value = if (request.url.host.equals(host, ignoreCase = true)) token() else null
        return chain.proceed(
            if (value != null) {
                request.newBuilder().header("Authorization", "Bearer $value").build()
            } else {
                request
            },
        )
    }
}

/**
 * Debug builds only (added when `debugLogging = BuildConfig.DEBUG`): logs method, path template, status and
 * time. Never headers (bearer token), bodies (key exchange) or query strings, and the path is redacted:
 * ids, dates and key-like segments are replaced, so no personal value or secret reaches logcat.
 */
internal class SafeLoggingInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val started = System.nanoTime()
        val response = chain.proceed(request)
        val ms = (System.nanoTime() - started) / 1_000_000
        Log.d(
            "Saltboard-HTTP",
            "${request.method} ${redactPath(request.url.encodedPath)} -> ${response.code} ($ms ms)",
        )
        return response
    }

    companion object {
        /** `/hrv-service/hrv/2026-12-01` -> `/hrv-service/hrv/{date}`; see [SafePath.redact]. */
        fun redactPath(encodedPath: String): String = SafePath.redact(encodedPath)
    }
}
