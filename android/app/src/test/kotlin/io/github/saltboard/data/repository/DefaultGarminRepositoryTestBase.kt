// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.network.HttpClients
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.fakeTokens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Collections
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * The [DefaultGarminRepository] of the repository tests ([DefaultGarminRepositoryTest],
 * [DefaultGarminRepositoryActivitiesTest]) over the real Retrofit interface, the real executor and
 * the real OkHttp clients, with a fake transport (an interceptor that answers instead of Garmin)
 * that records the requests. All bodies are synthetic.
 */
open class DefaultGarminRepositoryTestBase {
    protected var today: LocalDate = LocalDate.parse("2026-12-05")
    protected val now = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli()

    /**
     * The clock of the executor and the repository; tests move it, and [today], when time matters.
     */
    protected var clock = now
    protected val requests: MutableList<Request> = Collections.synchronizedList(mutableListOf())

    /** What the fake Garmin answers: a status and a body (null = 204). */
    protected data class Answer(val code: Int = 200, val body: String? = "null")

    protected fun repository(
        zone: ZoneId = ZoneOffset.UTC,
        respondBody: ((Request) -> ResponseBody)? = null,
        io: CoroutineDispatcher = Dispatchers.IO,
        ownPictureReports: () -> OwnPictureReport = { { _, _ -> } },
        cache: ResponseCache = MemoryResponseCache(),
        respond: (Request) -> Answer = { Answer() },
    ): DefaultGarminRepository {
        val tokens = fakeTokens()
        val client = HttpClients.api(HttpClients.base(USER_AGENT, debugLogging = true), tokens)
            .newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                requests += request
                val answer = respond(request)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (answer.body == null && answer.code == 200) 204 else answer.code)
                    .message("HTTP ${answer.code}")
                    .body(respondBody?.invoke(request) ?: answer.body.orEmpty().toResponseBody())
                    .build()
            }
            .build()
        return DefaultGarminRepository(
            api = HttpClients.retrofit(client),
            executor = GarminApiExecutor(
                tokens,
                cache,
                SessionFence(),
                clock = FakeClock(millisAt = { clock }, zoneAt = { zone }),
            ),
            cache = cache,
            clock = FakeClock({ today }, { clock }, { zone }),
            io = io,
            ownPictureReports = ownPictureReports,
        )
    }

    protected val paths: List<String> get() = synchronized(requests) {
        requests.map { it.url.encodedPath }
    }

    protected companion object {
        const val USER_AGENT = "Saltboard-test"
    }
}
