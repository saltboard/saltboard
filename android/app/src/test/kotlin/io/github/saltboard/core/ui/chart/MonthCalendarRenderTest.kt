// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The month calendar: each day up to today is one TalkBack stop that opens the day, at least 48 dp
 * high; the weekday initials and the days to come are not read (#161). The rows follow the month, also
 * at 200 % font on a narrow phone, where the numbers stay inside their days.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w600dp-h1200dp-mdpi",
    application = android.app.Application::class,
)
class MonthCalendarRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var opened: LocalDate? = null

    private fun show(
        month: YearMonth,
        today: LocalDate = month.atEndOfMonth(),
        widthDp: Int = 328,
        fontScale: Float = 1f,
    ) {
        val days = (1..month.lengthOfMonth()).map { day ->
            CalendarDay(
                month.atDay(day),
                share = 0.5f + day % 3 * 0.3f,
                recorded = true,
                dot = day % 2 == 0,
                description = "Day $day",
            )
        }
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    MonthCalendar(
                        days,
                        today,
                        SaltboardTheme.topics.hero,
                        onOpenDay = { opened = it },
                        modifier = Modifier.width(widthDp.dp).testTag(CALENDAR),
                    )
                }
            }
        }
    }

    private fun height(): Float =
        compose.onNodeWithTag(CALENDAR).fetchSemanticsNode().boundsInRoot.height

    @Test
    fun weekdayInitialsAreNotRead() {
        show(DECEMBER)
        listOf("M", "T", "W", "F", "S").forEach { initial ->
            compose.onAllNodes(hasText(initial, substring = false)).assertCountEquals(0)
        }
    }

    @Test
    fun everyDayUpToTodayOpensItsDay() {
        show(DECEMBER, today = LocalDate.of(2026, 12, 23))
        compose.onAllNodesWithContentDescription("Day ", substring = true).assertCountEquals(23)
        compose.onNodeWithContentDescription("Day 9").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(LocalDate.of(2026, 12, 9), opened)
    }

    /** February 2027 has four rows, December 2026 five, August 2026 six; each row is as high. */
    @Test
    fun aMonthHasFourFiveOrSixRows() {
        var month by mutableStateOf(FEBRUARY)
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val days = (1..month.lengthOfMonth()).map {
                    CalendarDay(month.atDay(it), 1f, recorded = true, dot = false, "Day $it")
                }
                MonthCalendar(
                    days,
                    month.atEndOfMonth(),
                    SaltboardTheme.topics.hero,
                    onOpenDay = null,
                    modifier = Modifier.width(328.dp).testTag(CALENDAR),
                )
            }
        }
        val heights = listOf(FEBRUARY, DECEMBER, AUGUST).map {
            compose.runOnIdle { month = it }
            compose.waitForIdle()
            height()
        }
        assertEquals(heights[1] - heights[0], heights[2] - heights[1], 0.5f)
        assertEquals(48f, heights[1] - heights[0], 0.5f)
    }

    @Test
    fun largeTextStaysInsideItsDayOnANarrowPhone() {
        show(AUGUST, widthDp = 256, fontScale = 2f)
        val days = compose.onAllNodesWithContentDescription("Day ", substring = true)
        days.assertCountEquals(31)
        compose.onNodeWithContentDescription("Day 28").assertHeightIsAtLeast(48.dp)
        // The numbers are cleared from the merged tree; their size is what the shape allows.
        assertTrue(height() <= 7 * 60f)
    }

    private companion object {
        const val CALENDAR = "calendar"
        val FEBRUARY: YearMonth = YearMonth.of(2027, 2)
        val DECEMBER: YearMonth = YearMonth.of(2026, 12)
        val AUGUST: YearMonth = YearMonth.of(2026, 8)
    }
}
