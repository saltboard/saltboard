// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

/**
 * How strong the app's own colours are (android/docs/design.md §2.1): "Colors" in Settings.
 *
 * @property key the value in the settings store; never changed, as phones have it stored.
 */
enum class ColorStyle(val key: String) {
    /** Less saturated cards, and deep strong cards in the dark theme. */
    Calm("calm"),

    /** Saturated cards, and bright strong cards in the dark theme. */
    Vivid("vivid"),
    ;

    companion object {
        /** The stored [key] back as a style; null for a missing or unknown key. */
        fun fromKey(key: String?): ColorStyle? = entries.firstOrNull { it.key == key }
    }
}
