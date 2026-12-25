// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import io.github.saltboard.data.model.ColorStyle

/**
 * Every colour that depends on the [ColorStyle], for one theme. [SaltboardTheme] picks one bundle and
 * hands its parts out, so no screen, chart or component asks which style is on.
 *
 * @property scheme the page, bars and buttons, unless they follow the wallpaper.
 * @property lines the edges of cards and the grid lines of charts.
 * @property ofWallpaper the page, bars and buttons made from the scheme the system derives from the
 *   wallpaper.
 */
@Immutable
internal data class LookColors(
    val topics: SaltboardTopicColors,
    val extended: SaltboardColors,
    val scheme: ColorScheme,
    val ofWallpaper: (ColorScheme) -> ColorScheme = { it },
    val lines: SaltboardLines = SaltboardLines.Quiet,
) {
    companion object {
        private val VividLight =
            LookColors(
                SaltboardLightTopicColors,
                SaltboardLightExtendedColors,
                SaltboardLightColors,
            )
        private val VividDark =
            LookColors(SaltboardDarkTopicColors, SaltboardDarkExtendedColors, SaltboardDarkColors)

        fun of(style: ColorStyle, dark: Boolean): LookColors = when (style) {
            ColorStyle.Calm -> if (dark) CalmDark else CalmLight
            ColorStyle.Vivid -> if (dark) VividDark else VividLight
        }
    }
}
