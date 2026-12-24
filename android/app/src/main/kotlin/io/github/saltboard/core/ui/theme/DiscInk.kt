// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.ui.art.contrastRatio

/**
 * The ink of a number on a disc of [color] (laps, runs, parts of joined sessions): black or white,
 * whichever contrasts more, so at least 4.5:1 on any colour.
 */
internal fun discInk(color: Color): Color {
    fun contrast(ink: Color) = contrastRatio(ink.toArgb(), color.toArgb())
    return if (contrast(Color.Black) > contrast(Color.White)) Color.Black else Color.White
}
