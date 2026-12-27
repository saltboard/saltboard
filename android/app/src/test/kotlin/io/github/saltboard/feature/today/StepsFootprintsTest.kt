// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.repository.Part
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** The number of footprints on the scene of the steps card (docs/ux-home.md section 5.1). */
class StepsFootprintsTest {
    private fun footprints(count: Int?, goal: Int?) = StepsModel(count, goal, null).footprints

    @Test
    fun aFootprintIsAddedAtEveryQuarterOfTheGoalAndNeverBefore() {
        val expected = mapOf(
            0 to 0,
            1 to 1,
            1_999 to 1,
            2_000 to 2,
            3_999 to 2,
            4_000 to 3,
            5_999 to 3,
            6_000 to 4,
            7_999 to 4,
            8_000 to 5,
        )
        assertEquals(expected, expected.mapValues { (count, _) -> footprints(count, 8_000) })
        // A goal that has no whole quarters: 25 % of 9,350 is 2,337.5.
        assertEquals(listOf(1, 2), listOf(2_337, 2_338).map { footprints(it, 9_350) })
    }

    @Test
    fun moreThanTheGoalStaysAtFive() {
        assertEquals(listOf(5, 5), listOf(8_001, 45_678).map { footprints(it, 8_000) })
        assertEquals(5, footprints(Int.MAX_VALUE, Int.MAX_VALUE))
        assertEquals(4, footprints(Int.MAX_VALUE - 1, Int.MAX_VALUE))
    }

    @Test
    fun withoutAGoalThereAreThreeFromTheFirstStep() {
        listOf(null, 0).forEach { goal ->
            assertEquals(listOf(0, 3, 3), listOf(0, 1, 45_678).map { footprints(it, goal) })
        }
    }

    @Test
    fun withoutDataTheSandIsBare() {
        assertEquals(listOf(0, 0), listOf(8_000, null).map { footprints(null, it) })
    }

    @Test
    fun aPastDayIsMeasuredByItsOwnGoal() {
        val date = LocalDate.parse("2026-12-03")
        val before = date.minusDays(1)
        val context = mapOf(
            before to DailySummaryV2(
                calendarDate = before.toString(),
                movement = MovementV2(steps = GoalValueV2(value = 9_000.0, goal = 5_000.0)),
            ),
        )
        fun on(goal: Int?) = TodayModelBuilder.steps(
            TodayParts(
                date = date,
                summary = Part.Loaded(DailySummary(totalSteps = 5_000, dailyStepGoal = goal)),
            ),
            context,
        ).footprints
        assertEquals("half of its own goal", 3, on(10_000))
        assertEquals("the latest goal before it", 5, on(null))
    }
}
