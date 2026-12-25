// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.FormatSymbols
import java.util.Locale
import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * A phone in Arabic of [region], which decides the digits: Arabic-Indic in Egypt (`EG`), Latin in
 * the Emirates (`AE`). Its window is so tall that a whole page is composed. Outside the compose
 * rule, so it is set before the activity starts.
 */
class ArabicPhoneRule(private val region: String) : ExternalResource() {
    val locale: Locale = Locale.forLanguageTag("ar-$region")

    override fun before() {
        RuntimeEnvironment.setQualifiers("ar-r$region-ldrtl-w411dp-h5000dp-mdpi")
        AppLocale.load(FakeAppLanguage(system = listOf(locale.toLanguageTag())))
        FormatSymbols.load(RuntimeEnvironment.getApplication().resources)
    }

    override fun after() {
        AppLocale.unload()
        FormatSymbols.use()
    }
}
