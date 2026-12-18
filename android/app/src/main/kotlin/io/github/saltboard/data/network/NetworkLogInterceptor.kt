// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.devlog.LogMasking
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.devlog.NetworkLogEntry
import io.github.saltboard.data.devlog.NetworkLogLevel
import java.io.IOException
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.Request
import okhttp3.Response

/**
 * Adds every Garmin request to the developer options' [log] (#224), in release builds too, while
 * the log is on; it never writes to logcat. The one place requests reach the log.
 *
 * - **Basic**: method, the redacted path template ([SafePath.redact]: `{id}`, `{date}`,
 *   `?{query}`), status or the network error's type, time taken. No headers, no bodies.
 * - **Extended**: also the full path with its query and the response body (text only, at most
 *   [NetworkLog.MAX_BODY_CHARS] characters, read with `peekBody`, so the caller still gets all
 *   of it).
 *
 * At both levels headers are never kept, the credential of the request's own `Authorization`
 * header (the key of the token exchange) is masked wherever it appears, and the token exchange's
 * answer is never kept ([NetworkLogEntry.Body.Hidden]); [NetworkLog] masks the token in memory and
 * secret-like values on top ([LogMasking]). The bearer token is added after this interceptor, so
 * the request seen here does not carry it.
 */
internal class NetworkLogInterceptor(
    private val log: NetworkLog,
    /** The path of the token exchange, whose answer is the token. */
    private val tokenPath: String = TOKEN_PATH,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val level = log.level.value
        if (level == NetworkLogLevel.Off) return chain.proceed(request)
        val generation = log.generation()
        val secrets = listOfNotNull(LogMasking.credentialOf(request.header("Authorization")))
        val started = System.nanoTime()
        val response = try {
            chain.proceed(request)
        } catch (e: IOException) {
            val failed = entry(request, level, started, null, e.javaClass.simpleName)
            log.add(LogMasking.mask(failed, secrets), generation)
            throw e
        }
        val body = if (level == NetworkLogLevel.Extended) body(request, response) else null
        val entry = entry(request, level, started, response.code, null)
            .copy(body = body ?: NetworkLogEntry.Body.None)
        log.add(LogMasking.mask(entry, secrets), generation)
        return response
    }

    private fun entry(
        request: Request,
        level: NetworkLogLevel,
        startedNanos: Long,
        status: Int?,
        detail: String?,
    ): NetworkLogEntry {
        val url = request.url
        val target = if (level == NetworkLogLevel.Extended) {
            url.encodedPath + (url.encodedQuery?.let { "?$it" } ?: "")
        } else {
            SafePath.redact(url.encodedPath) + (if (url.encodedQuery != null) "?{query}" else "")
        }
        return NetworkLogEntry(
            level = level,
            kind = NetworkLogEntry.Kind.Request,
            method = request.method,
            target = target,
            status = status,
            durationMillis = (System.nanoTime() - startedNanos) / NANOS_PER_MILLI,
            detail = detail,
        )
    }

    /** The body an extended entry keeps: hidden for the token exchange, text only otherwise. */
    private fun body(request: Request, response: Response): NetworkLogEntry.Body {
        if (request.url.encodedPath == tokenPath) return NetworkLogEntry.Body.Hidden
        val length = response.body.contentLength().takeIf { it >= 0 }
        // A body without a type that does not decode to text (a FIT file) is not kept either.
        val peeked = if (isText(response.body.contentType())) {
            runCatching { response.peekBody(MAX_BODY_BYTES).string() }.getOrNull()
                ?.takeUnless { text -> text.any { it == '\u0000' || it == '\uFFFD' } }
        } else {
            null
        }
        if (peeked == null) return NetworkLogEntry.Body.Binary(length)
        val truncated = peeked.length > NetworkLog.MAX_BODY_CHARS ||
            (length?.let { it > MAX_BODY_BYTES } ?: (peeked.length >= MAX_BODY_BYTES))
        return NetworkLogEntry.Body.Text(peeked.take(NetworkLog.MAX_BODY_CHARS), truncated)
    }

    /** JSON, XML or any `text/…`; a body without a type counts as text (Garmin's errors). */
    private fun isText(type: MediaType?): Boolean = type == null ||
        type.type == "text" ||
        type.subtype.contains("json") ||
        type.subtype.contains("xml")

    private companion object {
        val TOKEN_PATH = "/" + GarminEndpoints.TOKEN_URL.removePrefix(GarminEndpoints.BASE_URL)

        /** Bytes read ahead for the body; enough for [NetworkLog.MAX_BODY_CHARS] characters. */
        const val MAX_BODY_BYTES = 64L * 1024

        const val NANOS_PER_MILLI = 1_000_000L
    }
}
