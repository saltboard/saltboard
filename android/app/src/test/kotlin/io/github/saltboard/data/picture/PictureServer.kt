// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import java.io.File
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.nio.file.Files
import java.security.KeyStore
import java.util.Collections
import java.util.concurrent.TimeUnit
import javax.net.SocketFactory
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.concurrent.thread
import okhttp3.Dns
import okhttp3.OkHttpClient

/**
 * An HTTPS server on this machine that stands in for the whole internet: [client] is the app's own
 * picture client, whose every connection ends here whatever address and port 443 it is meant for.
 * So the names, the addresses they resolve to ([dns]) and every check stay as in the app. It speaks
 * for the hosts of [HOSTS] with a certificate made for this test.
 *
 * @param answer writes the whole response to a request, given as its lines.
 */
internal class PictureServer(private val answer: (List<String>, OutputStream) -> Unit) :
    AutoCloseable {
    /** The lines of each request, in order: the request line, then the headers. */
    val requests: MutableList<List<String>> = Collections.synchronizedList(mutableListOf())

    /** The addresses the app connected to. */
    val connectedTo: MutableList<InetSocketAddress> = Collections.synchronizedList(mutableListOf())

    private val context = SSLContext.getInstance("TLS")
    private val trust: X509TrustManager
    private val socket: SSLServerSocket

    init {
        val keys = KEYS
        val keyManagers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        keyManagers.init(keys, PASSWORD.toCharArray())
        val trustManagers =
            TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        trustManagers.init(keys)
        trust = trustManagers.trustManagers.filterIsInstance<X509TrustManager>().single()
        context.init(keyManagers.keyManagers, arrayOf(trust), null)
        socket = context.serverSocketFactory
            .createServerSocket(0, 0, InetAddress.getLoopbackAddress()) as SSLServerSocket
        thread(isDaemon = true) { serve() }
    }

    private fun serve() {
        while (!socket.isClosed) {
            // accept() fails once the test closes the socket, which ends the loop.
            val connection = runCatching { socket.accept() }.getOrNull() ?: break
            thread(isDaemon = true) {
                // The app hangs up in the middle of what it does not want.
                val _ = runCatching {
                    connection.use {
                        val lines = it.getInputStream().bufferedReader().let { reader ->
                            generateSequence { reader.readLine()?.takeIf(String::isNotEmpty) }
                                .toList()
                        }
                        requests += lines
                        answer(lines, it.getOutputStream())
                        it.getOutputStream().flush()
                    }
                }
            }
        }
    }

    /** The app's client with [dns] as the phone's, this server's certificate and its address. */
    fun client(dns: Dns): OkHttpClient = PictureHttp.client(dns).newBuilder()
        .sslSocketFactory(context.socketFactory, trust)
        .socketFactory(HereFactory())
        .build()

    override fun close() = socket.close()

    private inner class HereFactory : SocketFactory() {
        override fun createSocket(): Socket = object : Socket() {
            override fun connect(endpoint: SocketAddress, timeout: Int) {
                connectedTo += endpoint as InetSocketAddress
                super.connect(socket.localSocketAddress, timeout)
            }
        }

        override fun createSocket(host: String, port: Int) = unused()

        override fun createSocket(host: String, port: Int, from: InetAddress, fromPort: Int) =
            unused()

        override fun createSocket(host: InetAddress, port: Int) = unused()

        override fun createSocket(to: InetAddress, port: Int, from: InetAddress, fromPort: Int) =
            unused()

        private fun unused(): Socket = error("OkHttp connects its sockets itself")
    }

    companion object {
        val HOSTS = listOf("pictures.example", "moved.example", "home.example")

        /** Protects nothing: the key exists for one test run. */
        private const val PASSWORD = "synthetic"

        /** A key and its self-signed certificate for [HOSTS], made by the JDK's own keytool. */
        private val KEYS: KeyStore by lazy {
            val dir = Files.createTempDirectory("picture-server").toFile()
            val file = File(dir, "keys.p12")
            val tool = File(System.getProperty("java.home"), "bin/keytool").path
            val process = ProcessBuilder(
                tool, "-genkeypair", "-alias", "server", "-keyalg", "EC", "-validity", "2",
                "-dname", "CN=${HOSTS.first()}",
                "-ext", "SAN=" + HOSTS.joinToString(",") { "dns:$it" },
                "-storetype", "PKCS12", "-keystore", file.path, "-storepass", PASSWORD,
            ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            check(process.waitFor(1, TimeUnit.MINUTES) && process.exitValue() == 0) { output }
            KeyStore.getInstance("PKCS12").apply {
                file.inputStream().use { load(it, PASSWORD.toCharArray()) }
                // Trusted as an authority of its own.
                setCertificateEntry("trusted", getCertificate("server"))
                dir.deleteRecursively()
            }
        }
    }
}
