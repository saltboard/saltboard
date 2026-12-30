// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The days-at-goal line passes the number its noun agrees with as the plural quantity (#58,
 * docs/ux-i18n.md §4): the days that count, not the days at goal. While today is still open and
 * below the goal the line says "full days", so nobody misses today in it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DaysAtGoalPluralsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun steps(atGoal: Int, of: Int, todayAtGoal: Boolean = false, goal: Double? = 8_000.0) =
        StepsStats(
            perDay = emptyList(),
            headline = null,
            total = null,
            todayInTotal = false,
            goals = listOf(goal),
            daysAtGoal = atGoal,
            goalDays = of,
            todayAtGoal = todayAtGoal,
            change = null,
        )

    private fun assertLine(expected: String, steps: StepsStats, isComplete: Boolean = true) {
        compose.setContent { Text(daysAtGoalText(steps, isComplete) ?: "nothing") }
        compose.onNodeWithText(expected).assertExists()
    }

    @Test
    fun daysAtGoalAgreeWithTheDaysThatCount() =
        assertLine("0 of 1 day at goal", steps(atGoal = 0, of = 1))

    @Test
    fun oneDayAtGoalOfSeveralReadsInThePlural() =
        assertLine("1 of 7 days at goal", steps(atGoal = 1, of = 7))

    @Test
    fun aRunningPeriodCountsItsFullDays() =
        assertLine("1 of 2 full days at goal", steps(atGoal = 1, of = 2), isComplete = false)

    @Test
    fun todayCountsOnceItIsAtTheGoal() = assertLine(
        "2 of 3 days at goal",
        steps(atGoal = 2, of = 3, todayAtGoal = true),
        isComplete = false,
    )

    @Test
    fun noGoalSaysNothing() = assertLine("nothing", steps(atGoal = 0, of = 0, goal = null))
}
