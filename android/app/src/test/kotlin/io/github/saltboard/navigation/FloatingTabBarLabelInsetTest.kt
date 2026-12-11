// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.ui.unit.dp
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Test

/** Room between a floating-bar label and the curved ends of its pill (docs/floating-bar.md 2). */
class FloatingTabBarLabelInsetTest {
    private val radius = 28.dp

    private fun curve(d: Float) = 28f - sqrt(28f * 28f - d * d)

    @Test
    fun theLabelUnderTheIconClearsTheCurveAtItsBottomEdge() {
        // A 16 dp label under a 24 dp icon spans 4..20 dp below the centre line: the curve at
        // 20 dp is about 8.4 dp in.
        val inset = FloatingTabBarDefaults.labelInset(radius, labelOffset = 4.dp, 16.dp)
        assertEquals(curve(20f), inset.value, 0.001f)
        assertEquals(8.4f, inset.value, 0.05f)
    }

    @Test
    fun theFartherEdgeCountsAboveTheCentreLineToo() {
        // A label from 22 dp above to 6 dp above the centre line: its top edge is the farther.
        val inset = FloatingTabBarDefaults.labelInset(radius, labelOffset = (-22).dp, 16.dp)
        assertEquals(curve(22f), inset.value, 0.001f)
    }

    @Test
    fun aCentredLabelNeedsAtLeastFourDp() {
        // A 16 dp label centred on the line: the curve at 8 dp is only 1.2 dp in.
        assertEquals(4.dp, FloatingTabBarDefaults.labelInset(radius, labelOffset = (-8).dp, 16.dp))
    }

    @Test
    fun largeFontsKeepRoomForTheLabelWithAtMostTwelveDp() {
        // 200 % font: a 32 dp label under the icon reaches the pill's bottom, where the curve is
        // the whole radius (28 dp) deep; the inset stops at 12 dp so the label keeps some room.
        assertEquals(12.dp, FloatingTabBarDefaults.labelInset(radius, labelOffset = (-4).dp, 32.dp))
        assertEquals(12.dp, FloatingTabBarDefaults.labelInset(radius, labelOffset = (-6).dp, 36.dp))
        // Just below the cap the curve still decides: an edge 24 dp from the line, about 13.6 dp
        // deep, is capped; one 21 dp away (about 9.5 dp) is not.
        assertEquals(12.dp, FloatingTabBarDefaults.labelInset(radius, labelOffset = 4.dp, 20.dp))
        val inset = FloatingTabBarDefaults.labelInset(radius, labelOffset = 4.dp, 17.dp)
        assertEquals(curve(21f), inset.value, 0.001f)
    }
}
