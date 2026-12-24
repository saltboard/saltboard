// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import io.github.saltboard.data.network.HttpClients
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.CookieJar
import okhttp3.Dns
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PictureHttp] against a real HTTPS server on this machine ([PictureServer]): what a request says,
 * where redirects and names may lead, and what of an answer is taken.
 */
class PictureHttpTest {
    private val servers = mutableListOf<PictureServer>()

    @After
    fun closeServers() = servers.forEach { it.close() }

    private fun server(answer: (List<String>, OutputStream) -> Unit) =
        PictureServer(answer).also { servers += it }

    /** A server that answers each path with a whole response. */
    private fun pages(vararg pages: Pair<String, ByteArray>) = server { request, out ->
        out.write(pages.toMap()[request.first().split(' ')[1]] ?: response("404 Not Found"))
    }

    private fun response(status: String, vararg headers: String, body: ByteArray = ByteArray(0)) = (
        listOf("HTTP/1.1 $status", "Content-Length: ${body.size}", "Connection: close") +
            headers
        ).joinToString("\r\n", postfix = "\r\n\r\n").toByteArray() + body

    private fun moved(to: String, vararg headers: String) =
        response("302 Found", "Location: $to", *headers)

    private fun load(
        server: PictureServer,
        address: String = "https://pictures.example/a.png",
        dns: Dns = PUBLIC,
        proxies: ProxySelector? = null,
    ): PictureAnswer = runBlocking {
        val http = PictureHttp(server.client(dns), proxies = { proxies })
        http.load(checkNotNull(PictureAddress.parse(address)))
    }

    private fun PictureAnswer.bytes(): ByteArray = (this as PictureAnswer.File).bytes

    @Test
    fun aPictureIsLoadedFromAnyHost() {
        val server = pages("/a.png?v=2" to response("200 OK", body = FILE))
        assertArrayEquals(FILE, load(server, "https://pictures.example/a.png?v=2").bytes())
        assertEquals(443, server.connectedTo.single().port)
    }

    /** The whole request: nothing of the account, the app or the phone. */
    @Test
    fun theRequestSaysNothingAboutThePerson() {
        val server = pages("/a.png" to response("200 OK", body = FILE))
        load(server)
        val lines = server.requests.single()
        assertEquals("GET /a.png HTTP/1.1", lines.first())
        val headers = lines.drop(1).associate {
            it.substringBefore(": ").lowercase() to it.substringAfter(": ")
        }
        assertEquals(
            setOf("host", "connection", "accept", "accept-encoding", "user-agent"),
            headers.keys,
        )
        val agent = headers.getValue("user-agent")
        assertTrue(agent, Regex("okhttp/[0-9.]+").matches(agent))
    }

    @Test
    fun theClientSharesNothingWithTheOthers() {
        val client = PictureHttp.client()
        val garmin = HttpClients.base("Saltboard-Test", debugLogging = false)
        assertTrue(client.interceptors.isEmpty() && client.networkInterceptors.isEmpty())
        assertEquals(CookieJar.NO_COOKIES, client.cookieJar)
        assertNull(client.cache)
        assertFalse(client.followRedirects || client.followSslRedirects)
        assertTrue(client.connectionSpecs.all { it.isTls })
        assertFalse(client.connectionPool === garmin.connectionPool)
        assertFalse(client.dispatcher === garmin.dispatcher)
    }

    // ---------------------------------------------------------------- redirects

    @Test
    fun aRedirectToAnotherHttpsHostIsFollowedWithoutCookies() {
        val server = pages(
            "/a.png" to moved("https://moved.example/b.png", "Set-Cookie: id=1; Domain=example"),
            "/b.png" to response("200 OK", body = FILE),
        )
        assertArrayEquals(FILE, load(server).bytes())
        val second = server.requests[1].map { it.lowercase() }
        assertTrue("$second", "host: moved.example" in second)
        assertTrue(second.none { it.startsWith("cookie") || it.startsWith("referer") })
    }

    @Test
    fun aRedirectToWhereTheAppMustNotGoIsRefused() {
        listOf(
            "http://pictures.example/b.png",
            "https://127.0.0.1/b.png",
            "https://[::1]/b.png",
            "https://192.168.1.1/b.png",
            "https://localhost/b.png",
            "https://pictures.example:8443/b.png",
            "https://user:password@pictures.example/b.png",
        ).forEach { target ->
            val server = pages(
                "/a.png" to moved(target),
                "/b.png" to response("200 OK", body = FILE),
            )
            assertEquals(target, PictureAnswer.Refused, load(server))
            assertEquals(target, 1, server.connectedTo.size)
        }
    }

    @Test
    fun aRedirectToANameInTheLocalNetworkIsRefused() {
        val server = pages(
            "/a.png" to moved("https://home.example/b.png"),
            "/b.png" to response("200 OK", body = FILE),
        )
        val dns = Dns { host ->
            listOf(InetAddress.getByName(if (host == "home.example") "192.168.0.2" else "1.1.1.1"))
        }
        assertEquals(PictureAnswer.Refused, load(server, dns = dns))
        assertEquals(1, server.connectedTo.size)
    }

    @Test
    fun redirectsEndAfterThree() {
        fun hops(count: Int) = pages(
            *(0 until count).map { "/$it" to moved("/${it + 1}") }.toTypedArray(),
            "/$count" to response("200 OK", body = FILE),
        )
        assertArrayEquals(FILE, load(hops(3), "https://pictures.example/0").bytes())
        val server = hops(4)
        assertEquals(PictureAnswer.Refused, load(server, "https://pictures.example/0"))
        assertEquals(4, server.requests.size)
        assertEquals(PictureAnswer.Refused, load(pages("/a.png" to response("302 Found"))))
    }

    // ---------------------------------------------------------------- names

    @Test
    fun aNameThatLeadsIntoTheLocalNetworkIsNotConnectedTo() {
        listOf("127.0.0.1", "10.0.0.1", "169.254.169.254", "::1", "fd00::1").forEach { local ->
            val server = pages("/a.png" to response("200 OK", body = FILE))
            val answer = load(server, dns = { listOf(InetAddress.getByName(local)) })
            assertEquals(local, PictureAnswer.Refused, answer)
            assertTrue(local, server.connectedTo.isEmpty())
        }
    }

    /** DNS rebinding: a name that is public when first asked and local afterwards. */
    @Test
    fun theAddressThatWasCheckedIsTheOneConnectedTo() {
        var asked = 0
        val server = pages("/a.png" to moved("/b.png"), "/b.png" to response("200 OK", body = FILE))
        val dns = Dns { listOf(InetAddress.getByName(if (asked++ == 0) "1.1.1.1" else "10.0.0.1")) }
        assertEquals(PictureAnswer.Refused, load(server, dns = dns))
        assertEquals(listOf("1.1.1.1"), server.connectedTo.map { it.address.hostAddress })
        assertEquals(2, asked)
    }

    // ---------------------------------------------------------------- answers

    @Test
    fun aFileOverTheLimitIsRefusedWhateverLengthIsClaimed() {
        val most = PictureHttp.MAX_BYTES.toInt()
        val exact = pages("/a.png" to response("200 OK", body = ByteArray(most)))
        assertEquals(most, load(exact).bytes().size)
        val claimed = server { _, out ->
            out.write("HTTP/1.1 200 OK\r\nContent-Length: ${most + 1}\r\n\r\n".toByteArray())
        }
        assertEquals(PictureAnswer.Refused, load(claimed))
        // Without a length, and without an end.
        val endless = server { _, out ->
            out.write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n".toByteArray())
            val block = ByteArray(64 * 1024)
            while (true) out.write(block)
        }
        assertEquals(PictureAnswer.Refused, load(endless))
    }

    @Test
    fun aNoIsToldFromAFaultThatMayPass() {
        listOf("403 Forbidden", "404 Not Found", "410 Gone", "204 No Content").forEach {
            assertEquals(it, PictureAnswer.Refused, load(pages("/a.png" to response(it))))
        }
        listOf("429 Too Many Requests", "500 Error", "503 Unavailable").forEach {
            assertEquals(it, PictureAnswer.Unreachable, load(pages("/a.png" to response(it))))
        }
    }

    @Test
    fun offlineAndABrokenAnswerAreUnreachable() {
        val server = pages("/a.png" to response("200 OK", body = FILE))
        val offline = load(server, dns = { throw UnknownHostException(it) })
        assertEquals(PictureAnswer.Unreachable, offline)
        val cut = server { _, out ->
            out.write("HTTP/1.1 200 OK\r\nContent-Length: 100\r\n\r\nshort".toByteArray())
        }
        assertEquals(PictureAnswer.Unreachable, load(cut))
    }

    @Test
    fun everythingTogetherEndsInTime() {
        val hold = CountDownLatch(1)
        val server = server { _, _ -> hold.await(1, TimeUnit.MINUTES) }
        val http = PictureHttp(server.client(PUBLIC), proxies = { null }, totalMillis = 500)
        val address = checkNotNull(PictureAddress.parse("https://pictures.example/a.png"))
        val started = System.nanoTime()
        assertEquals(PictureAnswer.Unreachable, runBlocking { http.load(address) })
        assertTrue(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - started) < 30)
        hold.countDown()
    }

    @Test
    fun cancellingEndsTheRequest() = runBlocking {
        val asked = CountDownLatch(1)
        val hungUp = CountDownLatch(1)
        val server = server { _, out ->
            asked.countDown()
            out.write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\n".toByteArray())
            while (runCatching { out.write(1) }.isSuccess) {
                out.flush()
                Thread.sleep(5)
            }
            hungUp.countDown()
        }
        val http = PictureHttp(server.client(PUBLIC), proxies = { null })
        val address = checkNotNull(PictureAddress.parse("https://pictures.example/a.png"))
        val load = async(Dispatchers.IO) { http.load(address) }
        assertTrue(asked.await(20, TimeUnit.SECONDS))
        load.cancelAndJoin()
        assertTrue("the connection stays open", hungUp.await(20, TimeUnit.SECONDS))
    }

    @Test
    fun behindAProxyNothingIsLoaded() {
        val server = pages("/a.png" to response("200 OK", body = FILE))
        val proxied = selector(Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("p", 1)))
        assertEquals(PictureAnswer.Unreachable, load(server, proxies = proxied))
        assertTrue(server.connectedTo.isEmpty())
        assertArrayEquals(FILE, load(server, proxies = selector(Proxy.NO_PROXY)).bytes())
    }

    /** Android sets another selector when the phone joins a network with a proxy script. */
    @Test
    fun aProxyThatComesLaterCountsToo() {
        val server = pages("/a.png" to response("200 OK", body = FILE))
        val address = checkNotNull(PictureAddress.parse("https://pictures.example/a.png"))
        val before = ProxySelector.getDefault()
        try {
            ProxySelector.setDefault(selector(Proxy.NO_PROXY))
            val http = PictureHttp(server.client(PUBLIC))
            assertArrayEquals(FILE, runBlocking { http.load(address) }.bytes())
            val proxy = Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("p", 1))
            ProxySelector.setDefault(selector(proxy))
            assertEquals(PictureAnswer.Unreachable, runBlocking { http.load(address) })
            assertEquals(1, server.connectedTo.size)
        } finally {
            ProxySelector.setDefault(before)
        }
    }

    @Test
    fun aSelectorThatCannotTellLoadsNothing() {
        val server = pages("/a.png" to response("200 OK", body = FILE))
        val failing = object : ProxySelector() {
            override fun select(uri: URI) = throw IllegalArgumentException("$uri")

            override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
        }
        assertEquals(PictureAnswer.Unreachable, load(server, proxies = failing))
        assertTrue(server.connectedTo.isEmpty())
    }

    private fun selector(proxy: Proxy) = object : ProxySelector() {
        override fun select(uri: URI) = listOf(proxy)

        override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
    }

    private companion object {
        /** Not looked at here: whether a file is a picture is the decoder's question. */
        val FILE = "a synthetic file".toByteArray()

        val PUBLIC = Dns { listOf(InetAddress.getByName("1.1.1.1")) }
    }
}
