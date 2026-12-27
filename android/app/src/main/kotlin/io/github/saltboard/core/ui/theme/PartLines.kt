// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

/**
 * How the tracks and lines of joined sessions differ besides their colour: solid, dashed, dotted,
 * dash and dot. The same on the maps, in the charts and on the share image.
 */
object PartLines {
    /** Dashes and gaps as multiples of the line's width, for round caps; null is a solid line. */
    private val DASHES: List<List<Float>?> = listOf(
        null,
        listOf(2.6f, 2.2f),
        listOf(0.1f, 2f),
        listOf(3f, 2f, 0.1f, 2f),
    )

    /** The dashes of the part at [index] (from 0); from the fifth part on they repeat. */
    fun dashes(index: Int): List<Float>? = DASHES[index % DASHES.size]

    /** [dashes] for a line [width] px wide; null is a solid line. */
    fun intervals(index: Int, width: Float): FloatArray? =
        dashes(index)?.map { it * width }?.toFloatArray()
}
