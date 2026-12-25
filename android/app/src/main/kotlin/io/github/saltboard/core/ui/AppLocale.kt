// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.os.LocaleList
import java.util.Locale

/**
 * The locale numbers, dates and units are formatted in (docs/ux-i18n.md 3.1).
 *
 * Android shows the strings of the language chosen for the app ([AppLanguage], ADR 0014), or with
 * Automatic of the first language in the phone's language list that the app ships, and English
 * when none matches. Dates and numbers must use that same
 * language, or an English screen would show German month names ("So., 6. Dez.") on a German
 * phone. So the formatting locale is the matched entry of the list with its region and Unicode
 * extensions (a Polish phone in Germany keeps `pl-DE`; `-u-nu-arab` digits stay), and with no
 * match English with the first entry's region (`de-DE` → `en-DE`: English words, German decimal
 * comma). A chosen language takes the place of the matched entry, with the region and extensions
 * of the phone's first entry ([resolve]). The phone's list is the system list
 * ([AppLanguage.systemLocales]), never the process default: a per-app language replaces that, and
 * it then has no region.
 *
 * Chinese ships in two scripts, so a language match is not enough: an entry matches a shipped
 * `zh-Hans`/`zh-Hant` by its script, written (`zh-Hant`) or implied by its region the way Android
 * picks the `values-b+zh+Hant` strings (`zh-TW`, `zh-HK`, `zh-MO` → Traditional; `zh`, `zh-CN`,
 * `zh-SG` → Simplified; docs/ux-i18n.md 2.3).
 */
object AppLocale {
    /**
     * Languages with translated strings (BCP 47 tags: an ISO 639 code, plus the script where one
     * language ships in two, or the region where it ships in two: `pt-BR`, `pt-PT`), English
     * first. Portuguese follows CLDR and Android (docs/ux-i18n.md 1.2): `values-pt` holds the
     * Brazilian strings, the default content of `pt`, and `values-b+pt+PT` only the European
     * Portuguese overrides; [matches] picks the variant by [portugueseRegionOf]. Any other
     * language matches whatever its region. Indonesian is `in`, the legacy code of Android's
     * resource folders (`values-in`); [matches] still accepts `id`, because
     * `Locale` reports one code for both (`in` on Android, `id` on the JVM). Must match
     * `res/xml/locales_config.xml`, the `values-*` folders (`values-b+zh+Hans`, `values-pt` for
     * `pt-BR`) and `localeFilters` in `app/build.gradle.kts`, which lists each folder's qualifier
     * (checked by `StringResourcesTest`; `PackagedLanguagesTest` checks that every tag reaches
     * the app).
     */
    val SHIPPED: List<String> = listOf(
        "en", "pl", "ar", "ru", "de", "es", "fr", "zh-Hans", "zh-Hant", "ja", "pt-BR", "pt-PT",
        "in", "it", "nl",
    )

    /**
     * The languages [current] treats as translated. Tests widen it to check how a language's own
     * formats would look once it ships (Finnish separators, the Korean AM/PM marker).
     */
    @Volatile
    internal var shipped: Set<String> = SHIPPED.toSet()

    /** The phone's language list and the app's choice, as [load] last read them. */
    private class Languages(val system: List<Locale>, val choice: String?)

    @Volatile
    private var languages: Languages? = null

    /**
     * Reads the phone's language list and the app's choice from [language]. `MainActivity` calls
     * it on every start, so a new choice (which recreates the activity) is read; a change of the
     * phone's list is read at the next start, which comes at once unless a per-app language is
     * set (not verified then). Two system calls, so [current] does not make them on every
     * formatted value.
     */
    fun load(language: AppLanguage) {
        languages = Languages(language.systemLocales(), language.choice())
    }

    /** Forgets what [load] read (tests). */
    internal fun unload() {
        languages = null
    }

    /**
     * The formatting locale for the phone's language list and the app's choice ([load]); before
     * [load] (JVM tests, a worker) the process default list with Automatic.
     */
    fun current(): Locale {
        val loaded = languages ?: return resolve(preferredLocales(), shipped = shipped)
        return resolve(loaded.system, loaded.choice, shipped)
    }

    /**
     * The formatting locale for the phone's language list [system] and the app's [choice] (a
     * BCP 47 tag; null = Automatic).
     *
     * A choice that a tag in [shipped] [matches] gives that tag's language and script with the
     * region and Unicode extensions of [system]'s first entry (`pl` on `de-DE` → `pl-DE`,
     * `zh-Hant` on `zh-CN` → `zh-Hant-CN`, `-u-nu-arab` stays), or the tag's own region when the
     * phone has none or its region would show the other variant (`pt-PT` on `en-US` → `pt-PT`,
     * since `pt-US` reads Brazilian; `pt-BR` on `en-US` → `pt-US`). An unshipped or stale
     * choice means Automatic: the first of [system] that a shipped tag matches, else English with
     * the first entry's region and extensions (script dropped: `ko-Kore-KR` → `en-KR`).
     */
    fun resolve(
        system: List<Locale>,
        choice: String? = null,
        shipped: Set<String> = SHIPPED.toSet(),
    ): Locale {
        val chosen = choice?.let { shippedTag(Locale.forLanguageTag(it), shipped) }
        if (chosen != null) return withPhoneRegion(chosen, system)
        system.firstOrNull { locale -> shipped.any { matches(locale, it) } }?.let { return it }
        val first = system.firstOrNull() ?: return Locale.ENGLISH
        return runCatching {
            Locale.Builder().setLocale(first).setLanguage("en").setScript("").build()
        }.getOrDefault(Locale.ENGLISH)
    }

    /**
     * The shipped [tag]'s language and script with the region and extensions of [system]'s first
     * entry; the tag's own region when that entry has none, or when its region would make the
     * locale [match][matches] another variant of the language.
     */
    private fun withPhoneRegion(tag: String, system: List<Locale>): Locale {
        val language = Locale.forLanguageTag(tag)
        val phone = system.firstOrNull() ?: return language
        return runCatching {
            val builder = Locale.Builder().setLocale(phone).setVariant("")
            builder.setLanguage(language.language).setScript(language.script)
            val local = builder.setRegion(phone.country.ifEmpty { language.country }).build()
            if (matches(local, tag)) local else builder.setRegion(language.country).build()
        }.getOrDefault(language)
    }

    /**
     * The tag of [shipped] that shows [locale] (at most one [matches]: a language ships once per
     * script), or null when the app does not ship its language.
     */
    fun shippedTag(locale: Locale, shipped: Set<String> = SHIPPED.toSet()): String? =
        shipped.firstOrNull { matches(locale, it) }

    /**
     * The shipped tag Automatic shows for the phone's language list [system]: the first entry's
     * match, else English (`[ko-KR]` → `en`, `[de-AT, en]` → `de`, `[zh-TW]` → `zh-Hant`). Names
     * the Automatic row of the language picker.
     */
    fun automaticTag(system: List<Locale>): String =
        system.firstNotNullOfOrNull { shippedTag(it) } ?: SHIPPED.first()

    /**
     * The shipped tag (`en`, `pl`, `zh-Hant`, one of [SHIPPED]) of the strings on screen: the
     * first shipped language in [preferred], else English, the source: no shipped language in
     * [preferred], or a pseudo-locale first (`en-XA`, `ar-XB`, whose strings Android generates
     * from English). Settings → Language reports this tag with a text or translation mistake
     * (docs/ux-i18n.md 1).
     */
    fun stringsTag(preferred: List<Locale> = preferredLocales()): String {
        for (locale in preferred) {
            if (locale.country in PSEUDO_REGIONS) return SHIPPED.first()
            SHIPPED.firstOrNull { matches(locale, it) }?.let { return it }
        }
        return SHIPPED.first()
    }

    /**
     * Whether [locale] is shown in the shipped language [tag]: the same language and, when [tag]
     * names a script (`zh-Hant`), the same [script][scriptOf], and when it names a region
     * (`pt-PT`), the same [Portuguese variant][portugueseRegionOf].
     */
    fun matches(locale: Locale, tag: String): Boolean {
        val shipped = Locale.forLanguageTag(tag)
        return locale.language == shipped.language &&
            (shipped.script.isEmpty() || shipped.script == scriptOf(locale)) &&
            (shipped.country.isEmpty() || shipped.country == portugueseRegionOf(locale))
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

    /**
     * The Portuguese variant that shows [locale], by its region: `PT` for Portugal and the
     * regions whose CLDR parent is `pt_PT` ([EUROPEAN_PORTUGUESE_REGIONS]; Android resolves
     * their strings through `values-b+pt+PT` too), else `BR`, the default content of `pt` (a bare
     * `pt`, Brazil, any other region). Only Portuguese ships in two regions, so another language
     * keeps its own region.
     */
    private fun portugueseRegionOf(locale: Locale): String = when {
        locale.language != "pt" -> locale.country
        locale.country in EUROPEAN_PORTUGUESE_REGIONS -> "PT"
        else -> "BR"
    }

    /** Regions of Android's pseudo-locales (`en-XA`, `ar-XB`; debug builds only). */
    private val PSEUDO_REGIONS = setOf("XA", "XB")

    /** Regions whose Chinese is written in Traditional characters (CLDR likely subtags). */
    private val TRADITIONAL_REGIONS = setOf("TW", "HK", "MO")

    /**
     * Portugal and the regions whose Portuguese inherits from `pt_PT` in CLDR's parent locales
     * (Angola, Switzerland, Cape Verde, France, Equatorial Guinea, Guinea-Bissau, Luxembourg,
     * Macau, Mozambique, São Tomé and Príncipe, Timor-Leste).
     */
    private val EUROPEAN_PORTUGUESE_REGIONS = setOf(
        "PT", "AO", "CH", "CV", "FR", "GQ", "GW", "LU", "MO", "MZ", "ST", "TL",
    )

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
