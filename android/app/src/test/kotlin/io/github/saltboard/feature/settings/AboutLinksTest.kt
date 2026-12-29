// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import io.github.saltboard.core.ui.AppLocale
import java.io.File
import java.net.URI
import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Settings > About: the creator credit, the "Contact & feedback" link and the maintainer email;
 * Settings > Language: the report link to the translation-mistake form (English included);
 * Settings > Data and privacy: the "Full privacy policy" link.
 */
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
    fun privacyPolicyIsPrivacyMdOnTheMainBranchOnGitHub() {
        val uri = URI(AboutLinks.PRIVACY_POLICY_URL)
        assertEquals("https", uri.scheme)
        assertEquals("github.com", uri.host)
        assertEquals("/saltboard/saltboard/blob/main/PRIVACY.md", uri.path)
        assertEquals(null, uri.query)
    }

    @Test
    fun privacyPolicyFileIsInTheRepository() {
        // The link points at the root PRIVACY.md: the file must exist under that name.
        assertTrue(listOf(File("../../PRIVACY.md"), File("../PRIVACY.md")).any { it.isFile })
    }

    @Test
    fun emailLinkFillsInTheAddressAndTheSubjectOnly() {
        val url = AboutLinks.CONTACT_EMAIL_URL
        assertTrue(url, '+' !in url)
        assertEquals("mailto:$EMAIL?subject=Saltboard", URLDecoder.decode(url, "UTF-8"))
    }

    @Test
    fun privacyPolicyHasTheSameEmailLink() {
        val policy = listOf(File("../../PRIVACY.md"), File("../PRIVACY.md")).first { it.isFile }
        val link = "[$EMAIL](${AboutLinks.CONTACT_EMAIL_URL})"
        assertTrue(link, link in policy.readText())
    }

    @Test
    fun authorNameKeepsThePolishLetter() {
        assertEquals("Bartłomiej Krukowski", AboutLinks.AUTHOR_NAME)
    }

    @Test
    fun translationMistakeOpensTheIssueFormWithLanguageAndVersion() {
        assertEquals(
            "https://github.com/saltboard/saltboard/issues/new" +
                "?template=translation_mistake.yml&language=pl&version=0.1.0-beta.1%20%2857%29",
            AboutLinks.translationMistakeUrl("pl", "0.1.0-beta.1", 57),
        )
    }

    @Test
    fun englishOpensTheIssueFormWithEnglish() {
        assertEquals(
            "https://github.com/saltboard/saltboard/issues/new" +
                "?template=translation_mistake.yml&language=en&version=0.1.0-beta.1%20%2857%29",
            AboutLinks.translationMistakeUrl("en", "0.1.0-beta.1", 57),
        )
    }

    @Test
    fun translationMistakeCarriesOnlyTemplateLanguageAndVersion() {
        val uri = URI(AboutLinks.translationMistakeUrl("zh-Hant", "1.2.0-nightly.20261207", 120))
        assertEquals("https", uri.scheme)
        assertEquals("github.com", uri.host)
        assertEquals("/saltboard/saltboard/issues/new", uri.path)
        assertEquals(
            mapOf(
                "template" to "translation_mistake.yml",
                "language" to "zh-Hant",
                "version" to "1.2.0-nightly.20261207 (120)",
            ),
            query(uri),
        )
    }

    @Test
    fun translationMistakeEncodesTheVersion() {
        val url = AboutLinks.translationMistakeUrl("ar", "1.0.0+dev & co=1", 3)
        assertTrue(url, url.endsWith("&version=1.0.0%2Bdev%20%26%20co%3D1%20%283%29"))
        assertEquals("1.0.0+dev & co=1 (3)", query(URI(url))["version"])
    }

    @Test
    fun translationMistakeWorksForEveryShippedLanguage() {
        for (tag in AppLocale.SHIPPED) {
            val url = AboutLinks.translationMistakeUrl(tag, "1.0.0", 1)
            assertEquals(tag, query(URI(url))["language"])
        }
    }

    @Test
    fun translationMistakeRejectsAFullLocale() {
        // Region and extensions would tell GitHub the user's country: only shipped tags go in.
        for (tag in listOf("pl-PL", "zh-Hant-TW", "ar-EG-u-nu-arab", "da", "")) {
            assertThrows(IllegalArgumentException::class.java) {
                AboutLinks.translationMistakeUrl(tag, "1.0.0", 1)
            }
        }
    }

    /** The decoded query parameters of [uri]. */
    private fun query(uri: URI): Map<String, String> = uri.rawQuery.split('&').associate { pair ->
        val (key, value) = pair.split('=', limit = 2)
        key to URLDecoder.decode(value, "UTF-8")
    }

    private companion object {
        const val EMAIL = "krukowski.bartlomiej+saltboard@gmail.com"
    }
}
