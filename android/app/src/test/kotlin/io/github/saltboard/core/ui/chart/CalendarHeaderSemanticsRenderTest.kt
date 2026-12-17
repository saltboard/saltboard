// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The weekday header of the month calendar is hidden from TalkBack, which would read each narrow
 * initial as a letter ("Capital M"); the row reads only the calendar summary as a heading, and
 * each day cell still reads its own date (#161).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class CalendarHeaderSemanticsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val days = (1..31).map { LocalDate.of(2026, 12, it) }

    private fun showCalendar() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                CalendarHeatGrid(
                    days = days,
                    levels = days.map { 2 },
                    dotDays = emptySet(),
                    today = days.last(),
                    weekdayLabels = listOf("M", "T", "W", "T", "F", "S", "S"),
                    description = SUMMARY,
                    cellDescription = { "Day ${days[it].dayOfMonth}" },
                )
            }
        }
    }

    /**
     * The merged tree is what TalkBack reads: with the initials merged into the header (or as
     * nodes of their own) a node would have the text "M".
     */
    @Test
    fun weekdayInitialsAreNotInTheAccessibilityTree() {
        showCalendar()
        listOf("M", "T", "W", "F", "S").forEach { initial ->
            compose.onAllNodes(hasText(initial, substring = false)).assertCountEquals(0)
        }
    }

    @Test
    fun headerReadsTheSummaryAsAHeading() {
        showCalendar()
        compose.onNodeWithContentDescription(SUMMARY).assert(isHeading())
    }

    @Test
    fun everyDayCellStillReadsItsDate() {
        showCalendar()
        compose.onAllNodesWithContentDescription("Day ", substring = true)
            .assertCountEquals(days.size)
    }

    private companion object {
        const val SUMMARY = "Calendar of the month. 3 days at step goal."
    }
}
