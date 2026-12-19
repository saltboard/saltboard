// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The Settings privacy paragraph (`settings_privacy_text`) names, in every shipped language, the
 * third parties the app reaches on its own and what they see: OpenFreeMap for the map tiles and
 * GitHub for the daily required-update file (`PRIVACY.md`, `privacy/hosts.txt`).
 */
class PrivacyTextTest {
    private val res: File = listOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.isDirectory }

    /** `settings_privacy_text` by resource folder (`values`, `values-de`, …). */
    private val texts: Map<String, String> by lazy {
        res.listFiles { f -> f.isDirectory && f.name.startsWith("values") }.orEmpty()
            .mapNotNull { dir -> File(dir, "strings_legal.xml").takeIf { it.isFile } }
            .associate { file ->
                val list = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                    .documentElement.getElementsByTagName("string")
                val text = (0 until list.length).map { list.item(it) as Element }
                    .single { it.getAttribute("name") == "settings_privacy_text" }
                    .textContent
                file.parentFile.name to text
            }
    }

    @Test
    fun everyShippedLanguageHasThePrivacyText() {
        val shipped = setOf(
            "values", "values-pl", "values-ar", "values-ru", "values-de", "values-es", "values-fr",
            "values-b+zh+Hans", "values-b+zh+Hant", "values-ja", "values-pt", "values-b+pt+PT",
            "values-in",
        )
        assertTrue("missing: ${shipped - texts.keys}", texts.keys.containsAll(shipped))
    }

    @Test
    fun privacyTextNamesTheMapTilesAndTheDailyGitHubRequest() {
        texts.forEach { (folder, text) ->
            assertTrue("$folder: OpenFreeMap", "OpenFreeMap" in text)
            assertTrue("$folder: GitHub", "GitHub" in text)
            // OpenFreeMap and GitHub both see the IP address.
            assertTrue("$folder: IP address", Regex("\\bIP\\b").findAll(text).count() >= 2)
        }
    }
}
