// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [AppLocale.translationTag]: which translation Settings → Language talks about, and that English
 * (also with another region), unshipped languages and the pseudo-locales show no Language section
 * (docs/ux-i18n.md 1).
 */
class TranslationTagTest {
    private fun tag(vararg tags: String): String? =
        AppLocale.translationTag(tags.map { Locale.forLanguageTag(it) })

    @Test
    fun englishIsTheSourceText() {
        assertNull(tag("en"))
        assertNull(tag("en-US"))
        assertNull(tag("en-DE"))
        assertNull(tag("en-GB", "pl-PL"))
    }

    @Test
    fun anUnshippedLanguageFallsBackToEnglish() {
        assertNull(tag("ko-KR"))
        assertNull(tag("nl-NL", "fi-FI"))
        assertNull(tag())
    }

    @Test
    fun pseudoLocalesShowEnglishStrings() {
        assertNull(tag("en-XA"))
        assertNull(tag("ar-XB"))
        assertNull(tag("ar-XB", "pl-PL"))
    }

    @Test
    fun aTranslationReportsItsShippedTagNotTheFullLocale() {
        assertEquals("pl", tag("pl"))
        assertEquals("pl", tag("pl-DE"))
        assertEquals("ar", tag("ar-EG-u-nu-arab"))
        assertEquals("de", tag("de-CH"))
        assertEquals("pt-BR", tag("pt-PT"))
        assertEquals("ja", tag("ja-JP"))
    }

    @Test
    fun theFirstShippedLanguageInTheListWins() {
        assertEquals("pl", tag("nl-NL", "pl-PL", "de-DE"))
        assertNull(tag("nl-NL", "en-US", "pl-PL"))
    }

    @Test
    fun chineseIsMatchedByScript() {
        assertEquals("zh-Hant", tag("zh-TW"))
        assertEquals("zh-Hant", tag("zh-HK"))
        assertEquals("zh-Hant", tag("zh-Hant"))
        assertEquals("zh-Hans", tag("zh-CN"))
        assertEquals("zh-Hans", tag("zh"))
    }

    @Test
    fun indonesianKeepsTheResourceFolderCode() {
        // Locale reports "id" on the JVM and "in" on Android; the shipped tag is "in" either way.
        assertEquals("in", tag("id-ID"))
        assertEquals("in", tag("in-ID"))
    }
}
