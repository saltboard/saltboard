// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.HttpTokenExchanger
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.devlog.NetworkLogEntry
import io.github.saltboard.data.devlog.NetworkLogEntry.Body
import io.github.saltboard.data.devlog.NetworkLogLevel
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.InMemoryCredentialStore
import java.io.IOException
import java.net.SocketTimeoutException
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The developer options' network log through the app's real clients (#224): the API key and the
 * access token never reach an entry or the copied text, at either level, even when Garmin's
 * answer, the path or the query carries them; the basic level keeps no body, ids or dates; the
 * extended level keeps the full path and the body, but never the token exchange's answer. The
 * transport is a fake that answers instead of the network.
 */
class NetworkLogInterceptorTest {
    private val clock = FakeClock(LocalDate.of(2026, 12, 18), 1_000L, ZoneOffset.UTC)

    /** The token the fake exchange hands out; the log masks it as the app's container does. */
    private val tokens = TokenManager(
        InMemoryCredentialStore(),
        { AccessToken(TOKEN, Long.MAX_VALUE) },
    )

    private val log = NetworkLog(clock, secrets = { listOfNotNull(tokens.currentToken()) })

    /** Answers every request with [code] and [body] (as JSON) and records it in [sent]. */
    private fun transport(
        sent: MutableList<Request>,
        code: Int = 200,
        body: String = "",
        type: String? = "application/json",
    ) = Interceptor { chain ->
        sent += chain.request()
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("x")
            .body(body.toResponseBody(type?.toMediaType()))
            .build()
    }

    /** The data client as `AppContainer` builds it, over [transport]. */
    private fun dataClient(transport: Interceptor): OkHttpClient = HttpClients.api(
        HttpClients.base("Saltboard-Test", debugLogging = false, networkLog = log),
        tokens,
    ).newBuilder().addInterceptor(transport).build()

    private fun get(client: OkHttpClient, path: String) {
        client.newCall(Request.Builder().url(GarminEndpoints.BASE_URL + path).build())
            .execute()
            .use { it.body.string() }
    }

    /** Every text of every entry and the copied log: none of it may hold a secret. */
    private fun everything(): String {
        val entries = log.entries.value
        return entries.joinToString("\n") { entry ->
            listOfNotNull(
                entry.target,
                entry.detail,
                entry.method,
                (entry.body as? Body.Text)?.value,
            ).joinToString("\n")
        } + "\n" + log.copyText(entries)
    }

    private fun assertNoSecret() {
        val text = everything()
        assertFalse("token in the log:\n$text", TOKEN in text)
        assertFalse("key in the log:\n$text", API_KEY in text)
    }

    private fun signIn() = runBlocking { tokens.signIn(API_KEY) }

    @Test
    fun offRecordsNothing() {
        signIn()
        get(dataClient(transport(mutableListOf())), "hrv-service/hrv/2026-12-01")
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun basicKeepsTheRedactedLineOnly() {
        signIn()
        log.setLevel(NetworkLogLevel.Basic)
        val sent = mutableListOf<Request>()
        get(
            dataClient(transport(sent, 404, """{"message":"x","value":61}""")),
            "activity-service/activity/123456/details?maxChartSize=2000",
        )

        val entry = log.entries.value.single()
        assertEquals(NetworkLogEntry.Kind.Request, entry.kind)
        assertEquals("GET", entry.method)
        assertEquals("/activity-service/activity/{id}/details?{query}", entry.target)
        assertEquals(404, entry.status)
        assertEquals(Body.None, entry.body)
        assertEquals(NetworkLogEntry.Outcome.Warning, entry.outcome)
        // The bearer token went to Garmin, but not into the log.
        assertEquals("Bearer $TOKEN", sent.single().header("Authorization"))
        assertNoSecret()
    }

    @Test
    fun extendedKeepsPathQueryAndBodyWithSecretsMasked() {
        signIn()
        log.setLevel(NetworkLogLevel.Extended)
        // A worst case: Garmin echoes the token and the key in its answer and the query names one.
        val answer = """{"activityId":123456,"echo":"$TOKEN","access_token":"other-secret",""" +
            """"apiKey":"$API_KEY","heartRate":61}"""
        get(
            dataClient(transport(mutableListOf(), 200, answer)),
            "activity-service/activity/123456/details?maxChartSize=2000&token=$TOKEN",
        )

        val entry = log.entries.value.single()
        assertEquals(
            "/activity-service/activity/123456/details?maxChartSize=2000&token=***",
            entry.target,
        )
        val body = (entry.body as Body.Text).value
        assertTrue(body, body.contains("\"activityId\":123456"))
        assertTrue(body, body.contains("\"heartRate\":61"))
        assertTrue(body, body.contains("\"access_token\":\"***\""))
        assertFalse(body, body.contains("other-secret"))
        assertNoSecret()
    }

    @Test
    fun tokenExchangeNeverKeepsTheKeyOrTheToken() {
        for (level in listOf(NetworkLogLevel.Basic, NetworkLogLevel.Extended)) {
            log.setLevel(NetworkLogLevel.Off)
            log.setLevel(level)
            val client = HttpClients.base("Saltboard-Test", debugLogging = false, networkLog = log)
                .newBuilder()
                .addInterceptor(
                    transport(
                        mutableListOf(),
                        200,
                        """{"access_token":"$TOKEN","expires_in":3600,"echo":"$API_KEY"}""",
                    ),
                )
                .build()
            val token = runBlocking { HttpTokenExchanger(client, clock).exchange(API_KEY) }
            assertEquals(TOKEN, token.value)

            val entry = log.entries.value.single()
            assertEquals("POST", entry.method)
            assertEquals(200, entry.status)
            val expectedBody = if (level == NetworkLogLevel.Extended) Body.Hidden else Body.None
            assertEquals(expectedBody, entry.body)
            assertNoSecret()
        }
    }

    @Test
    fun rejectedKeyIsMaskedToo() {
        log.setLevel(NetworkLogLevel.Extended)
        val client = HttpClients.base("Saltboard-Test", debugLogging = false, networkLog = log)
            .newBuilder()
            .addInterceptor(transport(mutableListOf(), 401, """{"error":"bad key $API_KEY"}"""))
            .build()
        val exchange = runCatching {
            runBlocking { HttpTokenExchanger(client, clock).exchange(API_KEY) }
        }

        assertTrue(exchange.isFailure)
        assertEquals(401, log.entries.value.single().status)
        assertNoSecret()
    }

    @Test
    fun networkErrorKeepsOnlyItsType() {
        signIn()
        log.setLevel(NetworkLogLevel.Extended)
        val failing = Interceptor { throw SocketTimeoutException("timeout to $API_KEY") }
        assertThrows(IOException::class.java) {
            get(dataClient(failing), "hrv-service/hrv/2026-12-01")
        }
        val entry = log.entries.value.single()
        assertEquals(null, entry.status)
        assertEquals("SocketTimeoutException", entry.detail)
        assertEquals(NetworkLogEntry.Outcome.Error, entry.outcome)
        assertNoSecret()
    }

    @Test
    fun binaryAnswersAreNotKept() {
        signIn()
        log.setLevel(NetworkLogLevel.Extended)
        get(
            dataClient(transport(mutableListOf(), 200, "FIT", "application/octet-stream")),
            "download-service/files/activity/1",
        )
        assertTrue(log.entries.value.single().body is Body.Binary)
    }

    @Test
    fun longBodiesAreCutAndTheCallerStillGetsAll() {
        signIn()
        log.setLevel(NetworkLogLevel.Extended)
        val long = "{\"a\":\"" + "x".repeat(NetworkLog.MAX_BODY_CHARS * 2) + "\"}"
        val client = dataClient(transport(mutableListOf(), 200, long))
        val read = client.newCall(
            Request.Builder().url(GarminEndpoints.BASE_URL + "x").build(),
        ).execute().use { it.body.string() }

        assertEquals(long, read)
        val body = log.entries.value.single().body as Body.Text
        assertTrue(body.truncated)
        assertEquals(NetworkLog.MAX_BODY_CHARS, body.value.length)
    }

    @Test
    fun aCharacterCutAtTheReadLimitKeepsTheAnswerText() {
        signIn()
        log.setLevel(NetworkLogLevel.Extended)
        // 1 + 2 bytes per "ą": the 64 KiB read ends in the middle of one.
        val answer = "a" + "ą".repeat(40_000)
        get(dataClient(transport(mutableListOf(), 200, answer, "application/json")), "x")

        val body = log.entries.value.single().body as Body.Text
        assertTrue(body.truncated)
        assertTrue(body.value.startsWith("aąą"))
        assertFalse(body.value.contains('\uFFFD'))
    }

    private companion object {
        const val API_KEY = "synthetic-api-key-0123456789abcdef"
        const val TOKEN = "synthetictokenabcdefghijklmnop"
    }
}
