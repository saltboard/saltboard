// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import io.github.saltboard.core.ui.AppLocale
import java.net.URLEncoder

/**
 * Creator credit and contact links shown in Settings > About, and the translation-mistake link of
 * Settings > Language.
 *
 * The contacts are opened by other apps (browser, email client), not network hosts of the app: the
 * public repo's Issues page and the maintainer's email address (there is no project domain).
 */
object AboutLinks {
    /** The creator's name: a name, never translated (the "Made by %1$s" frame is). */
    const val AUTHOR_NAME = "Bartłomiej Krukowski"

    /** Target of "Contact & feedback". */
    const val CONTACT_URL = "https://github.com/saltboard/saltboard/issues"

    /** Everyone whose pull request was merged, as listed by GitHub (opened in the browser). */
    const val CONTRIBUTORS_URL = "https://github.com/saltboard/saltboard/graphs/contributors"

    /** Maintainer email shown in Settings > About and opened in the user's email app. */
    const val CONTACT_EMAIL = "krukowski.bartlomiej@gmail.com"

    /** The repository's new-issue page; [translationMistakeUrl] adds the issue form and its fields. */
    const val NEW_ISSUE_URL = "https://github.com/saltboard/saltboard/issues/new"

    /** The issue form for a wrong translation (`.github/ISSUE_TEMPLATE/translation_mistake.yml`). */
    const val TRANSLATION_MISTAKE_TEMPLATE = "translation_mistake.yml"

    /**
     * Target of Settings → Language → "Report a translation mistake": the translation-mistake issue
     * form with its `language` and `version` fields prefilled.
     *
     * Only the shipped [languageTag] (`pl`, `zh-Hant`, one of [AppLocale.SHIPPED]) goes into the
     * URL, never the phone's full locale, whose region and extensions would tell GitHub the
     * user's country. No labels either: GitHub applies URL labels only for users who may set
     * them, and the form sets its own. The version is "name (code)", as in Settings → About.
     *
     * @throws IllegalArgumentException if [languageTag] is not a shipped language.
     */
    fun translationMistakeUrl(languageTag: String, versionName: String, versionCode: Int): String {
        require(languageTag in AppLocale.SHIPPED) { "Not a shipped language: $languageTag" }
        val query = listOf(
            "template" to TRANSLATION_MISTAKE_TEMPLATE,
            "language" to languageTag,
            "version" to "$versionName ($versionCode)",
        ).joinToString("&") { (key, value) -> "$key=${encode(value)}" }
        return "$NEW_ISSUE_URL?$query"
    }

    /** Percent-encodes a query value (UTF-8; a space as `%20`, which every parser reads). */
    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
