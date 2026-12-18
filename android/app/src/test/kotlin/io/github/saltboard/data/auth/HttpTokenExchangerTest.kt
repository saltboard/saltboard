// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.FakeClock
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The token call (`POST …/personal-api-key/token`) against a fake transport (an OkHttp
 * interceptor that answers instead of the network): the request it sends, the token it reads, the
 * typed errors for each status, and that the key never shows up in an error.
 */
class HttpTokenExchangerTest {
    private val now = 1_796_000_000_000L
    private val requests = mutableListOf<Request>()

    /** Answers every request with [respond] (or throws what it throws). */
    private fun exchanger(respond: (Request) -> Response): HttpTokenExchanger {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                requests += chain.request()
                respond(chain.request())
            }
            .build()
        return HttpTokenExchanger(client, clock = FakeClock(millisAt = { now }), url = URL)
    }

    private fun answer(
        code: Int,
        body: String = "",
        headers: Map<String, String> = emptyMap(),
    ): (Request) -> Response = { request ->
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("HTTP $code")
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .body(body.toResponseBody())
            .build()
    }

    private fun jwt(expSeconds: Long): String {
        val enc = Base64.getUrlEncoder().withoutPadding()
        val header = enc.encodeToString("""{"alg":"RS256","typ":"JWT"}""".toByteArray())
        val payload = enc.encodeToString("""{"sub":"synthetic","exp":$expSeconds}""".toByteArray())
        return "$header.$payload.signature"
    }

    private fun failure(respond: (Request) -> Response): GarminException = runBlocking {
        try {
            exchanger(respond).exchange(KEY)
            fail("Expected a GarminException")
            error("unreachable")
        } catch (e: GarminException) {
            e
        }
    }

    @Test
    fun postsTheTrimmedKeyAndReadsThePlainTextJwt() = runBlocking {
        val token = jwt(expSeconds = now / 1000 + 86_400)
        val result = exchanger(answer(200, "$token\n")).exchange("  $KEY \n")
        assertEquals(token, result.value)
        assertEquals(now + 86_400_000L, result.expiresAtMillis)
        val request = requests.single()
        assertEquals("POST", request.method)
        assertEquals(URL, request.url.toString())
        assertEquals("ApiKey $KEY", request.header("Authorization"))
        // The key travels only in the header: never in the URL.
        assertFalse(request.url.toString().contains(KEY))
    }

    @Test
    fun aJsonAnswerWithExpiresInIsReadToo() = runBlocking {
        val result = exchanger(answer(200, """{"access_token":"opaque","expires_in":3600}"""))
            .exchange(KEY)
        assertEquals("opaque", result.value)
        assertEquals(now + 3_600_000L, result.expiresAtMillis)
    }

    @Test
    fun aRejectedKeyIsInvalidApiKey() {
        listOf(401, 403).forEach { code ->
            val error = failure(answer(code))
            assertTrue(error is GarminException.InvalidApiKey)
            assertEquals(code, (error as GarminException.InvalidApiKey).code)
            assertTrue(error.requiresLogin)
        }
    }

    @Test
    fun aRateLimitCarriesRetryAfter() {
        val error = failure(answer(429, headers = mapOf("Retry-After" to "30")))
        assertEquals(30L, (error as GarminException.RateLimited).retryAfterSeconds)
        assertFalse(error.requiresLogin)
    }

    @Test
    fun otherStatusesAndBadBodiesAreTypedErrors() {
        val http = failure(answer(500))
        assertEquals(500, (http as GarminException.Http).code)
        assertTrue(failure(answer(200, "  ")) is GarminException.Parse)
        assertTrue(failure(answer(200, """{"unexpected":1}""")) is GarminException.Parse)
    }

    @Test
    fun noConnectionIsANetworkError() {
        val error = failure { throw IOException("unreachable host") }
        assertTrue(error is GarminException.Network)
        assertFalse(error.requiresLogin)
    }

    @Test
    fun errorsNeverContainTheKey() {
        val errors = listOf(
            failure(answer(401)),
            failure(answer(429)),
            failure(answer(500, "echo $KEY")),
            failure(answer(200, "{\"error\":\"$KEY\"}")),
            failure { throw IOException("failed for $KEY") },
        )
        errors.forEach { error ->
            assertFalse("$error leaks the key", error.toString().contains(KEY))
            assertFalse("$error leaks the key", error.message.orEmpty().contains(KEY))
        }
    }

    @Test
    fun anUnreadableAnswerNeverQuotesTheToken() {
        val token = "synthetic-access-token-0003"
        listOf("{\"access_token\":\"$token\"", "\"$token", "{\"access_token\": [\"$token\"]}")
            .forEach { body ->
                val error = failure(answer(200, body))
                assertTrue(error is GarminException.Parse)
                generateSequence<Throwable>(error) { it.cause }.forEach { e ->
                    assertFalse("$e quotes the token", e.toString().contains(token))
                    assertFalse("$e quotes the token", e.message.orEmpty().contains(token))
                }
            }
    }

    private companion object {
        const val KEY = "synthetic-personal-api-key-0002"
        const val URL = "https://example.invalid/personal-api-key/token"
    }
}
