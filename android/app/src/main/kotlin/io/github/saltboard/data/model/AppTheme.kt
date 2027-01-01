// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

/**
 * "Theme" in Settings: whether the app is light or dark (ADR 0025).
 *
 * @property key the value in the settings store; never changed, as phones have it stored.
 */
enum class AppTheme(val key: String) {
    /** As the phone is (the default). */
    System("system"),

    Light("light"),

    Dark("dark"),
    ;

    companion object {
        /** The stored [key] back as a theme; null for a missing or unknown key. */
        fun fromKey(key: String?): AppTheme? = entries.firstOrNull { it.key == key }
    }
}
