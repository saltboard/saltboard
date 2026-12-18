// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.network

import io.github.saltboard.data.auth.HttpTokenExchanger
import io.github.saltboard.data.error.GarminException
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The Garmin clients talk to one host only: a request to another host fails before it leaves the
 * app, a redirect is handed back instead of followed, and the bearer token goes only to that host.
 * Redirects run against two local sockets (no network); the rest against a fake transport (an
 * interceptor that answers instead of the network).
 */
class HttpClientsTest {
    private val servers = mutableListOf<ServerSocket>()

    @After
    fun closeServers() {
        servers.forEach { it.close() }
    }

    /**
     * A one-response HTTP server on the loopback address: answers every connection with
     * [response] and counts the connections in [connections].
     */
    private fun server(connections: AtomicInteger, response: (port: Int) -> String): Int {
        val socket = ServerSocket(0, 0, InetAddress.getLoopbackAddress())
        servers += socket
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                // accept() fails once the test closes the socket, which ends the loop.
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                connections.incrementAndGet()
                client.use {
                    val reader = it.getInputStream().bufferedReader()
                    do {
                        val line = reader.readLine()
                    } while (!line.isNullOrEmpty())
                    it.getOutputStream().write(response(socket.localPort).toByteArray())
                    it.getOutputStream().flush()
                }
            }
        }
        return socket.localPort
    }

    /** A server that redirects to [target] and the number of connections it received. */
    private fun redirectingServer(target: String): Int = server(AtomicInteger()) {
        "HTTP/1.1 302 Found\r\nLocation: $target\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
    }

    private fun okServer(connections: AtomicInteger): Int = server(connections) {
        "HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok"
    }

    /** The base client allowed only [LOOPBACK]; another name for this machine is a foreign host. */
    private fun loopbackClient(): OkHttpClient =
        HttpClients.base(userAgent = "Saltboard-Test", debugLogging = false, host = LOOPBACK)

    @Test
    fun crossHostRedirectIsReturnedNotFollowed() {
        val foreignHits = AtomicInteger()
        val foreignPort = okServer(foreignHits)
        val port = redirectingServer("http://$FOREIGN_LOOPBACK:$foreignPort/next")

        val request = Request.Builder().url("http://$LOOPBACK:$port/start").build()
        loopbackClient().newCall(request).execute().use { response ->
            assertEquals(302, response.code)
            assertNull(response.priorResponse)
        }
        assertEquals(0, foreignHits.get())
    }

    @Test
    fun tokenExchangeDoesNotFollowARedirect() {
        val foreignHits = AtomicInteger()
        val foreignPort = okServer(foreignHits)
        val port = redirectingServer("http://$FOREIGN_LOOPBACK:$foreignPort/token")
        val exchanger = HttpTokenExchanger(
            loopbackClient(),
            url = "http://$LOOPBACK:$port/personal-api-key/token",
        )

        val error = runBlocking {
            try {
                exchanger.exchange("synthetic-key")
                fail("Expected a GarminException")
                error("unreachable")
            } catch (e: GarminException) {
                e
            }
        }
        assertTrue(error is GarminException.Http)
        assertEquals(302, (error as GarminException.Http).code)
        assertEquals(0, foreignHits.get())
    }

    @Test
    fun requestToAnotherHostFailsBeforeTheTransport() {
        val sent = mutableListOf<Request>()
        val client = HttpClients.base(userAgent = "Saltboard-Test", debugLogging = false)
            .newBuilder()
            .addInterceptor(fakeTransport(sent))
            .build()

        val request = Request.Builder().url("https://example.org/leak").build()
        try {
            client.newCall(request).execute().close()
            fail("Expected an IOException")
        } catch (e: IOException) {
            assertTrue(e.message.orEmpty().contains(GarminEndpoints.HOST))
            assertFalse(e.message.orEmpty().contains("leak"))
        }
        assertTrue(sent.isEmpty())
    }

    @Test
    fun garminHostPassesTheGuard() {
        val sent = mutableListOf<Request>()
        val client = HttpClients.base(userAgent = "Saltboard-Test", debugLogging = false)
            .newBuilder()
            .addInterceptor(fakeTransport(sent))
            .build()

        client.newCall(Request.Builder().url("${GarminEndpoints.BASE_URL}x").build())
            .execute()
            .close()
        assertEquals(GarminEndpoints.HOST, sent.single().url.host)
    }

    @Test
    fun tokenExchangeToAnotherHostIsANetworkError() {
        val sent = mutableListOf<Request>()
        val client = HttpClients.base(userAgent = "Saltboard-Test", debugLogging = false)
            .newBuilder()
            .addInterceptor(fakeTransport(sent))
            .build()
        val exchanger = HttpTokenExchanger(client, url = "https://example.org/token")

        val error = runBlocking {
            try {
                exchanger.exchange("synthetic-key")
                fail("Expected a GarminException")
                error("unreachable")
            } catch (e: GarminException) {
                e
            }
        }
        assertTrue(error is GarminException.Network)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun bearerTokenGoesOnlyToTheGarminHost() {
        val sent = mutableListOf<Request>()
        val client = OkHttpClient.Builder()
            .addInterceptor(BearerTokenInterceptor(GarminEndpoints.HOST) { "synthetic-token" })
            .addInterceptor(fakeTransport(sent))
            .build()

        client.newCall(Request.Builder().url("${GarminEndpoints.BASE_URL}x").build())
            .execute()
            .close()
        client.newCall(Request.Builder().url("https://example.org/x").build()).execute().close()

        assertEquals("Bearer synthetic-token", sent[0].header("Authorization"))
        assertNull(sent[1].header("Authorization"))
    }

    @Test
    fun noTokenMeansNoHeader() {
        val sent = mutableListOf<Request>()
        val client = OkHttpClient.Builder()
            .addInterceptor(BearerTokenInterceptor(GarminEndpoints.HOST) { null })
            .addInterceptor(fakeTransport(sent))
            .build()

        client.newCall(Request.Builder().url("${GarminEndpoints.BASE_URL}x").build())
            .execute()
            .close()
        assertNull(sent.single().header("Authorization"))
    }

    @Test
    fun mapClientReachesOpenFreeMapWithTheAppUserAgent() {
        val sent = mutableListOf<Request>()
        val client = HttpClients.map(userAgent = "Saltboard-Android/1.2.3")
            .newBuilder()
            .addInterceptor(fakeTransport(sent))
            .build()

        // What the OpenFreeMap styles load: style, TileJSON, sprites, glyphs, relief tiles.
        val paths = listOf(
            "styles/liberty",
            "planet",
            "sprites/ofm_f384/ofm@2x.json",
            "fonts/Noto%20Sans%20Regular/0-255.pbf",
            "natural_earth/ne2sr/3/4/2.png",
        )
        // MapLibre's own User-Agent names the app package, Android version and CPU type.
        val mapLibreAgent = "io.github.saltboard/1.2.3 (42) MapLibreNative/13.8.0 Android/35"
        for (path in paths) {
            val request = Request.Builder().url("https://${HttpClients.MAP_HOST}/$path")
                .header("User-Agent", mapLibreAgent)
                .build()
            client.newCall(request).execute().close()
        }

        assertEquals(5, sent.size)
        sent.forEach {
            assertEquals(HttpClients.MAP_HOST, it.url.host)
            assertEquals(listOf("Saltboard-Android/1.2.3"), it.headers("User-Agent"))
        }
    }

    @Test
    fun mapClientRefusesEveryOtherHostBeforeTheTransport() {
        val sent = mutableListOf<Request>()
        val client = HttpClients.map(userAgent = "Saltboard-Android/1.2.3")
            .newBuilder()
            .addInterceptor(fakeTransport(sent))
            .build()
        val blocked = listOf(
            "https://api.maptiler.com/tiles/v3/tiles.json",
            "https://demotiles.maplibre.org/font/a/0-255.pbf",
            "https://maputnik.github.io/osm-liberty/sprites/osm-liberty.json",
            "https://tiles.openfreemap.org.example.com/planet",
            "https://xtiles.openfreemap.org/planet",
            "https://a.tiles.openfreemap.org/planet",
            "https://openfreemap.org/",
            "https://${GarminEndpoints.HOST}/x",
        )
        for (url in blocked) {
            try {
                client.newCall(Request.Builder().url(url).build()).execute().close()
                fail("Expected an IOException for $url")
            } catch (e: IOException) {
                assertTrue(e.message.orEmpty().contains(HttpClients.MAP_HOST))
            }
        }
        assertTrue(sent.isEmpty())
    }

    @Test
    fun mapClientRunsAsManyRequestsAtOnceAsMapLibre() {
        val client = HttpClients.map(userAgent = "Saltboard-Android/1.2.3")
        assertEquals(HttpClients.MAP_REQUESTS_PER_HOST, client.dispatcher.maxRequestsPerHost)
        assertEquals(20, HttpClients.MAP_REQUESTS_PER_HOST)
    }

    @Test
    fun mapClientDoesNotFollowARedirect() {
        val foreignHits = AtomicInteger()
        val foreignPort = okServer(foreignHits)
        val port = redirectingServer("http://$FOREIGN_LOOPBACK:$foreignPort/tile.pbf")

        val client = HttpClients.map(userAgent = "Saltboard-Test", host = LOOPBACK)
        val request = Request.Builder().url("http://$LOOPBACK:$port/planet").build()
        client.newCall(request).execute().use { response ->
            assertEquals(302, response.code)
            assertNull(response.priorResponse)
        }
        assertEquals(0, foreignHits.get())
    }

    @Test
    fun theMapHostIsTheOneListedForMaps() {
        val hosts = listOf(File("../../privacy/hosts.txt"), File("../privacy/hosts.txt"))
            .first { it.isFile }
            .readLines()
            .filterNot { it.isBlank() || it.startsWith("#") }
        assertTrue(HttpClients.MAP_HOST in hosts)
    }

    /** Records each request in [sent] and answers it with an empty 200. */
    private fun fakeTransport(sent: MutableList<Request>) = Interceptor { chain ->
        sent += chain.request()
        Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body("".toResponseBody())
            .build()
    }

    private companion object {
        /** The allowed host in the redirect tests. */
        const val LOOPBACK = "127.0.0.1"

        /** The same machine under another host name: a foreign host for the guard. */
        const val FOREIGN_LOOPBACK = "localhost"
    }
}
