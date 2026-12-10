// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

/**
 * Creator credit and contact link shown in Settings > About.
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
}
