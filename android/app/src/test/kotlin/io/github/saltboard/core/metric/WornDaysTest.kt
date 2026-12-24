// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.MovementV2
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which days count as worn ([WornDays]). */
class WornDaysTest {
    private fun day(date: String, steps: Double?, bpm: Int?) = DailySummaryV2(
        calendarDate = date,
        movement = MovementV2(steps = GoalValueV2(value = steps)),
        heartRate = HeartRateV2(restingValue = bpm),
        includesWellnessData = true,
    )

    private fun worn(vararg days: DailySummaryV2) =
        WornDays.of(days.toList()).map { it.calendarDate }

    @Test
    fun aWatchInADrawerIsNotWorn() {
        val worn = day("2026-12-01", 6_000.0, 52)
        val moved = day("2026-12-02", 40.0, null)
        val still = day("2026-12-03", 0.0, null)
        val nothing = day("2026-12-04", null, null)
        assertEquals(listOf("2026-12-01"), worn(worn, moved, still, nothing))
        assertEquals(emptyList<String>(), worn(worn.copy(includesWellnessData = false)))
    }

    /** A quiet day of a person is a day. */
    @Test
    fun fewStepsWithAHeartRateCount() =
        assertEquals(listOf("2026-12-01"), worn(day("2026-12-01", 300.0, 50)))

    @Test
    fun aWatchWithoutHeartRateCountsByItsSteps() {
        val days = arrayOf(day("2026-12-01", 5_000.0, null), day("2026-12-02", 0.0, null))
        assertEquals(listOf("2026-12-01"), worn(*days))
    }
}
