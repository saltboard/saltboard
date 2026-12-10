// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.security

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The app declares an explicit network security config that blocks cleartext
 * and trusts only the system CAs, with no pins. Unit tests run in the app module directory, so the
 * sources are read directly.
 */
class NetworkSecurityConfigTest {
    private fun parse(file: File): Element {
        assertTrue("missing $file", file.isFile)
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        return factory.newDocumentBuilder().parse(file).documentElement
    }

    private fun Element.children(tag: String): List<Element> {
        val nodes = getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    @Test
    fun manifestPointsToTheConfigAndNeverAllowsCleartext() {
        val manifest = parse(File("src/main/AndroidManifest.xml"))
        val application = manifest.children("application").single()
        assertEquals(
            "@xml/network_security_config",
            application.getAttributeNS(ANDROID_NS, "networkSecurityConfig"),
        )
        assertFalse(application.getAttributeNS(ANDROID_NS, "usesCleartextTraffic") == "true")
    }

    @Test
    fun configBlocksCleartextAndTrustsOnlySystemCas() {
        // Every source set (main, debug, …) that ships its own copy must follow the same rules.
        val configs = File("src").listFiles().orEmpty()
            .map { File(it, "res/xml/network_security_config.xml") }
            .filter { it.isFile }
        assertTrue("no network_security_config.xml", configs.isNotEmpty())
        configs.forEach { file ->
            val config = parse(file)
            val base = config.children("base-config").single()
            assertEquals("$file", "false", base.getAttribute("cleartextTrafficPermitted"))
            config.children("domain-config").forEach {
                assertFalse("$file", it.getAttribute("cleartextTrafficPermitted") == "true")
            }
            val sources = config.children("certificates").map { it.getAttribute("src") }
            assertEquals("$file trusts only system CAs", listOf("system"), sources.distinct())
            assertTrue("$file: no debug overrides", config.children("debug-overrides").isEmpty())
            assertTrue("$file: no certificate pins", config.children("pin-set").isEmpty())
        }
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
