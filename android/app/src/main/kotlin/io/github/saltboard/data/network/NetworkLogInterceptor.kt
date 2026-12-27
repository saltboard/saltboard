// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.devlog.LogMasking
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.devlog.NetworkLogEntry
import io.github.saltboard.data.devlog.NetworkLogLevel
import io.github.saltboard.data.error.SafePath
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
        val type = response.body.contentType()
        val peeked = if (isText(type)) {
            runCatching { response.peekBody(MAX_BODY_BYTES).bytes() }.getOrNull()
                ?.let { decode(it, type) }
                ?.takeUnless { text -> text.any { it == '\u0000' || it == '\uFFFD' } }
        } else {
            null
        }
        if (peeked == null) return NetworkLogEntry.Body.Binary(length)
        val truncated = peeked.length > NetworkLog.MAX_BODY_CHARS ||
            (length?.let { it > MAX_BODY_BYTES } ?: (peeked.length >= MAX_BODY_BYTES))
        return NetworkLogEntry.Body.Text(peeked.take(NetworkLog.MAX_BODY_CHARS), truncated)
    }

    /**
     * [bytes] as text in [type]'s charset (UTF-8 when it names none). The read stops after
     * [MAX_BODY_BYTES], which can cut a UTF-8 character in two: that incomplete last character is
     * dropped, so a cut text answer is not mistaken for binary.
     */
    private fun decode(bytes: ByteArray, type: MediaType?): String {
        val charset = type?.charset() ?: Charsets.UTF_8
        val whole = if (charset == Charsets.UTF_8) dropIncompleteUtf8Tail(bytes) else bytes
        return String(whole, charset)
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

/**
 * [bytes] without a UTF-8 sequence cut off at its end (a lead byte whose continuation bytes are
 * missing); complete or non-UTF-8 endings are kept as they are.
 */
internal fun dropIncompleteUtf8Tail(bytes: ByteArray): ByteArray {
    var lead = bytes.size - 1
    // At most 3 continuation bytes (10xxxxxx) follow a lead byte.
    while (lead >= 0 && bytes.size - lead <= MAX_UTF8_CONTINUATIONS &&
        (bytes[lead].toInt() and 0xC0) == 0x80
    ) {
        lead--
    }
    if (lead < 0) return bytes
    val b = bytes[lead].toInt() and 0xFF
    val length = when {
        b < 0x80 -> 1
        b shr 5 == 0x06 -> 2
        b shr 4 == 0x0E -> 3
        b shr 3 == 0x1E -> 4
        else -> return bytes
    }
    return if (bytes.size - lead < length) bytes.copyOf(lead) else bytes
}

private const val MAX_UTF8_CONTINUATIONS = 3
