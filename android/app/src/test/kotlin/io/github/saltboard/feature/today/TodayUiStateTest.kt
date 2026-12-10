// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TodayUiStateTest {
    private val today = LocalDate.parse("2026-12-03")
    private val updatedAt = 1_764_770_000_000L

    @Test
    fun freshnessOnlyOnToday() {
        assertEquals(
            updatedAt,
            TodayUiState(
                date = today,
                today = today,
                updatedAtMillis = updatedAt,
            ).shownUpdatedAtMillis,
        )
        assertNull(
            TodayUiState(
                date = today.minusDays(1),
                today = today,
                updatedAtMillis = updatedAt,
            ).shownUpdatedAtMillis,
        )
    }
}
