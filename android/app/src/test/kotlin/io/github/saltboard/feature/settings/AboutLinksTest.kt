// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings > About: the creator credit, the "Contact & feedback" link and the maintainer email. */
class AboutLinksTest {
    @Test
    fun contactIsAnHttpsLinkOnGitHub() {
        val uri = URI(AboutLinks.CONTACT_URL)
        assertEquals("https", uri.scheme)
        assertEquals("github.com", uri.host)
    }

    @Test
    fun contactIsNotAnEmailAddress() {
        assertTrue('@' !in AboutLinks.CONTACT_URL)
        assertTrue(!AboutLinks.CONTACT_URL.startsWith("mailto:"))
    }

    @Test
    fun contributorsIsTheGitHubContributorsPage() {
        assertTrue(
            AboutLinks.CONTRIBUTORS_URL.startsWith("https://github.com/saltboard/saltboard/"),
        )
        assertTrue(AboutLinks.CONTRIBUTORS_URL.endsWith("/graphs/contributors"))
    }

    @Test
    fun emailIsAPlainAddress() {
        assertTrue(Regex("^[^@\\s]+@[^@\\s]+\\.[a-z]+$").matches(AboutLinks.CONTACT_EMAIL))
    }

    @Test
    fun authorNameKeepsThePolishLetter() {
        assertEquals("Bartłomiej Krukowski", AboutLinks.AUTHOR_NAME)
    }
}
