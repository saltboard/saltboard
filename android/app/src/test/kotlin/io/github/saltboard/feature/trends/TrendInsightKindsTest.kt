// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.data.model.CaloriesV2
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.StressV2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Week/Month insight severities and the per-day readers of the v2 daily summary. */
class TrendInsightKindsTest {
    @Test
    fun goalsArePositiveAndRemindersAreInfo() {
        assertEquals(InsightSeverity.Positive, TrendInsight.IntensityGoalReached(160).severity)
        assertEquals(InsightSeverity.Info, TrendInsight.IntensityToGo(40).severity)
        assertEquals(
            InsightSeverity.Positive,
            TrendInsight.IntensityMonthAverageReached(155).severity,
        )
        assertEquals(InsightSeverity.Info, TrendInsight.ShortNights(3, 7).severity)
        assertEquals(InsightSeverity.Positive, TrendInsight.Vo2MaxUp(1.2).severity)
    }

    @Test
    fun failedPartsAreReportedOnlyWhenThereAreSome() {
        assertFalse(FailedParts(emptyList()).any)
        assertTrue(FailedParts(listOf(TrendsInput.Days)).any)
        assertTrue(FailedParts(listOf(TrendsInput.Days)).any(TrendsInput.Sleep, TrendsInput.Days))
        assertFalse(FailedParts(listOf(TrendsInput.Days)).any(TrendsInput.Sleep))
    }

    @Test
    fun dayReadersSkipMissingAndInvalidValues() {
        val day = DailySummaryV2(
            movement = MovementV2(steps = GoalValueV2(value = 9000.0, distanceInMeters = 6400.0)),
            calories = CaloriesV2(burnedActive = 480.0),
            intensityMinutes = IntensityMinutesV2(moderate = 30, vigorous = 10),
            heartRate = HeartRateV2(restingValue = 52),
            stress = StressV2(avgLevel = 28),
        )
        assertEquals(9000.0, day.stepsOrNull()!!, 0.0)
        assertEquals(6400.0, day.distanceOrNull()!!, 0.0)
        assertEquals(480.0, day.activeKcalOrNull()!!, 0.0)
        assertEquals(50.0, day.intensityOrNull()!!, 0.0)
        assertEquals(52.0, day.restingHrOrNull()!!, 0.0)
        assertEquals(28.0, day.stressOrNull()!!, 0.0)

        val empty = DailySummaryV2(
            movement = MovementV2(steps = GoalValueV2(value = 0.0, distanceInMeters = 0.0)),
            heartRate = HeartRateV2(restingValue = 0),
            stress = StressV2(avgLevel = -1),
        )
        assertNull(empty.stepsOrNull())
        assertNull(empty.distanceOrNull())
        assertNull(empty.activeKcalOrNull())
        assertNull(empty.intensityOrNull())
        assertNull(empty.restingHrOrNull())
        assertNull(empty.stressOrNull())
    }
}
