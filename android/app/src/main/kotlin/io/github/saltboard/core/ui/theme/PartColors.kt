// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The colours of the parts of joined sessions, on the map, in the charts, in the table and on the
 * share image: teal, amber, violet and blue, at least 3:1 on the cards and the maps. Never red,
 * which reads as an alarm. Each part also has its number and its line style (`PartLines`), so the
 * colour never stands alone.
 */
@Immutable
data class PartColors(
    private val colors: List<Color>,
    /** The number on a part's colour. */
    val ink: Color,
) {
    /** The colour of the part at [index] (from 0); from the fifth part on they repeat. */
    fun of(index: Int): Color = colors[index % colors.size]

    /** Every colour, in the order of the parts. */
    val all: List<Color> get() = colors

    companion object {
        /** On light cards, maps and share images. */
        val Light = PartColors(
            listOf(Color(0xFF00786B), Color(0xFFA85A00), Color(0xFF5B45C2), Color(0xFF1F5FA8)),
            ink = Color.White,
        )

        /** On dark ones. */
        val Dark = PartColors(
            listOf(Color(0xFF4FD8C4), Color(0xFFFFB35C), Color(0xFFB9A7FF), Color(0xFF8CC4FF)),
            ink = Color(0xFF06121F),
        )
    }
}

val LocalPartColors = staticCompositionLocalOf { PartColors.Light }
