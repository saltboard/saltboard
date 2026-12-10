// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** `app-versions.json` (ADR 0011): valid files, and every malformed one gives null (no block). */
class AppVersionsParserTest {
    private fun file(android: String) = """{ "android": $android }"""

    private val github = """"channels": { "github": "$GITHUB" }"""

    @Test
    fun readsAFullEntry() {
        val policy = AppVersionsParser.parse(
            file(
                """{ "minimum": "0.1.0", "recommended": "0.2.0",
                  "message": " Fixes sync. ", $github }""",
            ),
        )
        val expected = VersionPolicy(
            minimum = SemVer(0, 1, 0),
            recommended = SemVer(0, 2, 0),
            message = "Fixes sync.",
            channels = mapOf("github" to GITHUB),
        )
        assertEquals(expected, policy)
    }

    @Test
    fun theRepositoryFileIsValid() {
        val text = listOf(File("../../app-versions.json"), File("../app-versions.json"))
            .first { it.isFile }
            .readText()
        val policy = requireNotNull(AppVersionsParser.parse(text))
        assertEquals(GITHUB, policy.channels["github"])
        assertTrue(policy.recommended >= policy.minimum)
    }

    @Test
    fun optionalFieldsHaveDefaults() {
        val policy = AppVersionsParser.parse(file("""{ "minimum": "1.0.0", "message": null }"""))!!
        assertEquals(SemVer(1, 0, 0), policy.recommended)
        assertNull(policy.message)
        assertEquals(emptyMap<String, String>(), policy.channels)
    }

    @Test
    fun recommendedIsNeverBelowMinimum() {
        val text = file("""{ "minimum": "0.3.0", "recommended": "0.2.0" }""")
        val policy = requireNotNull(AppVersionsParser.parse(text))
        assertEquals(SemVer(0, 3, 0), policy.recommended)
    }

    @Test
    fun unknownFieldsAndOtherPlatformsAreIgnored() {
        val text = """{ "schema": 1, "ios": { "minimum": "x" },
            "android": { "minimum": "0.1.0", "future": [1, 2], $github } }"""
        assertEquals(SemVer(0, 1, 0), AppVersionsParser.parse(text)?.minimum)
    }

    @Test
    fun longMessagesAreCutAndBlankOnesDropped() {
        val long = "a".repeat(AppVersionsParser.MAX_MESSAGE_LENGTH + 50)
        val cut = AppVersionsParser.parse(file("""{ "minimum": "0.1.0", "message": "$long" }"""))
        assertEquals(AppVersionsParser.MAX_MESSAGE_LENGTH, cut?.message?.length)
        val blank = AppVersionsParser.parse(file("""{ "minimum": "0.1.0", "message": "  " }"""))
        assertNull(blank?.message)
    }

    @Test
    fun channelUrlsMustBeHttpsOnKnownHosts() {
        val policy = AppVersionsParser.parse(
            file(
                """{ "minimum": "0.1.0", "channels": {
                  "github": "$GITHUB",
                  "play": "https://play.google.com/store/apps/details?id=io.github.saltboard",
                  "fdroid": "http://f-droid.org/packages/io.github.saltboard",
                  "evil": "https://example.com/saltboard.apk",
                  "port": "https://github.com:8443/x",
                  "user": "https://user@github.com/x",
                  "number": 5 } }""",
            ),
        )!!
        assertEquals(setOf("github", "play"), policy.channels.keys)
        assertTrue(AppVersionsParser.isAllowedChannelUrl("https://f-droid.org/packages/x"))
        assertFalse(AppVersionsParser.isAllowedChannelUrl("not a url"))
        assertFalse(AppVersionsParser.isAllowedChannelUrl("javascript:alert(1)"))
    }

    @Test
    fun malformedFilesGiveNull() {
        listOf(
            "",
            "not json",
            "<html>404</html>",
            "[]",
            "null",
            "{}",
            """{ "android": "0.1.0" }""",
            file("{}"),
            file("""{ "minimum": null }"""),
            file("""{ "minimum": 1 }"""),
            file("""{ "minimum": "1.0" }"""),
            file("""{ "minimum": "0.1.0", "recommended": "soon" }"""),
            file("""{ "minimum": "0.1.0", "recommended": 2 }"""),
            file("""{ "minimum": "0.1.0", "message": 3 }"""),
            file("""{ "minimum": "0.1.0", "message": {} }"""),
            file("""{ "minimum": "0.1.0", "channels": [] }"""),
            file("""{ "minimum": "0.1.0", "channels": "github" }"""),
            """{ "android": { "minimum": "0.1.0" """,
            file("""{ "minimum": "0.1.0", "message": "${"x".repeat(70_000)}" }"""),
        ).forEach { assertNull(it.take(60), AppVersionsParser.parse(it)) }
    }

    private companion object {
        const val GITHUB = "https://github.com/saltboard/saltboard/releases/latest"
    }
}
