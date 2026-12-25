// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.ui.art.contrastRatio
import io.github.saltboard.data.model.ColorStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The number on a disc reads on every colour a lap, a run or a part can have. */
class DiscInkTest {
    @Test
    fun theInkIsTheOneWithMoreContrast() {
        assertEquals(Color.Black, discInk(Color(0xFFD08A00)))
        assertEquals(Color.Black, discInk(Color(0xFF808080)))
        assertEquals(Color.White, discInk(Color(0xFF006040)))
    }

    @Test
    fun everyDiscReaches45() {
        val sports = ColorStyle.entries.flatMap { style ->
            listOf(false, true).flatMap { dark ->
                val colors = LookColors.of(style, dark).extended
                ActivityGroup.entries.map { colors.forActivity(it) } + colors.longest
            }
        }
        (sports + PartColors.Light.all + PartColors.Dark.all).forEach {
            val ratio = contrastRatio(discInk(it).toArgb(), it.toArgb())
            assertTrue("$it: $ratio", ratio >= 4.5)
        }
    }
}
