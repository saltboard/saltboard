// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.ui.unit.dp
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Test

/** Room between a floating-bar label and the ends of its pill (docs/floating-bar.md 2). */
class FloatingTabBarLabelInsetTest {
    private val four = 4.dp

    @Test
    fun aLabelThatFitsKeepsEightDpFromEachEnd() {
        assertEquals(8.dp, FloatingTabBarDefaults.labelInset(72.dp, labelWidth = 30.dp, four))
        assertEquals(8.dp, FloatingTabBarDefaults.labelInset(72.dp, labelWidth = 56.dp, four))
    }

    @Test
    fun aLongerLabelTakesTheRoomDownToTheMinimum() {
        assertEquals(6.dp, FloatingTabBarDefaults.labelInset(62.dp, labelWidth = 50.dp, four))
        assertEquals(4.dp, FloatingTabBarDefaults.labelInset(62.dp, labelWidth = 54.dp, four))
    }

    @Test
    fun aLabelTooLongEvenThenKeepsTheMinimumAndEllipsizes() {
        assertEquals(4.dp, FloatingTabBarDefaults.labelInset(62.dp, labelWidth = 80.dp, four))
        // A minimum above 8 dp (a very large font) wins over the usual 8 dp.
        assertEquals(11.dp, FloatingTabBarDefaults.labelInset(62.dp, labelWidth = 20.dp, 11.dp))
    }

    @Test
    fun theMinimumClearsTheCapsulesCurveAtTheLabelsHeight() {
        // A 16 dp label in a 28 dp radius end: the curve is 1.2 dp in, so 4 dp is the floor.
        assertEquals(4.dp, FloatingTabBarDefaults.labelMinInset(28.dp, labelHeight = 16.dp))
        // A 40 dp label (large font): the curve at ±20 dp is 28 − sqrt(28² − 20²) ≈ 8.4 dp in.
        val curve = 28f - sqrt(28f * 28f - 20f * 20f)
        assertEquals(
            curve,
            FloatingTabBarDefaults.labelMinInset(28.dp, labelHeight = 40.dp).value,
            0.001f,
        )
        // As high as the pill or higher: the whole radius.
        assertEquals(28.dp, FloatingTabBarDefaults.labelMinInset(28.dp, labelHeight = 70.dp))
    }
}
