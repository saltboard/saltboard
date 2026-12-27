// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.LocaleRule
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/**
 * The formatting locale with a language chosen for the app (docs/ux-i18n.md 1.1, 3.1): the
 * choice's language and script with the phone's region and extensions; a stale choice is
 * Automatic; and the language the Automatic row names.
 */
class AppLocaleChoiceTest {
    @get:Rule
    val locales = LocaleRule()

    private fun resolve(choice: String?, vararg system: String): String =
        AppLocale.resolve(system.map(Locale::forLanguageTag), choice).toLanguageTag()

    @Test
    fun aChoiceTakesThePhoneRegion() {
        assertEquals("pl-DE", resolve("pl", "de-DE"))
        assertEquals("de-US", resolve("de", "en-US", "pl-PL"))
        assertEquals("ar-AE", resolve("ar", "en-AE"))
    }

    @Test
    fun chineseChoicesKeepTheirScript() {
        assertEquals("zh-Hant-CN", resolve("zh-Hant", "zh-CN"))
        assertEquals("zh-Hans-TW", resolve("zh-Hans", "zh-TW"))
        assertEquals("zh-Hant-TW", resolve("zh-Hant", "zh-Hant-TW"))
    }

    @Test
    fun anotherLanguageDropsThePhoneScript() {
        assertEquals("ja-KR", resolve("ja", "ko-Kore-KR"))
        assertEquals("pl-TW", resolve("pl", "zh-Hant-TW"))
    }

    @Test
    fun unicodeExtensionsStay() {
        assertEquals("pl-EG-u-nu-arab", resolve("pl", "ar-EG-u-nu-arab"))
        assertEquals("ar-AE-u-nu-latn", resolve("ar", "ar-AE-u-nu-latn"))
    }

    @Test
    fun withoutAPhoneRegionTheTagKeepsItsOwn() {
        assertEquals("pt-BR", resolve("pt-BR", "en"))
        assertEquals("pt-US", resolve("pt-BR", "en-US"))
        assertEquals("pl", resolve("pl"))
    }

    @Test
    fun aChosenPortugueseVariantKeepsItsVariantsFormats() {
        // A phone region that reads as the other variant gives way to the chosen tag's region.
        assertEquals("pt-PT", resolve("pt-PT", "en-US"))
        assertEquals("pt-PT", resolve("pt-PT", "en"))
        assertEquals("pt-PT", resolve("pt-PT", "pt-BR"))
        assertEquals("pt-AO", resolve("pt-PT", "en-AO"))
        assertEquals("pt-BR", resolve("pt-BR", "de-PT"))
        assertEquals("pt-PT-u-nu-latn", resolve("pt-PT", "en-US-u-nu-latn"))
    }

    @Test
    fun automaticTakesThePortugueseVariantOfThePhone() {
        assertEquals("pt-PT", resolve(null, "pt-PT"))
        assertEquals("pt-BR", resolve(null, "pt-BR"))
        assertEquals("pt", resolve(null, "pt"))
    }

    @Test
    fun automaticIsThePhoneList() {
        assertEquals("de-AT", resolve(null, "de-AT", "en"))
        assertEquals("ko-KR", resolve(null, "ko-KR"))
        assertEquals("en-DK", resolve(null, "da-DK"))
        assertEquals("zh-TW", resolve(null, "zh-TW"))
    }

    @Test
    fun anUnshippedOrStaleChoiceIsAutomatic() {
        assertEquals("de-AT", resolve("da", "de-AT", "en"))
        assertEquals("en-DK", resolve("fi", "da-DK"))
        assertEquals("de-AT", resolve("", "de-AT"))
    }

    @Test
    fun shippedTagMatchesScriptsAndLegacyCodes() {
        assertEquals("zh-Hant", AppLocale.shippedTag(Locale.forLanguageTag("zh-TW")))
        assertEquals("zh-Hans", AppLocale.shippedTag(Locale.forLanguageTag("zh")))
        assertEquals("pt-PT", AppLocale.shippedTag(Locale.forLanguageTag("pt-PT")))
        assertEquals("pt-PT", AppLocale.shippedTag(Locale.forLanguageTag("pt-MZ")))
        assertEquals("pt-BR", AppLocale.shippedTag(Locale.forLanguageTag("pt-BR")))
        assertEquals("pt-BR", AppLocale.shippedTag(Locale.forLanguageTag("pt")))
        assertEquals("in", AppLocale.shippedTag(Locale.forLanguageTag("id-ID")))
        assertEquals("in", AppLocale.shippedTag(Locale.forLanguageTag("in")))
        assertEquals("ko", AppLocale.shippedTag(Locale.forLanguageTag("ko-Kore-KR")))
        assertNull(AppLocale.shippedTag(Locale.forLanguageTag("da-DK")))
    }

    @Test
    fun automaticNamesTheLanguageThePhoneListGives() {
        fun automatic(vararg system: String) =
            AppLocale.automaticTag(system.map(Locale::forLanguageTag))
        assertEquals("en", automatic("da-DK"))
        assertEquals("ko", automatic("ko-KR", "ja-JP"))
        assertEquals("de", automatic("de-AT", "en"))
        assertEquals("zh-Hant", automatic("zh-TW"))
        assertEquals("ja", automatic("da-DK", "ja-JP"))
        assertEquals("en", automatic())
    }

    @Test
    fun currentFollowsTheLoadedChoiceAndSystemList() {
        val language = FakeAppLanguage(system = listOf("en-US"), chosen = "pl")
        AppLocale.load(language)
        assertEquals("pl-US", AppLocale.current().toLanguageTag())
        language.chosen = null
        language.system = listOf(Locale.forLanguageTag("fr-CA"))
        AppLocale.load(language)
        assertEquals("fr-CA", AppLocale.current().toLanguageTag())
    }
}
