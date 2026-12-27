// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import io.github.saltboard.core.units.UnitSymbols
import java.util.Locale
import org.junit.rules.ExternalResource

/**
 * The locale a test formats in, and the only place that puts it back: whatever the rule or the
 * test itself changes (the JVM's default locale, [AppLocale], [FormatSymbols], [UnitSymbols]) is
 * as before after each test, so no test sees another one's language.
 *
 * [default] becomes the JVM's default locale, enough for a test of formats. [phone] is the BCP 47
 * tag of the phone's language as the app reads it at its start, for a test that draws. With
 * neither the test chooses in its body. [ShippedLanguageRule] and [ArabicPhoneRule] also set the
 * resources.
 */
open class LocaleRule(private val default: Locale? = null, private val phone: String? = null) :
    ExternalResource() {
    private lateinit var saved: Locale

    override fun before() {
        saved = Locale.getDefault()
        default?.let(Locale::setDefault)
        phone?.let(::usePhone)
    }

    /** From now on the phone's language is [tag], as after a new start of the app. */
    fun usePhone(tag: String) = AppLocale.load(FakeAppLanguage(system = listOf(tag)))

    override fun after() {
        Locale.setDefault(saved)
        AppLocale.unload()
        AppLocale.shipped = AppLocale.SHIPPED.toSet()
        FormatSymbols.use()
        UnitSymbols.use(emptyMap())
    }
}
