// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.core.ui.components.PeriodSubtitleWidths
import io.github.saltboard.core.ui.components.PeriodSubtitleWidths.Allotment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PeriodSubtitleWidthsTest {
    private val badge = 40
    private val gap = 8
    private val separator = 6
    private val minPart = 48

    private fun allot(maxWidth: Int, period: Int, freshness: Int?) =
        PeriodSubtitleWidths.allot(maxWidth, badge, gap, separator, period, freshness, minPart)

    /** Row width used by an allotment (same order as the layout: period, · freshness, badge). */
    private fun used(a: Allotment): Int {
        var width = a.period + gap + badge
        if (a.freshness !=
            null
        ) {
            width += (if (a.separator) separator + 2 * gap else 0) + a.freshness
        }
        return width
    }

    @Test
    fun everythingFitsAtNaturalWidth() {
        assertEquals(
            Allotment(60, 120, separator = true),
            allot(maxWidth = 400, period = 60, freshness = 120),
        )
    }

    @Test
    fun withoutFreshnessThereIsNoSeparator() {
        assertEquals(
            Allotment(60, null, separator = false),
            allot(maxWidth = 400, period = 60, freshness = null),
        )
    }

    @Test
    fun withoutPeriodTextThereIsNoSeparator() {
        assertEquals(
            Allotment(0, 120, separator = false),
            allot(maxWidth = 400, period = 0, freshness = 120),
        )
    }

    @Test
    fun periodTextEllipsizesFirst() {
        // Available 210 - badge 40 - gap 8 = 162, joint (gap · gap) 22. The period text is shortened to its floor
        // (48) first; 162 - 22 - 48 = 92 < 120, so the freshness text is then cut to 92.
        val a = allot(maxWidth = 210, period = 60, freshness = 120)
        assertEquals(Allotment(48, 92, separator = true), a)
        // A little wider: the freshness text is whole and only the period text is shortened.
        val b = allot(maxWidth = 245, period = 60, freshness = 120)
        assertEquals(Allotment(55, 120, separator = true), b)
        assertEquals(245, used(b))
    }

    @Test
    fun freshnessIsDroppedWhenEvenTheFloorsDoNotFit() {
        // available 100 < 48 + 22 + 48
        assertEquals(
            Allotment(60, null, separator = false),
            allot(maxWidth = 148, period = 60, freshness = 120),
        )
    }

    @Test
    fun shortTextsUseTheirOwnWidthAsFloor() {
        // "Day" (30) and a short freshness (40) fit where two 48 px floors would not.
        assertEquals(
            Allotment(30, 40, separator = true),
            allot(maxWidth = 140, period = 30, freshness = 40),
        )
    }

    @Test
    fun theBadgeNeverShrinksAndTheRowNeverOverflows() {
        for (maxWidth in 60..500 step 7) {
            for (freshness in listOf(null, 30, 90, 160)) {
                val a = allot(maxWidth, period = 70, freshness = freshness)
                assertTrue(
                    "width $maxWidth, freshness $freshness",
                    used(a) <= maxWidth || a.period == 0,
                )
                assertTrue(a.period >= 0 && (a.freshness ?: 0) >= 0)
                if (a.freshness == null) assertEquals(false, a.separator)
            }
        }
    }

    @Test
    fun unboundedRowUsesNaturalWidths() {
        assertEquals(
            Allotment(60, 120, separator = true),
            allot(maxWidth = Int.MAX_VALUE, period = 60, freshness = 120),
        )
    }

    @Test
    fun withoutABadgeTheTextGetsTheWholeRow() {
        // A stable release has no channel badge: no badge width and no gap before it.
        assertEquals(
            Allotment(100, null, separator = false),
            PeriodSubtitleWidths.allot(100, 0, gap, separator, 150, null, minPart),
        )
    }
}
