// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.ui.geometry.Offset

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

/**
 * The centers of the parts' numbers for tracks that begin at [starts], on a map [width] px wide,
 * [step] px apart at least: a number that would cover an earlier one moves aside until it is free,
 * to the right or, at the map's edge, to the left. Friends start at the same dock.
 */
fun spreadNumbers(starts: List<Offset>, width: Float, step: Float): List<Offset> {
    val placed = mutableListOf<Offset>()
    starts.forEach { start ->
        fun free(at: Offset) = placed.none { (it - at).getDistance() < step }
        val right = generateSequence(start) { it + Offset(step / 2, 0f) }
            .takeWhile { it.x <= width - step / 2 }
        val left = generateSequence(start) { it - Offset(step / 2, 0f) }
            .takeWhile { it.x >= step / 2 }
        placed += (right + left).firstOrNull(::free) ?: start
    }
    return placed
}
