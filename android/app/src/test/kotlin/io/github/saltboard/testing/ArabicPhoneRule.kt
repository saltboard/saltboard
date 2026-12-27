// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.ui.FormatSymbols
import java.util.Locale
import org.robolectric.RuntimeEnvironment

/**
 * A phone in Arabic of [region], which decides the digits: Arabic-Indic in Egypt (`EG`), Latin in
 * the Emirates (`AE`). Its window is so tall that a whole page is composed. Outside the compose
 * rule, so it is set before the activity starts.
 */
class ArabicPhoneRule(private val region: String) : LocaleRule(phone = "ar-$region") {
    val locale: Locale = Locale.forLanguageTag("ar-$region")

    override fun before() {
        super.before()
        RuntimeEnvironment.setQualifiers("ar-r$region-ldrtl-w411dp-h5000dp-mdpi")
        FormatSymbols.load(RuntimeEnvironment.getApplication().resources)
    }
}
