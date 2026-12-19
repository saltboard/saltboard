// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

/** The font sizes [AutoSizeNumber] steps between ([AutoSizeRange]), on the JVM. */
class AutoSizeNumberTest {
    @Test
    fun aHeroNumberShrinksFromItsStyleDownToTheMinimum() {
        assertEquals(AutoSizeRange(min = 14.sp, max = 36.sp), AutoSizeRange.of(36.sp, 14.sp))
    }

    @Test
    fun aStyleSmallerThanTheMinimumKeepsItsOwnSize() {
        assertEquals(AutoSizeRange(min = 12.sp, max = 12.sp), AutoSizeRange.of(12.sp, 14.sp))
    }

    @Test
    fun aStyleWithoutAnSpSizeStartsAt24Sp() {
        val expected = AutoSizeRange(min = 14.sp, max = 24.sp)
        assertEquals(expected, AutoSizeRange.of(TextUnit.Unspecified, 14.sp))
        assertEquals(expected, AutoSizeRange.of(2.em, 14.sp))
    }
}
