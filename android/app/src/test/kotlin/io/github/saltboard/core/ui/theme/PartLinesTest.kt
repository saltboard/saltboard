// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/** The line styles of joined sessions ([PartLines]). */
class PartLinesTest {
    @Test
    fun marksAreTheWholeOnesThatFit() {
        assertEquals(listOf(0f..7.5f), PartLines.marks(0, 7.5f))
        assertEquals(2, PartLines.marks(1, 7.5f).size)
        assertEquals(1, PartLines.marks(1, 7.3f).size)
        for (index in 1..3) {
            val dashes = checkNotNull(PartLines.dashes(index))
            PartLines.marks(index, 30f).forEachIndexed { i, mark ->
                val length = mark.endInclusive - mark.start
                assertEquals("part $index", dashes[2 * i % dashes.size], length, 0.001f)
            }
        }
    }

    @Test
    fun noTwoPartsLookAlike() {
        for (colors in listOf(PartColors.Light, PartColors.Dark)) {
            val looks = (0 until 16).map { colors.of(it) to PartLines.dashes(it) }
            assertEquals(looks.size, looks.toSet().size)
        }
        // Without colours the first four still differ.
        assertEquals(4, (0 until 4).map { PartLines.dashes(it) }.toSet().size)
    }
}
