// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RingTextLayoutTest {
    @Test
    fun chordIsTheInnerCircleWidthLessPadding() {
        // 104 dp ring, 11 dp stroke, 3 dp padding: radius 38 dp.
        assertEquals(76f, RingTextLayout.chord(104f, 11f, 0f), 0.001f)
        assertEquals(0f, RingTextLayout.chord(104f, 11f, 38f), 0f)
        assertEquals(0f, RingTextLayout.chord(20f, 11f, 0f), 0f)
    }

    @Test
    fun heroRingKeepsTheNumberAndUnitInsideTheInnerCircle() {
        val rows = RingTextLayout.rows(104f, 11f)
        // Rows: icon 18, number 28, unit 14 centred: the number spans -12..16, the unit ends at 30.
        assertEquals(RingTextLayout.chord(104f, 11f, 16f), rows.numberWidthDp, 0.001f)
        assertEquals(RingTextLayout.chord(104f, 11f, 30f), rows.unitWidthDp, 0.001f)
        // "11,422" needs about 70 dp at full size, so it shrinks a little; "day end" (~40 dp) fits.
        assertTrue(rows.numberWidthDp in 60f..70f)
        assertTrue(rows.unitWidthDp > 40f)
        assertTrue(rows.unitWidthDp < rows.numberWidthDp)
    }

    @Test
    fun smallerRingsScaleTheRowsAndStillLeaveRoomForAUnit() {
        val rows = RingTextLayout.rows(88f, 11f)
        assertEquals(18f * 88f / 104f, rows.iconDp, 0.001f)
        assertTrue(rows.unitWidthDp > 25f)
        // Never larger than the design size on big rings.
        assertEquals(18f, RingTextLayout.rows(140f, 11f).iconDp, 0f)
    }
}
