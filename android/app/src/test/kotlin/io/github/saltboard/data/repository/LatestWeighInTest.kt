// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [LatestWeighIn]: the one "latest weigh-in" rule of the Snapshot card and the Weight detail. */
class LatestWeighInTest {
    private fun weighIn(day: String, kg: Double, hour: Int = 7) = WeightEntry(
        calendarDate = day,
        date = LocalDate.parse(day).atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1000,
    )

    @Test
    fun placeholdersAreNoWeighIn() {
        assertFalse(LatestWeighIn.isReal(null))
        assertFalse(LatestWeighIn.isReal(WeightEntry()))
        assertFalse(LatestWeighIn.isReal(WeightEntry(calendarDate = "2026-09-01", weight = 0.0)))
        assertFalse(LatestWeighIn.isReal(WeightEntry(weight = 80_000.0)))
        assertTrue(LatestWeighIn.isReal(weighIn("2026-09-01", 80.0)))
    }

    @Test
    fun theLatestOnOrBeforeTheDayFromEntriesElseThePrevious() {
        val previous = weighIn("2025-11-30", 82.0)
        val morning = weighIn("2026-12-01", 80.6, hour = 7)
        val evening = weighIn("2026-12-01", 80.9, hour = 21)
        val later = weighIn("2026-12-05", 80.2)
        val history = WeightHistory(listOf(morning, evening, later), previous)
        assertEquals(later, LatestWeighIn.of(history, LocalDate.parse("2026-12-06")))
        // The day's last weigh-in.
        assertEquals(evening, LatestWeighIn.of(history, LocalDate.parse("2026-12-04")))
        // Before every entry: Garmin's previousDateWeight.
        assertEquals(previous, LatestWeighIn.of(history, LocalDate.parse("2026-11-30")))
        assertNull(LatestWeighIn.of(history, LocalDate.parse("2025-11-29")))
        // A placeholder previous is none.
        val placeholder = WeightHistory(emptyList(), WeightEntry())
        assertNull(LatestWeighIn.of(placeholder, LocalDate.parse("2026-12-06")))
    }
}
