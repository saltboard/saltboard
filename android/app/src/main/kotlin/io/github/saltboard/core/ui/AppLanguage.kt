// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.app.LocaleManager
import android.content.Context
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import java.util.Locale

/**
 * The app's language choice and the phone's own language list (ADR 0014, docs/ux-i18n.md 1.1).
 *
 * The choice is the platform per-app language, so the in-app picker and Settings → Apps →
 * Saltboard → Language always agree; Saltboard keeps no copy of it. Features use this interface
 * and never `LocaleManager`; tests use a fake.
 */
interface AppLanguage {
    /** Whether the app can set its own language: Android 13+ (per-app languages). */
    val canChoose: Boolean

    /**
     * The chosen language as a BCP 47 tag (`pl`, `zh-Hant`), or null for Automatic (the phone's
     * language list). May name a language the app no longer ships; [AppLocale.shippedTag] maps it.
     */
    fun choice(): String?

    /**
     * Chooses [tag] (one of [AppLocale.SHIPPED]), or Automatic for null. The platform then
     * recreates the activity in the new language. Does nothing when [canChoose] is false.
     */
    fun set(tag: String?)

    /**
     * The phone's own language list, without the per-app language: the source of the formatting
     * region and the default units, which a per-app language must not change (docs/ux-i18n.md 3.1).
     */
    fun systemLocales(): List<Locale>
}

/**
 * The shipped tag of the chosen language ([AppLocale.shippedTag]), or null for Automatic and for
 * a language the app no longer ships (a stale choice counts as Automatic).
 */
fun AppLanguage.chosenTag(): String? =
    choice()?.let { AppLocale.shippedTag(Locale.forLanguageTag(it)) }

/** The phone's region (ISO 3166 country code) from its first system locale, or null without one. */
fun AppLanguage.systemRegion(): String? = systemLocales().firstOrNull()?.country?.ifEmpty { null }

/**
 * [AppLanguage] on the platform: `LocaleManager` on Android 13+ (the only caller in the app,
 * ADR 0009, 0014); on Android 12 there is no per-app language, so the choice is always Automatic
 * and the system list is `Resources.getSystem()`'s.
 */
class PlatformAppLanguage(context: Context) : AppLanguage {
    private val appContext = context.applicationContext

    override val canChoose: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    override fun choice(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val locales = localeManager()?.applicationLocales ?: return null
        return locales.takeUnless { it.isEmpty }?.get(0)?.toLanguageTag()
    }

    override fun set(tag: String?) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        localeManager()?.applicationLocales =
            if (tag == null) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
    }

    override fun systemLocales(): List<Locale> {
        val platform = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            localeManager()?.systemLocales
        } else {
            null
        }
        val list = platform ?: Resources.getSystem().configuration.locales
        return (0 until list.size()).mapNotNull { list.get(it) }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun localeManager(): LocaleManager? =
        appContext.getSystemService(LocaleManager::class.java)
}
