// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.components.WeightModel
import io.github.saltboard.core.ui.components.WeightRow
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.topic
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What TalkBack reads on Me and in the list of all metrics: one stop a card, in words, once. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class MeCardsTalkBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<Pair<DetailMetric, DetailRange>>()
    private val open: (DetailMetric, DetailRange) -> Unit = { metric, range ->
        opened += metric to range
    }

    /** Shows [content] and returns its tap targets, top to bottom. */
    private fun show(content: @Composable () -> Unit): List<SemanticsNode> {
        compose.setContent {
            CompositionLocalProvider(
                LocalAppClock provides FakeClock(MeSamples.today),
            ) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) { content() }
            }
        }
        return compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
    }

    private fun SemanticsNode.click() {
        val action = config.getOrNull(SemanticsActions.OnClick)?.action
        compose.runOnUiThread { checkNotNull(action).invoke() }
    }

    @Test
    fun theStrongCardIsReadInWordsBeforeItsButton() {
        val (card, button) = show { Vo2Card(MeSamples.sixYears, MeSamples.today, open) }
        val spoken = card.talkBackText()
        listOf(
            "VO2max, running",
            "48 millilitres per kilogram per minute",
            "fitness estimate, December 21",
            "1.2 higher compared with the 90 days before",
            "Typical value of the last 90 days 47.4, before 46.2",
            "3.7 higher from 2022 to 2026",
            "Typical value per year, 2022: 44.3",
        ).forEach { assertEquals("$it: $spoken", 1, spoken.split(it).size - 1) }
        assertEquals("only the button's own text", listOf("Show earlier"), card.exposedTexts())
        // The values of the years are written under the chart, and read with the card only.
        listOf("2022", "44.3", "2023", "45.1", "2024", "46.4").forEach {
            compose.onAllNodesWithText(it, useUnmergedTree = true).assertCountEquals(1)
            assertEquals("$it alone", 0, compose.onAllNodesWithText(it).fetchSemanticsNodes().size)
        }
        assertEquals(spoken, 1, spoken.split("45.1").size - 1)
        card.click()
        button.click()
        assertEquals(List(2) { DetailMetric.Vo2Max to DetailRange.All }, opened)
    }

    @Test
    fun anOldEstimateIsReadWithItsDay() {
        val card = show { Vo2Card(MeSamples.stale, MeSamples.today, open) }.single()
        val spoken = card.talkBackText()
        assertTrue(spoken, spoken.startsWith("VO2max, cycling"))
        assertTrue(spoken, "No new estimate since September 28, 2025" in spoken)
        card.click()
        assertEquals(listOf(DetailMetric.Vo2Max to DetailRange.D90), opened)
    }

    @Test
    fun theTilesAreReadWithTheirDays() {
        val model = MeModel(
            fitnessAge = Section.Shown(
                FitnessAgeTile(age = 35.0, actualAge = 41, achievable = 32.25),
            ),
            restingHr = Section.Shown(MeSamples.average(52.0, 51.0)),
            sleep = Section.Hidden,
        )
        val tiles = show {
            LazyColumn {
                tiles(model, MeActions(open, allMetrics = {}, openSport = {}, refresh = {}))
            }
        }
        val (age, hr) = tiles.map { it.talkBackText() }
        listOf("Fitness age, 35.0 years", "Actual age 41", "Achievable 32.2")
            .forEach { assertTrue("$it: $age", it in age) }
        listOf(
            "Resting heart rate, 52 beats per minute",
            "average of 28 days",
            "from 52 on November 23 to 51 on December 20",
        ).forEach { assertTrue("$it: $hr", it in hr) }
        tiles.forEach { it.click() }
        assertEquals(
            listOf(DetailMetric.FitnessAge, DetailMetric.HeartRate),
            opened.map {
                it.first
            },
        )
    }

    /** A heading, then a stop for each sport, which opens the list of that sport. */
    @Test
    fun theSportsOfEarlierTimesAreReadWithTheirLastMonth() {
        val sports = mutableListOf<ActivityGroup>()
        val rows = show { PastSportsRows(MeSamples.pastSports.take(2), sports::add) }
        assertEquals(
            listOf("Run, Last: September 2025", "Bike, Last: August 2025"),
            rows.map { it.talkBackText() },
        )
        rows.forEach { it.click() }
        assertEquals(listOf(ActivityGroup.Run, ActivityGroup.Bike), sports)
        compose.onNodeWithText("Not recently").assert(isHeading())
    }

    /** Each row says its window, both values and the difference, in words, and opens its detail. */
    @Test
    fun theChangesAreReadRowByRow() {
        val rows = show { MeChangesCard(MeSamples.changes, open) }
        assertEquals(
            listOf(
                "VO2max, last 90 days 47.4, before 46.2, 1.2 higher",
                "Intensity minutes, last 4 weeks 143 minutes a week, " +
                    "before 119 minutes, 20% higher",
                "Steps, last 28 days 10,180, before 8,950, 14% higher",
                "Sleep, last 28 nights 6 hours 48 minutes, before 7 hours 10 minutes, " +
                    "22 minutes lower",
                "Resting heart rate, last 28 days 53, before 55",
                "Heart rate variability (HRV), Balanced on 23 of 28 days",
            ).map { it.substringAfter(", ") },
            rows.map { it.talkBackText().substringAfter(", ") },
        )
        assertTrue(rows[4].talkBackText().startsWith("Resting heart rate"))
        rows.forEach { it.click() }
        assertEquals(DetailMetric.Vo2Max to DetailRange.D90, opened.first())
        assertTrue(opened.drop(1).all { it.second == DetailRange.D30 })
        assertEquals(6, opened.map { it.first }.toSet().size)
    }

    @Test
    fun theReferenceIsReadWithItsValueAndSource() {
        val rows = show { BelowReferenceCard(MeSamples.belowReference, open) }
        assertEquals(
            listOf(
                "Intensity minutes a week, last 4 weeks, 119 minutes, " +
                    "Reference for adults: 150 minutes or more (WHO)",
                "Sleep, last 28 nights, 6 hours 48 minutes, " +
                    "Reference for adults: 7 hours or more (AASM and SRS)",
            ),
            rows.map { it.talkBackText() },
        )
        rows.forEach { it.click() }
        assertEquals(listOf(DetailMetric.Intensity, DetailMetric.Sleep), opened.map { it.first })
    }

    /** One stop with the sentence, two actions through the months, then a stop per choice. */
    @Test
    fun theMonthsAreOneStopThatStepsThroughThem() {
        val choices = show { OwnMonthsCard(MeSamples.months) }
        assertEquals(4, choices.size)
        val steps = hasContentDescription("You among your own months", substring = true)
        fun card() = compose.onNode(steps, useUnmergedTree = true).fetchSemanticsNode()
        fun state() = card().config[SemanticsProperties.StateDescription]
        fun act(label: String): Boolean {
            val action = card().config[SemanticsActions.CustomActions].single { it.label == label }
            return compose.runOnUiThread { action.action() }.also { compose.waitForIdle() }
        }
        assertEquals(
            "You among your own months, November: more steps than in 26 of the 35 months before",
            card().talkBackText(),
        )
        assertEquals("November, 9,803 steps a day", state())
        assertFalse("nothing after the last one", act("Next month"))
        assertTrue(act("Previous month"))
        assertTrue(state(), state().startsWith("October 2026, "))
        assertTrue(act("Next month"))
        assertEquals("November, 9,803 steps a day", state())

        compose.onNodeWithText("Running").performClick()
        compose.waitForIdle()
        assertTrue(card().talkBackText(), "running than in" in card().talkBackText())
        assertTrue(state(), state().endsWith("kilometers a month"))
    }

    /** A month's value is a phrase of the language, not the number with the "歩/日" of the axis. */
    @Test
    @Config(qualifiers = "ja-rJP-w411dp-h2400dp-mdpi")
    fun theMonthsAreReadAsJapaneseSaysThem() = assertMonthsRead(
        "歩数" to "一日あたり 9,803 歩",
        "階数" to "一日あたり 9,803.0 階",
        "ランニング" to "一か月あたり 9.8 キロメートル",
        "運動量" to "一週間あたり 9,803 分",
    )

    @Test
    @Config(qualifiers = "ko-rKR-w411dp-h2400dp-mdpi")
    fun theMonthsAreReadAsKoreanSaysThem() = assertMonthsRead(
        "걸음 수" to "하루 9,803걸음",
        "오른 층수" to "하루 9,803.0층",
        "러닝" to "한 달 9.8킬로미터",
        "강도 운동" to "일주일에 9,803분",
    )

    /** What the marked month says after the choice of each name. */
    private fun assertMonthsRead(vararg values: Pair<String, String>) {
        show { OwnMonthsCard(MeSamples.months) }
        values.forEach { (choice, value) ->
            compose.onNodeWithText(choice).performClick()
            compose.waitForIdle()
            val state = SemanticsMatcher("the state ends with $value") {
                it.config.getOrNull(SemanticsProperties.StateDescription)
                    ?.endsWith(value) == true
            }
            compose.onAllNodes(state, useUnmergedTree = true).assertCountEquals(1)
        }
    }

    /** The switch changes the words and the dots, never the size of the card. */
    @Test
    fun everyChoiceKeepsTheHeightOfTheCard() {
        show { Box(Modifier.testTag("card")) { OwnMonthsCard(MeSamples.months) } }
        val heights = listOf("Steps", "Floors", "Running", "Intensity").map { choice ->
            compose.onNodeWithText(choice).performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("card").fetchSemanticsNode().size.height
        }
        assertEquals("$heights", 1, heights.toSet().size)
    }

    /** A tap anywhere in the plot takes the nearest dot. */
    @Test
    fun aTapOnTheLowestDotNamesItsMonth() {
        show { OwnMonthsCard(MeSamples.months) }
        val card = compose.onNode(
            hasContentDescription("You among your own months", substring = true),
            useUnmergedTree = true,
        )
        // The plot stands over the axis and the line that explains it.
        card.performTouchInput { click(Offset(2f, height - 70f)) }
        compose.waitForIdle()
        val lowest = MeSamples.months.series.first().dots.minBy { it.value }
        val state = card.fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertTrue(state, state.endsWith("${Format.integer(lowest.value)} steps a day"))
    }

    @Test
    fun theStepsOfTheFirstWeeksAreReadOnce() {
        val card = show { StepsHeroCard(MeSamples.average(6_421.0), open) }.single()
        assertEquals("Steps, 6,421 a day, average of 28 full days", card.talkBackText())
        card.click()
        assertEquals(listOf(DetailMetric.Steps to DetailRange.D30), opened)
    }

    /** The average is a phrase of the language, not the number with the "/日" behind it. */
    @Test
    @Config(qualifiers = "ja-rJP-w411dp-h2400dp-mdpi")
    fun theStepsOfTheFirstWeeksAreReadAsJapaneseSaysIt() {
        val card = show { StepsHeroCard(MeSamples.average(6_421.0), open) }.single()
        val spoken = card.talkBackText()
        assertTrue(spoken, spoken.startsWith("歩数、一日あたり 6,421、"))
    }

    @Test
    fun theWeightIsReadWithItsDay() {
        val weight = WeightModel(78.3, 18.2, LocalDate.of(2026, 11, 30), outOfDate = false)
        val row = show { WeightRow(weight, MeSamples.today, onOpen = {}) }.single()
        assertEquals(
            "Weight, 78.3 kilograms, Last weigh-in November 30, Body fat 18.2%",
            row.talkBackText(),
        )
    }

    /**
     * Every metric opens its own detail, and reads its latest value in words where there is one.
     */
    @Test
    fun everyMetricIsOneRowThatOpensItsDetail() {
        val yesterday = MeSamples.today.minusDays(1)
        val state = AllMetricsUiState(
            MeSamples.today,
            mapOf(
                DetailMetric.HeartRate to MetricReading(52.0, yesterday),
                DetailMetric.Vo2Max to MetricReading(48.0, LocalDate.of(2025, 9, 28)),
            ),
        )
        val rows = show {
            Column {
                AllMetrics.groups(showWeight = true).forEach { (topic, inTopic) ->
                    TopicCard(topic, inTopic, state) { opened += it to DetailRange.D30 }
                }
            }
        }
        rows.forEach { it.click() }
        val metrics = opened.map { it.first }
        assertEquals(DetailMetric.entries.toSet(), metrics.toSet())
        assertEquals(DetailMetric.entries.size, rows.size)
        val spoken = rows.map { it.talkBackText() }
        assertEquals(
            "Heart rate, 52 beats per minute, Resting heart rate, yesterday",
            spoken[metrics.indexOf(DetailMetric.HeartRate)],
        )
        assertEquals(
            "VO2max, 48 millilitres per kilogram per minute, September 28, 2025",
            spoken[metrics.indexOf(DetailMetric.Vo2Max)],
        )
    }
}
