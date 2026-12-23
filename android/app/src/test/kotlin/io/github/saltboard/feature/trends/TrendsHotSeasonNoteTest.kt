// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.R
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Week/Month hot-season note (docs/health.md §2): the period's days up to today against the
 * previous period, by dates only, so it is known while every part is still loading.
 */
class TrendsHotSeasonNoteTest {
    /** The note of the [period] page containing [date] on [today], with no part loaded yet. */
    private fun note(period: TrendsPeriod, date: String, today: String): Boolean {
        val range = period.rangeContaining(LocalDate.parse(date))
        val parts = TrendsParts(PeriodParts(range), PeriodParts(period.previous(range)))
        return TrendsAggregator.summarize(period, parts, LocalDate.parse(today)).hotSeasonNote
    }

    @Test
    fun shownWhenTheComparisonCrossesTheSeasonBoundary() {
        // October (no hot days) against September (all hot).
        assertTrue(note(TrendsPeriod.Month, "2026-10-01", today = "2026-12-03"))
        // May against April.
        assertTrue(note(TrendsPeriod.Month, "2026-05-01", today = "2026-12-03"))
        // Mon 28 Sep – Sun 4 Oct (3 of 7 hot) against a week all in September: 57 points.
        assertTrue(note(TrendsPeriod.Week, "2026-09-28", today = "2026-12-03"))
    }

    @Test
    fun notShownInsideOrOutsideTheSeason() {
        assertFalse(note(TrendsPeriod.Month, "2026-07-01", today = "2026-12-03"))
        assertFalse(note(TrendsPeriod.Month, "2026-11-01", today = "2026-12-03"))
        // Mon 5 – Sun 11 Oct against 28 Sep – 4 Oct: 43 points.
        assertFalse(note(TrendsPeriod.Week, "2026-10-05", today = "2026-12-03"))
    }

    @Test
    fun aRunningPeriodCountsItsDaysUpToToday() {
        // On Sat 3 Oct: 3 of 6 days hot (50 %) against 100 %, exactly 50 points.
        assertTrue(note(TrendsPeriod.Week, "2026-09-28", today = "2026-10-03"))
        // On Fri 2 Oct: 3 of 5 (60 %) against 100 %, 40 points.
        assertFalse(note(TrendsPeriod.Week, "2026-09-28", today = "2026-10-02"))
    }

    @Test
    fun theSkeletonsKeepRoomOnlyWhenTheNoteShows() {
        val october = DateRange.month(LocalDate.parse("2026-10-01"))
        val hot = TrendsSamples.summary(
            TrendsPeriod.Month,
            TrendsSamples.parts(TrendsPeriod.Month, october),
        )
        assertEquals(
            R.string.trends_rhr_hot_season,
            CardShape.RestingHr.fitting(hot).hotSeasonNote,
        )
        assertEquals(R.string.trends_sleep_hot_season, CardShape.Sleep.fitting(hot).hotSeasonNote)
        val november = TrendsSamples.summary(
            TrendsPeriod.Month,
            TrendsSamples.parts(TrendsPeriod.Month, TrendsSamples.closedMonth),
        )
        assertNull(CardShape.RestingHr.fitting(november).hotSeasonNote)
        assertNull(CardShape.Sleep.fitting(november).hotSeasonNote)
        assertNull(CardShape.Stress.fitting(hot).hotSeasonNote)
        // On 1 October only the night is compared: no change line, so no note on resting HR.
        val first = TrendsAggregator.loading(TrendsPeriod.Month, october, october.start)
        assertNull(CardShape.RestingHr.fitting(first).hotSeasonNote)
        assertEquals(R.string.trends_sleep_hot_season, CardShape.Sleep.fitting(first).hotSeasonNote)
    }
}
