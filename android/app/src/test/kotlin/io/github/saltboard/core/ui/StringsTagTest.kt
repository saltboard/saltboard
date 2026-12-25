// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [AppLocale.stringsTag]: the shipped language whose strings are on screen, which Settings →
 * Language reports with a mistake; English (also with another region), unshipped languages and
 * the pseudo-locales report `en`, the source (docs/ux-i18n.md 1).
 */
class StringsTagTest {
    private fun tag(vararg tags: String): String =
        AppLocale.stringsTag(tags.map { Locale.forLanguageTag(it) })

    @Test
    fun englishIsTheSourceText() {
        assertEquals("en", tag("en"))
        assertEquals("en", tag("en-US"))
        assertEquals("en", tag("en-DE"))
        assertEquals("en", tag("en-GB", "pl-PL"))
    }

    @Test
    fun anUnshippedLanguageFallsBackToEnglish() {
        assertEquals("en", tag("da-DK"))
        assertEquals("en", tag("da-DK", "fi-FI"))
        assertEquals("en", tag())
    }

    @Test
    fun pseudoLocalesShowEnglishStrings() {
        assertEquals("en", tag("en-XA"))
        assertEquals("en", tag("ar-XB"))
        assertEquals("en", tag("ar-XB", "pl-PL"))
    }

    @Test
    fun aTranslationReportsItsShippedTagNotTheFullLocale() {
        assertEquals("pl", tag("pl"))
        assertEquals("pl", tag("pl-DE"))
        assertEquals("ar", tag("ar-EG-u-nu-arab"))
        assertEquals("de", tag("de-CH"))
        assertEquals("it", tag("it-CH"))
        assertEquals("nl", tag("nl-BE"))
        assertEquals("ja", tag("ja-JP"))
        assertEquals("ko", tag("ko-KR"))
        assertEquals("si", tag("si-LK"))
        assertEquals("ta", tag("ta-LK"))
    }

    @Test
    fun portugueseIsMatchedByRegionWithBrazilianAsTheDefault() {
        assertEquals("pt-PT", tag("pt-PT"))
        assertEquals("pt-PT", tag("pt-AO"))
        assertEquals("pt-BR", tag("pt-BR"))
        assertEquals("pt-BR", tag("pt"))
        assertEquals("pt-BR", tag("pt-US"))
    }

    @Test
    fun theFirstShippedLanguageInTheListWins() {
        assertEquals("pl", tag("da-DK", "pl-PL", "de-DE"))
        assertEquals("en", tag("da-DK", "en-US", "pl-PL"))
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
