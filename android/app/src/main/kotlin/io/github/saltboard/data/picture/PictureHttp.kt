// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** Loads the file at a [PictureAddress]; a fake in tests. */
fun interface PictureSource {
    suspend fun load(address: PictureAddress): PictureAnswer
}

/** What came of asking for the picture. */
sealed interface PictureAnswer {
    /** A file, not looked at yet ([PictureDecoder]). */
    class File(val bytes: ByteArray) : PictureAnswer

    /** The answer was no, or nothing the app may take: asking again soon would not help. */
    data object Refused : PictureAnswer

    /** Nobody answered (offline, a time-out, a fault of the server): later it may work. */
    data object Unreachable : PictureAnswer
}

/**
 * Loads the own Garmin profile picture from whatever host Garmin names: the one exception to the
 * fixed list of hosts (`privacy/hosts.txt`, ADR 0022). Only a [PictureAddress] gets in, and only
 * `ProfilePictureStore` holds one, while the setting is on.
 *
 * The [client] ([client]) is its own and shares nothing with the Garmin clients: no key or token,
 * no cookies, no cache, no log. The request names neither the app nor the person: it has OkHttp's
 * ordinary User-Agent, the accepted types and nothing else.
 *
 * Every redirect, at most [MAX_REDIRECTS], is checked like the first address. The file is read up
 * to [MAX_BYTES], whatever length the server claims, and everything together ends after
 * [totalMillis].
 *
 * A phone that sends its traffic through a proxy does not load the picture: the app could not see
 * which address the proxy connects to, and going around it would undo the person's choice.
 */
class PictureHttp(
    private val client: OkHttpClient,
    /** Asked before every request: Android replaces it when the network brings a proxy script. */
    private val proxies: () -> ProxySelector? = ProxySelector::getDefault,
    private val totalMillis: Long = TOTAL_MILLIS,
) : PictureSource {
    override suspend fun load(address: PictureAddress): PictureAnswer {
        val end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(totalMillis)
        var next = address
        repeat(MAX_REDIRECTS + 1) {
            val left = end - System.nanoTime()
            if (left <= 0 || isProxied(next.url)) return PictureAnswer.Unreachable
            when (val step = get(next, left)) {
                is Step.Done -> return step.answer
                is Step.Moved -> next = next.redirect(step.location) ?: return PictureAnswer.Refused
            }
        }
        return PictureAnswer.Refused
    }

    /** Also when the selector cannot tell: it throws for an address it does not understand. */
    private fun isProxied(url: HttpUrl): Boolean = runCatching {
        proxies()?.select(url.toUri()).orEmpty().any { it.type() != Proxy.Type.DIRECT }
    }.getOrDefault(true)

    /** One request, which ends with the coroutine that waits for it. */
    private suspend fun get(address: PictureAddress, nanos: Long): Step =
        suspendCancellableCoroutine { waiting ->
            val request = Request.Builder().url(address.url)
                .header("Accept", "image/png, image/jpeg, image/webp")
                .header("Accept-Encoding", "identity")
                .build()
            val call = client.newCall(request)
            call.timeout().timeout(nanos, TimeUnit.NANOSECONDS)
            waiting.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        val isLocal = e is LocalAddressException
                        waiting.resume(Step.Done(if (isLocal) REFUSED else UNREACHABLE))
                    }

                    override fun onResponse(call: Call, response: Response) {
                        // The connection can still break while the file is read.
                        val step = runCatching { response.use(::read) }
                        waiting.resume(step.getOrElse { Step.Done(UNREACHABLE) })
                    }
                },
            )
        }

    private fun read(response: Response): Step {
        val location = response.header("Location")
        return when (response.code) {
            HTTP_OK -> Step.Done(file(response))
            in REDIRECTS -> if (location == null) Step.Done(REFUSED) else Step.Moved(location)
            in TEMPORARY -> Step.Done(UNREACHABLE)
            else -> Step.Done(REFUSED)
        }
    }

    private fun file(response: Response): PictureAnswer {
        val source = response.body.source()
        // request(n) is true once n bytes have arrived: one more than allowed is too many.
        val isTooLarge = response.body.contentLength() > MAX_BYTES || source.request(MAX_BYTES + 1)
        return if (isTooLarge) REFUSED else PictureAnswer.File(source.buffer.readByteArray())
    }

    private sealed interface Step {
        class Done(val answer: PictureAnswer) : Step

        class Moved(val location: String) : Step
    }

    companion object {
        /** The most a picture may weigh. */
        const val MAX_BYTES = 2L * 1024 * 1024

        const val MAX_REDIRECTS = 3

        private const val TOTAL_MILLIS = 20_000L
        private const val CONNECT_SECONDS = 10L
        private const val HTTP_OK = 200
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)
        private val TEMPORARY = setOf(408, 429) + (500..599)
        private val REFUSED = PictureAnswer.Refused
        private val UNREACHABLE = PictureAnswer.Unreachable

        /**
         * The client of the profile picture and of nothing else. HTTPS alone, names through
         * [PublicDns], no redirects of its own, and no connection kept after the picture is there.
         */
        fun client(resolver: Dns = Dns.SYSTEM): OkHttpClient = OkHttpClient.Builder()
            .dns(PublicDns(resolver))
            .proxy(Proxy.NO_PROXY)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .followRedirects(false)
            .followSslRedirects(false)
            .connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
            .connectTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(CONNECT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
