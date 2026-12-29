// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

/**
 * How the tracks and lines of joined sessions differ besides their colour: solid, dashed, dotted,
 * dash and dot. The same on the maps, in the charts, in the legends and on the share image.
 */
object PartLines {
    /**
     * Dashes and gaps as multiples of the line's width, for round caps; null is a solid line. Dash
     * and dot begins with the dot, so that a short piece shows a dash between two dots.
     */
    private val DASHES: List<List<Float>?> = listOf(
        null,
        listOf(2.6f, 2.2f),
        listOf(0.1f, 2f),
        listOf(0.1f, 2f, 3f, 2f),
    )

    /**
     * The dashes of the part at [index] (from 0). From the fifth part on the colours repeat
     * ([PartColors]), each with the next style, so no two of 16 parts look alike.
     */
    fun dashes(index: Int): List<Float>? = DASHES[(index + index / DASHES.size) % DASHES.size]

    /** [dashes] for a line [width] px wide; null is a solid line. */
    fun intervals(index: Int, width: Float): FloatArray? =
        dashes(index)?.map { it * width }?.toFloatArray()

    /**
     * The marks of a piece of the line of the part at [index], each from its start to its end in
     * multiples of the line's width: as many whole dashes and dots as fit into [length], or all of it
     * for a solid line. Round caps reach half a width further on both sides.
     */
    fun marks(index: Int, length: Float): List<ClosedFloatingPointRange<Float>> {
        val dashes = dashes(index) ?: return listOf(0f..length)
        val steps = generateSequence(0) { it + 1 }
        var at = 0f
        return steps.map { i ->
            val mark = at..at + dashes[2 * i % dashes.size]
            at = mark.endInclusive + dashes[(2 * i + 1) % dashes.size]
            mark
        }.takeWhile { it.endInclusive <= length }.toList()
    }
}
