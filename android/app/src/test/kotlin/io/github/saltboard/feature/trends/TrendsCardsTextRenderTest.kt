// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.trends.TrendsSamples.failing
import io.github.saltboard.feature.trends.TrendsSamples.without
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the cards of Trends say, to the eye and to TalkBack, and what they open. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-rUS-w411dp-h3000dp-mdpi",
    application = android.app.Application::class,
)
class TrendsCardsTextRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<Any?>()

    private val monday = TrendsSamples.runningWeek.start

    private fun summary(
        period: TrendsPeriod = TrendsPeriod.Week,
        today: LocalDate = TrendsSamples.today,
        change: TrendsParts.() -> TrendsParts = { this },
    ): TrendsSummary {
        val range = when (period) {
            TrendsPeriod.Week -> TrendsSamples.runningWeek
            TrendsPeriod.Month -> TrendsSamples.runningMonth
        }
        return TrendsSamples.summary(
            period,
            TrendsSamples.parts(period, range, today).change(),
            today,
        )
    }

    private fun show(card: TrendsCard, summary: TrendsSummary, fontScale: Float = 1f) {
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(1f, fontScale),
                LocalOpenMetric provides { opened += it },
                LocalOpenActivities provides { opened += it },
            ) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.width(379.dp)) {
                        TrendsCardOf(card, summary, TrendsCardActions({ opened += it }, {}))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun assertSpoken(text: String, times: Int = 1) =
        compose.onAllNodes(hasContentDescription(text, substring = true))
            .assertCountEquals(times)

    private fun assertShown(text: String, times: Int = 1) =
        compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true)
            .assertCountEquals(times)

    @Test
    fun theStepsNameTheirAverageTheDaysAndTheTotal() {
        show(TrendsCard.Steps, summary())
        assertSpoken("a day")
        assertSpoken("than the week before")
        assertShown("3 of 3 full days at goal")
        assertShown("today included so far")
        // The goal is a line with a legend, not a colour alone.
        assertShown("Goal ")
    }

    @Test
    fun onTheFirstDayTheNumberIsTodaysOwn() {
        show(TrendsCard.Steps, summary(today = monday))
        assertSpoken("today so far")
        assertShown("the week before", times = 0)
        assertShown("at goal", times = 0)
        assertShown("Total ", times = 0)
    }

    @Test
    fun everyDayUpToTodayOpensItsDay() {
        show(TrendsCard.Steps, summary())
        val day = compose.onNodeWithContentDescription("Tuesday", substring = true)
        day.performClick()
        assertEquals(listOf<Any?>(monday.plusDays(1)), opened)
        // Friday has not come yet: nothing to read or to open.
        compose.onAllNodes(hasContentDescription("Friday", substring = true)).assertCountEquals(0)
    }

    @Test
    fun theMonthExplainsItsShapes() {
        show(TrendsCard.Steps, summary(TrendsPeriod.Month))
        assertShown("share of the goal")
        assertShown("an activity")
        assertSpoken("with an activity")
        assertSpoken("Wednesday")
    }

    /** No dot is unknown while the activities load, not "0 days with an activity". */
    @Test
    fun theMonthSaysNothingOfActivitiesThatAreLoading() {
        show(TrendsCard.Steps, summary(TrendsPeriod.Month) { without(TrendsInput.Activities) })
        assertSpoken("a day")
        compose.onAllNodes(hasContentDescription("with an activity", substring = true))
            .assertCountEquals(0)
    }

    /** A total holds today, its average a day does not. */
    @Test
    fun theTotalsOfARunningPeriodSayThatTodayIsIn() {
        show(TrendsCard.OnFoot, summary())
        assertShown("today included so far", times = 2)
        assertShown("km a day")
    }

    @Test
    fun aMonthComparesItsAverageWeekAndSaysSo() {
        showComparedWeeks()
        assertShown("a week, before ")
        assertSpoken("180 minutes a week, before 150 minutes")
    }

    /** The phrase is the language's own, not the number with the "/周" that stands behind it. */
    @Test
    @Config(qualifiers = "b+zh+Hans+CN-w411dp-h3000dp-mdpi")
    fun anAverageWeekIsReadAsChineseSaysIt() {
        showComparedWeeks()
        assertSpoken("每周 180 分钟，之前 150 分钟")
    }

    private fun showComparedWeeks() {
        val month = summary(TrendsPeriod.Month)
        val change = Change(20.0, Direction.Up, Tone.Neutral, isPercent = true)
        val days = ComparedDays(month.comparedDays!!)
        val row = ComparedRow(ComparedKind.Intensity, 180.0, 150.0, change, days)
        show(TrendsCard.Compared, month.copy(changes = PeriodChanges(listOf(row), days)))
    }

    /** Not the number with the "/天" that stands behind it. */
    @Test
    @Config(qualifiers = "b+zh+Hans+CN-w411dp-h3000dp-mdpi")
    fun anAverageDayIsReadAsChineseSaysIt() {
        show(TrendsCard.Steps, summary())
        assertSpoken("每天 9,000")
        assertSpoken("/天", times = 0)
    }

    @Test
    @Config(qualifiers = "ja-rJP-w411dp-h3000dp-mdpi")
    fun theDayOfTheCaloriesTileIsReadAsJapaneseSaysIt() {
        show(TrendsCard.OnFoot, summary())
        assertSpoken("一日あたり 600")
        assertSpoken("/日", times = 0)
    }

    /** 40 minutes on each of the 19 full days. */
    @Test
    @Config(qualifiers = "b+zh+Hans+CN-w411dp-h3000dp-mdpi")
    fun theWeekOfTheIntensityTileIsReadAsChineseSaysIt() {
        show(TrendsCard.Effort, summary(TrendsPeriod.Month, LocalDate.parse("2026-12-20")))
        assertSpoken("每周 280")
    }

    private fun withVigorous(minutes: Int?): TrendsSummary =
        summary().let { it.copy(intensity = it.intensity.copy(vigorous = minutes)) }

    /** 10 minutes on each of the four days up to today; the tile is one stop with the line. */
    @Test
    fun theWeekSaysHowManyMinutesWereVigorous() {
        show(TrendsCard.Effort, summary())
        assertShown("Vigorous 40 min ×2")
        assertSpoken("Intensity, 160 of 150, Goal met, 40 vigorous minutes, counted double")
        assertSpoken("×2", times = 0)
    }

    @Test
    fun aSingleVigorousMinuteIsReadAsOne() {
        show(TrendsCard.Effort, withVigorous(1))
        assertSpoken("1 vigorous minute, counted double")
    }

    /** Nothing counts twice, so neither the line nor TalkBack says so. */
    @Test
    fun aWeekWithoutVigorousMinutesSaysZero() {
        show(TrendsCard.Effort, withVigorous(0))
        assertShown("Vigorous 0 min")
        assertShown("×2", times = 0)
        assertSpoken("Vigorous 0 minutes")
        assertSpoken("counted double", times = 0)
    }

    @Test
    fun unknownVigorousMinutesLeaveTheLineOut() {
        show(TrendsCard.Effort, withVigorous(null))
        assertShown("Goal met")
        assertShown("Vigorous", times = 0)
        assertSpoken("igorous", times = 0)
    }

    @Test
    fun theMonthDoesNotSplitItsMinutes() {
        show(TrendsCard.Effort, summary(TrendsPeriod.Month, LocalDate.parse("2026-12-20")))
        assertShown("Vigorous", times = 0)
        assertSpoken("igorous", times = 0)
    }

    /** The line makes its tile higher, and the one beside it with it. */
    @Test
    fun bothTilesOfTheRowHaveOneHeight() {
        show(TrendsCard.Effort, summary())
        val (intensity, time) = listOf("Intensity", "Activity time").map {
            compose.onNodeWithContentDescription(it, substring = true).fetchSemanticsNode()
        }
        assertEquals(intensity.positionInRoot.y, time.positionInRoot.y)
        assertEquals(intensity.size.height, time.size.height)
    }

    @Test
    fun theActivityTimeOpensAllActivitiesOfThePeriod() {
        show(TrendsCard.Effort, summary())
        compose.onNodeWithContentDescription("Activity time", substring = true).performClick()
        compose.onNodeWithContentDescription("Intensity", substring = true).performClick()
        assertEquals(listOf(null, DetailMetric.Intensity), opened)
    }

    @Test
    fun theComparisonNamesItsDaysAndBothValues() {
        show(TrendsCard.Compared, summary())
        assertShown("Compared with the week before")
        assertShown(", before ", times = summary().changes!!.rows.size)
    }

    /** The days that count are said, not only the first and the last of them. */
    @Test
    fun aComparisonWithGapsSaysHowManyDaysCount() {
        val week = summary()
        val days = ComparedDays(week.comparedDays!!, worn = 2)
        show(TrendsCard.Steps, week.copy(steps = week.steps.copy(changeDays = days)))
        assertShown("(2 of 3 days): ")
    }

    @Test
    fun oneNightHasNoCountOfShortNights() {
        show(TrendsCard.Sleep, summary(today = monday))
        assertSpoken("Average per night")
        assertShown("nights under", times = 0)
    }

    /** A new account: the card says it in words and is no higher than them. */
    @Test
    fun withoutAStepTheCardHasNoEmptyChart() {
        val none = summary {
            copy(
                current = current.copy(
                    days = Part.Loaded(emptyList()),
                    activities = Part.Loaded(emptyList()),
                ),
            )
        }
        show(TrendsCard.Steps, none)
        assertShown("no days yet")
        compose.onAllNodes(hasContentDescription("Monday", substring = true)).assertCountEquals(0)
    }

    @Test
    fun nothingChangedIsOneQuietSentence() {
        val quiet = summary().let { it.copy(changes = it.changes!!.copy(rows = emptyList())) }
        show(TrendsCard.Compared, quiet)
        assertShown("much like the week before")
        assertShown(", before ", times = 0)
    }

    @Test
    fun aFailedWeighInOffersRetry() {
        show(TrendsCard.Weight, summary { failing(TrendsInput.Weight) })
        assertShown("Couldn't load Weight")
    }

    /** With very large text on a narrow phone every card still draws and says its numbers. */
    @Test
    @Config(qualifiers = "en-rUS-w320dp-h3000dp-mdpi")
    fun everyCardDrawsAtTwiceTheFontSize() {
        show(TrendsCard.Heart, summary(), fontScale = 2f)
        assertSpoken("Resting")
        assertSpoken("HRV")
    }
}
