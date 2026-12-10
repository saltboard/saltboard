// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.os.LocaleList
import java.util.Locale

/**
 * The locale numbers, dates and units are formatted in (docs/ux-i18n.md 3.1).
 *
 * Android shows the strings of the first language in the phone's (or the per-app) language list
 * that the app ships, and English when none matches. Dates and numbers must use that same
 * language, or an English screen would show German month names ("So., 6. Dez.") on a German
 * phone. So the formatting locale is the matched entry of the list with its region and Unicode
 * extensions (a Polish phone in Germany keeps `pl-DE`; `-u-nu-arab` digits stay), and with no
 * match English with the first entry's region (`de-DE` → `en-DE`: English words, German decimal
 * comma).
 *
 * Chinese ships in two scripts, so a language match is not enough: an entry matches a shipped
 * `zh-Hans`/`zh-Hant` by its script, written (`zh-Hant`) or implied by its region the way Android
 * picks the `values-b+zh+Hant` strings (`zh-TW`, `zh-HK`, `zh-MO` → Traditional; `zh`, `zh-CN`,
 * `zh-SG` → Simplified; docs/ux-i18n.md 2.3).
 */
object AppLocale {
    /**
     * Languages with translated strings (BCP 47 tags: an ISO 639 code, plus the script where one
     * language ships in two, or the region a translation is written for: `pt-BR`), English first.
     * A region does not limit [matches]: a Portuguese phone in Portugal gets the Brazilian strings
     * (Android falls back to them too) and keeps its own formats. Indonesian is `in`, the legacy
     * code of Android's resource folders (`values-in`); [matches] still accepts `id`, because
     * `Locale` reports one code for both (`in` on Android, `id` on the JVM). Must match
     * `res/xml/locales_config.xml`, the `values-*` folders (`values-b+zh+Hans`, `values-b+pt+BR`)
     * and `localeFilters` in `app/build.gradle.kts` (checked by `StringResourcesTest`).
     */
    val SHIPPED: List<String> =
        listOf("en", "pl", "ar", "ru", "de", "es", "fr", "zh-Hans", "zh-Hant", "ja", "pt-BR", "in")

    /**
     * The languages [current] treats as translated. Tests widen it to check how a language's own
     * formats would look once it ships (Finnish separators, the Korean AM/PM marker).
     */
    @Volatile
    internal var shipped: Set<String> = SHIPPED.toSet()

    /** The formatting locale for the phone's current language list. */
    fun current(): Locale = resolve(preferredLocales(), shipped)

    /**
     * The first of [preferred] that a tag in [shipped] [matches]; else English with the first
     * entry's region and extensions (script dropped: `ko-Kore-KR` → `en-KR`).
     */
    fun resolve(preferred: List<Locale>, shipped: Set<String> = SHIPPED.toSet()): Locale {
        preferred.firstOrNull { locale -> shipped.any { matches(locale, it) } }?.let { return it }
        val first = preferred.firstOrNull() ?: return Locale.ENGLISH
        return runCatching {
            Locale.Builder().setLocale(first).setLanguage("en").setScript("").build()
        }.getOrDefault(Locale.ENGLISH)
    }

    /**
     * The shipped tag (`pl`, `zh-Hant`, one of [SHIPPED]) of the translation whose strings are on
     * screen, or null when they are the English source: English itself, no shipped language in
     * [preferred], or a pseudo-locale first (`en-XA`, `ar-XB`, whose strings Android generates
     * from English). Settings → Language shows only for a translation and reports this tag with a
     * translation mistake (docs/ux-i18n.md 1).
     */
    fun translationTag(preferred: List<Locale> = preferredLocales()): String? {
        for (locale in preferred) {
            if (locale.country in PSEUDO_REGIONS) return null
            val tag = SHIPPED.firstOrNull { matches(locale, it) } ?: continue
            return tag.takeUnless { it == SHIPPED.first() }
        }
        return null
    }

    /**
     * Whether [locale] is shown in the shipped language [tag]: the same language and, when [tag]
     * names a script (`zh-Hant`), the same [script][scriptOf].
     */
    fun matches(locale: Locale, tag: String): Boolean {
        val shipped = Locale.forLanguageTag(tag)
        return locale.language == shipped.language &&
            (shipped.script.isEmpty() || shipped.script == scriptOf(locale))
    }

    /**
     * The script [locale] is written in: its own script subtag, else the CLDR likely script for
     * Chinese (`Hant` in Taiwan, Hong Kong and Macau, `Hans` elsewhere), else "" (not needed:
     * only Chinese ships in two scripts).
     */
    fun scriptOf(locale: Locale): String = locale.script.ifEmpty {
        when {
            locale.language != "zh" -> ""
            locale.country in TRADITIONAL_REGIONS -> "Hant"
            else -> "Hans"
        }
    }

    /** Regions of Android's pseudo-locales (`en-XA`, `ar-XB`; debug builds only). */
    private val PSEUDO_REGIONS = setOf("XA", "XB")

    /** Regions whose Chinese is written in Traditional characters (CLDR likely subtags). */
    private val TRADITIONAL_REGIONS = setOf("TW", "HK", "MO")

    /**
     * The phone's (or the per-app) language list; on the JVM (unit tests, where Android's
     * `LocaleList` is a stub returning null) the JVM default locale.
     */
    private fun preferredLocales(): List<Locale> {
        val list: LocaleList? = runCatching { LocaleList.getDefault() }.getOrNull()
        val locales = list?.let { l -> (0 until l.size()).mapNotNull { l.get(it) } }.orEmpty()
        return locales.ifEmpty { listOf(Locale.getDefault()) }
    }
}
