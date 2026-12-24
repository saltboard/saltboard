// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fixed list of hosts (`privacy/hosts.txt`) and its one exception, the own Garmin profile
 * picture (ADR 0022), checked on the main sources:
 *
 * - HTTP clients are built in [CLIENTS] only. The Garmin, map and update clients each reach one
 *   named host or its fixed addresses; the picture's client alone has none;
 * - the picture's client, its addresses and what loads them are used in `data/picture` and wired in
 *   [CONTAINER], nowhere else, and an address is made in `data/picture` only;
 * - the picture is drawn by the two composables of [DRAWS] in the screens of [SHOWN], so it cannot
 *   get into a shared image or a notification.
 */
class OpenHostRulesTest {
    private val root: File = listOf(File("src/main/kotlin"), File("app/src/main/kotlin"))
        .first { it.isDirectory }
        .resolve("io/github/saltboard")

    /** The code of each file by its path, without comments. */
    private val sources: Map<String, String> by lazy {
        root.walkTopDown().filter { it.extension == "kt" }.associate { file ->
            val code = file.readLines()
                .filterNot { line -> line.trim().let { it.startsWith("*") || it.startsWith("/") } }
            file.relativeTo(root).invariantSeparatorsPath to code.joinToString("\n")
        }
    }

    private fun filesWith(pattern: Regex): Set<String> =
        sources.filterValues { pattern.containsMatchIn(it) }.keys

    @Test
    fun httpClientsAreBuiltInOnePlaceEach() = assertEquals(CLIENTS, filesWith(BUILDS_A_CLIENT))

    @Test
    fun onlyThePictureLoadsFromAnOpenHost() {
        val outside = filesWith(OPEN_HOST).filterNot { it.startsWith(PACKAGE) }.toSet()
        assertEquals(setOf(CONTAINER), outside)
        val makesAddresses = filesWith(Regex("""\bPictureAddress\b"""))
        assertTrue("$makesAddresses", makesAddresses.all { it.startsWith(PACKAGE) })
        // And the exception knows no key, token or shared client.
        val foreign =
            filesWith(Regex("""\b(HttpClients|TokenManager|CredentialStore|NetworkLog)\b"""))
        assertFalse(foreign.any { it.startsWith(PACKAGE) })
    }

    @Test
    fun thePictureIsShownInTheAppOnly() {
        assertEquals(setOf(ROOT, DRAWS, TABS), filesWith(Regex("""\bLocalProfilePicture\b""")))
        assertEquals(SHOWN + DRAWS, filesWith(Regex("""\bPersonPicture\(""")))
        assertEquals(
            setOf(ROOT, CONTAINER, SETTINGS, SETTINGS_MODEL),
            filesWith(Regex("""\bprofilePicture\b""")),
        )
    }

    /** The exception is named where the hosts are, but is no entry that would allow its host. */
    @Test
    fun theHostListNamesTheException() {
        val list = listOf(File("../../privacy/hosts.txt"), File("../privacy/hosts.txt"))
            .first { it.isFile }.readLines()
        val (notes, hosts) = list.filter { it.isNotBlank() }.partition { it.startsWith("#") }
        assertEquals(4, hosts.size)
        assertFalse(hosts.any { "amazon" in it })
        assertTrue(notes.any { "s3.amazonaws.com" in it } && notes.any { "ADR 0022" in it })
    }

    private companion object {
        const val PACKAGE = "data/picture/"
        const val CONTAINER = "di/AppContainer.kt"
        const val ROOT = "navigation/SaltboardRoot.kt"
        const val TABS = "navigation/TabIcon.kt"
        const val DRAWS = "core/ui/components/PersonPicture.kt"
        const val SETTINGS = "feature/settings/SettingsScreen.kt"
        const val SETTINGS_MODEL = "feature/settings/SettingsViewModel.kt"
        val SHOWN = setOf("feature/me/MeScreen.kt", "feature/settings/AccountGroup.kt")

        val CLIENTS = setOf(
            "data/network/HttpClients.kt",
            "data/update/UpdateHttp.kt",
            "data/picture/PictureHttp.kt",
        )
        val BUILDS_A_CLIENT = Regex(
            """\bOkHttpClient(\.Builder)?\(|\bopenConnection\(|\bopenStream\(|""" +
                """\bHttpURLConnection\b|\bDownloadManager\b|\bWebView\b|\bHttpClient\.new""",
        )
        val OPEN_HOST = Regex("""\bPictureHttp\b|\bPictureSource\b|\bProfilePictureStore\b""")
    }
}
