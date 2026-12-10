// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrendsUiStateTest {
    private val today = LocalDate.parse("2026-12-03") // Thursday
    private val updatedAt = 1_764_770_000_000L

    private fun week(date: String) = TrendsUiState(
        TrendsPeriod.Week,
        DateRange.isoWeek(LocalDate.parse(date)),
        today,
        updatedAtMillis = updatedAt,
    )

    @Test
    fun freshnessOnlyForTheCurrentPeriod() {
        assertEquals(updatedAt, week("2026-12-03").shownUpdatedAtMillis)
        // Regression: a closed week (23–29 Nov) never says "Updated just now".
        assertNull(week("2026-11-25").shownUpdatedAtMillis)
        assertNull(week("2026-11-10").shownUpdatedAtMillis)
    }

    @Test
    fun previousPeriodIsLastWeekOrMonth() {
        assertFalse(week("2026-12-03").isPrevious)
        assertTrue(week("2026-11-25").isPrevious)
        assertFalse(week("2026-11-18").isPrevious)
        val lastMonth =
            TrendsUiState(TrendsPeriod.Month, DateRange.month(LocalDate.parse("2026-11-15")), today)
        assertTrue(lastMonth.isPrevious)
    }
}
