// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The hot-season note's rule: May–September shares that differ by 50 points or more. */
class HotSeasonTest {
    private fun days(from: String, to: String) =
        DateRange(LocalDate.parse(from), LocalDate.parse(to)).days()

    /** The note for the days [from]–[to] compared with [comparedFrom]–[comparedTo]. */
    private fun shown(from: String, to: String, comparedFrom: String, comparedTo: String) =
        HotSeason.noteShown(days(from, to), days(comparedFrom, comparedTo))

    @Test
    fun theSeasonIsMayToSeptember() {
        assertEquals(Month.MAY..Month.SEPTEMBER, HotSeason.MONTHS)
    }

    @Test
    fun shownAcrossTheSeasonBoundary() {
        assertTrue(shown("2026-05-01", "2026-05-31", "2026-04-01", "2026-04-30"))
        assertTrue(shown("2026-10-01", "2026-10-31", "2026-09-01", "2026-09-30"))
    }

    @Test
    fun notShownInsideOrOutsideTheSeason() {
        assertFalse(shown("2026-07-01", "2026-07-31", "2026-06-01", "2026-06-30"))
        assertFalse(shown("2026-12-01", "2026-12-31", "2026-11-01", "2026-11-30"))
    }

    @Test
    fun exactlyFiftyPointsCounts() {
        // One of two days in the season (50 %) against two of two (100 %): exactly 50 points.
        assertTrue(shown("2026-04-30", "2026-05-01", "2026-05-01", "2026-05-02"))
        // One of three (33 %) against two of three (67 %): under 50 points.
        assertFalse(shown("2026-04-29", "2026-05-01", "2026-04-30", "2026-05-02"))
    }

    @Test
    fun notShownWithoutDays() {
        assertFalse(HotSeason.noteShown(emptyList(), days("2026-07-01", "2026-07-31")))
        assertFalse(HotSeason.noteShown(days("2026-07-01", "2026-07-31"), emptyList()))
    }
}
