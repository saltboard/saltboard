// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.intl.LocaleList
import io.github.saltboard.R
import io.github.saltboard.core.ui.AppLanguage
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.chosenTag
import io.github.saltboard.core.ui.theme.usesSystemFont
import java.util.Locale

/**
 * Each shipped language's own name ("Polski", "日本語") and its place in the language picker
 * (docs/ux-i18n.md 1.1): Latin, Cyrillic, Arabic, Sinhala, Tamil, then CJK scripts. Every tag of
 * [AppLocale.SHIPPED] appears once (`LanguageNamesTest`), so a new language needs its name here.
 * The names are `translatable="false"` resources rather than `Locale.getDisplayName`, whose
 * spelling and capitalisation differ between Android versions.
 */
internal object LanguageNames {
    /** Shipped tag → its own name, in picker order. */
    val ORDERED: List<Pair<String, Int>> = listOf(
        "in" to R.string.language_name_in,
        "de" to R.string.language_name_de,
        "en" to R.string.language_name_en,
        "es" to R.string.language_name_es,
        "fr" to R.string.language_name_fr,
        "it" to R.string.language_name_it,
        "nl" to R.string.language_name_nl,
        "pl" to R.string.language_name_pl,
        "pt-BR" to R.string.language_name_pt_br,
        "pt-PT" to R.string.language_name_pt_pt,
        "ru" to R.string.language_name_ru,
        "ar" to R.string.language_name_ar,
        "si" to R.string.language_name_si,
        "ta" to R.string.language_name_ta,
        "ja" to R.string.language_name_ja,
        "ko" to R.string.language_name_ko,
        "zh-Hans" to R.string.language_name_zh_hans,
        "zh-Hant" to R.string.language_name_zh_hant,
    )

    /** The name resource of the shipped [tag]; English for a tag the app does not ship. */
    @StringRes
    fun nameRes(tag: String): Int =
        ORDERED.firstOrNull { it.first == tag }?.second ?: R.string.language_name_en

    /**
     * [text] with [name] (once, as written in it) marked as the language [tag]: a bidi isolate
     * (FSI … PDI, so "العربية" in an English list and "English" in an Arabic one align with the
     * other rows and keep their parentheses in place) carrying the tag's locale, so TalkBack
     * pronounces it in its language and Han characters take their script's glyph forms; non-Latin
     * scripts use the system font, as their type scales do (docs/ux-i18n.md 2.2, 2.3).
     */
    fun tagged(text: String, name: String, tag: String): AnnotatedString {
        val start = text.indexOf(name)
        return buildAnnotatedString {
            append(text)
            if (start >= 0) addStyle(nameStyle(tag), start, start + name.length)
        }
    }

    /** [name] as one bidi isolate, ready for [tagged]. */
    fun isolated(name: String): String = "${Bidi.FSI}$name${Bidi.PDI}"

    private fun nameStyle(tag: String): SpanStyle = SpanStyle(
        localeList = LocaleList(tag),
        fontFamily = if (usesSystemFont(Locale.forLanguageTag(tag))) FontFamily.Default else null,
    )
}

/** The shipped [tag]'s own name, isolated and tagged with its language ([LanguageNames.tagged]). */
@Composable
internal fun languageName(tag: String): AnnotatedString {
    val name = LanguageNames.isolated(stringResource(LanguageNames.nameRes(tag)))
    return LanguageNames.tagged(name, name, tag)
}

/**
 * "Automatic (X)", X being the language Automatic gives from the phone's own language list
 * ([AppLocale.automaticTag]: `[da-DK]` → English, `[de-AT, en]` → Deutsch), in its own language.
 */
@Composable
internal fun automaticLanguageLabel(language: AppLanguage): AnnotatedString {
    val tag = remember(language) { AppLocale.automaticTag(language.systemLocales()) }
    val name = LanguageNames.isolated(stringResource(LanguageNames.nameRes(tag)))
    return LanguageNames.tagged(
        stringResource(R.string.settings_language_automatic, name),
        name,
        tag,
    )
}

/**
 * What Settings' App language row shows: the chosen language's own name, or "Automatic (X)"
 * ([automaticLanguageLabel]) for Automatic and for a language the app no longer ships.
 */
@Composable
internal fun currentLanguageLabel(language: AppLanguage): AnnotatedString {
    val chosen = remember(language) { language.chosenTag() }
    return if (chosen != null) languageName(chosen) else automaticLanguageLabel(language)
}
