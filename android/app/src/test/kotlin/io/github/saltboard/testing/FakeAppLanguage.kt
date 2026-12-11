// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.ui.AppLanguage
import java.util.Locale

/**
 * [AppLanguage] in memory: the phone's language list [system] (BCP 47 tags) and the per-app
 * [chosen] tag, with [canChoose] true as on Android 13+. Records every [set].
 */
class FakeAppLanguage(
    system: List<String> = listOf("en-US"),
    var chosen: String? = null,
    override val canChoose: Boolean = true,
) : AppLanguage {
    /** The phone's language list; tests change it to see a new region. */
    var system: List<Locale> = system.map(Locale::forLanguageTag)

    /** Every tag passed to [set], in order (null = Automatic). */
    val sets = mutableListOf<String?>()

    override fun choice(): String? = chosen

    override fun set(tag: String?) {
        sets += tag
        if (canChoose) chosen = tag
    }

    override fun systemLocales(): List<Locale> = system
}
