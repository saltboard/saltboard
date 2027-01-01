// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.network.HttpClients
import io.github.saltboard.data.repository.AccountReport
import io.github.saltboard.data.repository.DefaultGarminRepository
import io.github.saltboard.data.repository.OwnPictureReport
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody

/** What [garminRepository] sends as its `User-Agent`. */
const val USER_AGENT = "Saltboard-test"

/**
 * The [DefaultGarminRepository] over the real Retrofit interface, executor and OkHttp clients of a
 * debug build; [garmin] answers each request instead of the network ([answer]), or throws. For a
 * test of requests, caching and errors; a ViewModel's test takes [FakeGarminRepository].
 */
fun garminRepository(
    clock: AppClock,
    cache: ResponseCache = MemoryResponseCache(),
    io: CoroutineDispatcher = Dispatchers.IO,
    ownPictureReports: () -> OwnPictureReport = { { _, _ -> } },
    accountReports: () -> AccountReport = { {} },
    log: NetworkLog? = null,
    fence: SessionFence = SessionFence(),
    garmin: (Request) -> Response,
): DefaultGarminRepository {
    val tokens = fakeTokens()
    val base = HttpClients.base(USER_AGENT, debugLogging = true, networkLog = log)
    val client = HttpClients.api(base, tokens)
        .newBuilder()
        .addInterceptor { chain -> garmin(chain.request()) }
        .build()
    return DefaultGarminRepository(
        api = HttpClients.retrofit(client),
        executor = GarminApiExecutor(tokens, cache, fence, clock = clock, log = log),
        cache = cache,
        clock = clock,
        io = io,
        ownPictureReports = ownPictureReports,
        accountReports = accountReports,
    )
}

/** Garmin's answer to this request: the status [code] and a [body], empty by default. */
fun Request.answer(code: Int, body: ResponseBody = "".toResponseBody()): Response =
    Response.Builder()
        .request(this)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("HTTP $code")
        .body(body)
        .build()
