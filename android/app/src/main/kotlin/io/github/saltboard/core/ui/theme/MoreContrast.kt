// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * What changes with the system's high contrast settings (android/docs/design.md §2.1): every card
 * gets a border, quieter text takes the text colour of its card, and grid lines reach 3:1. It is a
 * change of the bundle the theme hands out ([LookColors]), so nothing else asks for the settings.
 */

/** The lines of the app that carry no colour of their own. */
@Immutable
data class SaltboardLines(
    /** The edge of every card, in `outline`; null where the step of colour is enough. */
    val cardBorder: Dp?,
    /** The opacity of the grid lines of a chart on the neutral card, in `outlineVariant`. */
    val grid: Float,
    /** The same on a card of another tone, in the colour of its text. */
    val gridOnTone: Float,
) {
    companion object {
        val Quiet = SaltboardLines(cardBorder = null, grid = 0.5f, gridOnTone = 0.28f)

        /** Grid lines at 3:1 or more on every card (TopicColorsTest). */
        val Strong = SaltboardLines(cardBorder = 1.dp, grid = 1f, gridOnTone = 0.6f)
    }
}

val LocalSaltboardLines = staticCompositionLocalOf { SaltboardLines.Quiet }

/** The bundle of a person who asks the system for more contrast. */
internal fun LookColors.withMoreContrast(): LookColors = copy(
    topics = topics.withMoreContrast(),
    scheme = scheme.withMoreContrast(),
    ofWallpaper = { ofWallpaper(it).withMoreContrast() },
    lines = SaltboardLines.Strong,
)

/** Quieter text is as strong as the other text, and quiet lines are as clear as the outlines. */
private fun ColorScheme.withMoreContrast(): ColorScheme =
    copy(onSurfaceVariant = onSurface, outlineVariant = outline)

/** The [border] of a card that is drawn by hand ([SaltboardTheme.cardBorder]); none for null. */
fun Modifier.cardBorder(border: BorderStroke?, shape: Shape): Modifier =
    if (border == null) this else border(border, shape)
