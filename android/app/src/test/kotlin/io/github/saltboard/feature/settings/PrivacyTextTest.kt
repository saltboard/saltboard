// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * The privacy rows of Settings name, in every shipped language, the third parties the app reaches
 * and what they see, each in a text of its own: OpenFreeMap for the map tiles, GitHub for the
 * daily required-update file and the server of the profile picture (`PRIVACY.md`,
 * `privacy/hosts.txt`).
 */
class PrivacyTextTest {
    private val res: File = listOf(File("src/main/res"), File("app/src/main/res"))
        .first { it.isDirectory }

    /** The text of each row by resource folder (`values`, `values-de`, …). */
    private val privacy by lazy { strings("strings_legal.xml", "settings_privacy_text") }
    private val maps by lazy { strings("strings_legal.xml", "settings_maps_text") }
    private val github by lazy { strings("strings_legal.xml", "settings_github_text") }
    private val picture by lazy { strings("strings_legal.xml", "settings_picture_text") }

    /** The string [name] of [fileName] by resource folder. */
    private fun strings(fileName: String, name: String): Map<String, String> =
        res.listFiles { f -> f.isDirectory && f.name.startsWith("values") }.orEmpty()
            .mapNotNull { dir -> File(dir, fileName).takeIf { it.isFile } }
            .associate { file ->
                val list = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                    .documentElement.getElementsByTagName("string")
                val text = (0 until list.length).map { list.item(it) as Element }
                    .single { it.getAttribute("name") == name }
                    .textContent
                file.parentFile!!.name to text
            }

    @Test
    fun everyShippedLanguageHasThePrivacyTexts() {
        val shipped = setOf(
            "values", "values-pl", "values-ar", "values-ru", "values-de", "values-es", "values-fr",
            "values-b+zh+Hans", "values-b+zh+Hant", "values-ja", "values-pt", "values-b+pt+PT",
            "values-in", "values-it", "values-nl", "values-ko", "values-si",
            "values-ta",
        )
        listOf(privacy, maps, github, picture).forEach { assertEquals(shipped, it.keys) }
    }

    @Test
    fun eachServerIsNamedWithTheAddressItSees() {
        mapOf("OpenFreeMap" to maps, "GitHub" to github).forEach { (server, texts) ->
            texts.forEach { (folder, text) ->
                assertTrue("$folder: $server", server in text)
                assertTrue("$folder: IP address", IP.containsMatchIn(text))
            }
        }
    }

    /** What stays on the phone: no other party in this text, three statements and the scene art. */
    @Test
    fun thePrivacyTextIsAboutTheAppAlone() {
        privacy.forEach { (folder, text) ->
            assertTrue("$folder: Saltboard", "Saltboard" in text)
            val others = listOf("OpenFreeMap", "GitHub", "Garmin", "Amazon").filter { it in text }
            assertEquals(folder, emptyList<String>(), others)
            assertEquals("$folder: $text", SENTENCES, text.count { it == '.' || it == '。' })
        }
    }

    /** The own profile picture (ADR 0022): the text and the switch say whose server sees what. */
    @Test
    fun theProfilePictureNamesItsServerAndWhatItSees() {
        val hints = strings("strings.xml", "settings_profile_picture_hint")
        assertEquals(picture.keys, hints.keys)
        (picture.entries + hints.entries).forEach { (folder, text) ->
            assertTrue("$folder: Garmin names the server", "Garmin" in text)
            assertTrue("$folder: today's server", "Amazon" in text)
            assertTrue("$folder: IP address", IP.containsMatchIn(text))
        }
    }

    private companion object {
        val IP = Regex("\\bIP\\b")
        const val SENTENCES = 4
    }
}
