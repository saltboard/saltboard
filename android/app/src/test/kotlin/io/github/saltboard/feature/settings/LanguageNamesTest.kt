// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLocale
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One source of truth for the picker (docs/ux-i18n.md 1.1, 5): every shipped language has its own
 * name and one place in the fixed order (Latin, Cyrillic, Arabic, CJK), so a new language in
 * `AppLocale.SHIPPED` fails here until it is added. `LanguagePickerTest` checks the names' text.
 */
class LanguageNamesTest {
    @Test
    fun everyShippedLanguageHasOneNameAndPlace() {
        val tags = LanguageNames.ORDERED.map { it.first }
        assertEquals(tags.distinct(), tags)
        assertEquals(AppLocale.SHIPPED.toSet(), tags.toSet())
        val names = LanguageNames.ORDERED.map { it.second }
        assertEquals(names.distinct(), names)
    }

    @Test
    fun theOrderIsLatinCyrillicArabicSinhalaTamilCjk() {
        assertEquals(
            LATIN + CYRILLIC + ARABIC + SINHALA_TAMIL + CJK,
            LanguageNames.ORDERED.map { it.first },
        )
    }

    @Test
    fun anUnknownTagIsNamedInEnglish() {
        assertEquals(R.string.language_name_en, LanguageNames.nameRes("da"))
        assertEquals(R.string.language_name_ja, LanguageNames.nameRes("ja"))
    }

    private companion object {
        val LATIN = listOf("in", "de", "en", "es", "fr", "it", "nl", "pl", "pt-BR", "pt-PT")
        val CYRILLIC = listOf("ru")
        val ARABIC = listOf("ar")
        val SINHALA_TAMIL = listOf("si", "ta")
        val CJK = listOf("ja", "ko", "zh-Hans", "zh-Hant")
    }
}
