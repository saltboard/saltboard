// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The days-at-goal line and the month calendar description pass the number their noun agrees
 * with as the plural quantity (#58, docs/ux-i18n.md §4): the days with step data, not the days at
 * goal, and the active days for the activity part.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DaysAtGoalPluralsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun daysAtGoalAgreeWithTheDaysWithData() {
        compose.setContent { Text(daysAtGoal(daysAtGoal = 0, validDays = 1)) }
        compose.onNodeWithText("0 of 1 day at goal").assertExists()
    }

    @Test
    fun oneDayAtGoalOfSeveralReadsInThePlural() {
        compose.setContent { Text(daysAtGoal(daysAtGoal = 1, validDays = 7)) }
        compose.onNodeWithText("1 of 7 days at goal").assertExists()
    }

    @Test
    fun calendarDescriptionCountsEachPartWithItsOwnNumber() {
        compose.setContent {
            Text(calendarDescription(daysAtGoal = 1, validDays = 30, activeDays = 1))
        }
        compose.onNodeWithText(
            "Calendar of the month. 1 of 30 days reached the step goal, 1 day with an activity.",
        ).assertExists()
    }

    @Test
    @Config(qualifiers = "pl")
    fun polishCalendarDescription() {
        compose.setContent {
            Text(calendarDescription(daysAtGoal = 0, validDays = 1, activeDays = 5))
        }
        compose.onNodeWithText(
            "Kalendarz miesiąca. Cel kroków osiągnięty w 0 z 1 dnia, 5 dni z aktywnością.",
        ).assertExists()
    }
}
