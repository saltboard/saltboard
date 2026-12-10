// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** A plain GET for the update checks; a fake in tests. */
fun interface UpdateHttp {
    /**
     * The body of a `200` answer to `GET [url]` as text, or null on **any** failure (no network,
     * timeout, redirect, other status, body over [maxBytes]). Never throws.
     */
    suspend fun get(url: String, accept: String, maxBytes: Long): String?
}

/**
 * [UpdateHttp] over its own OkHttp client (ADR 0011, PRIVACY.md "Update checks"): 3 s connect and
 * 3 s read timeouts, no cookies, no cache, no redirects (a redirect would reach a host that is not
 * on the allowlist, so it counts as a failure), and only a minimal User-Agent: no identifier of
 * the user or the device is ever sent.
 */
class OkHttpUpdateHttp(
    private val client: OkHttpClient,
    /** The blocking HTTP call; tests pass a test dispatcher. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : UpdateHttp {
    override suspend fun get(url: String, accept: String, maxBytes: Long): String? =
        withContext(io) {
            runCatching {
                val request = Request.Builder().url(url).header("Accept", accept).get().build()
                client.newCall(request).execute().use { response ->
                    val body = response.body
                    val source = body.source()
                    // request(n) is true when at least n bytes arrived: the body is too long.
                    val tooLong = body.contentLength() > maxBytes || source.request(maxBytes + 1)
                    if (response.code != HTTP_OK || tooLong) null else source.buffer.readUtf8()
                }
            }.getOrNull()
        }

    companion object {
        private const val HTTP_OK = 200
        private const val TIMEOUT_SECONDS = 3L

        /** The client for [OkHttpUpdateHttp], with [userAgent] (`Saltboard-Android/<version>`). */
        fun client(userAgent: String): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
            }
            .build()
    }
}
