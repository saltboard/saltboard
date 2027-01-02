// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DayCalories
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.stopsInside
import io.github.saltboard.testing.talkBackText
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads on Today's cards (#278): each card, tile and row once, with units in words
 * and nothing the card shows left out, and each still opens its detail. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class TodayCardsTalkBackTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-GB")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<DetailMetric>()

    private val afternoon = PairDay(isToday = true, now = LocalTime.of(15, 42))

    private val bodyBattery = BodyBatteryModel(
        level = 64,
        levelAt = 14 + 10 / 60.0,
        high = 88,
        highAt = 6.0,
        low = 31,
        lowAt = 11.5,
        charged = 60,
        drained = 45,
    )

    @Test
    fun theStepsAndTheDistanceAreReadOnceAndOpenTheirOwnMetric() {
        val steps = StepsModel(count = 8_412, goal = 10_000, distanceMeters = 6_400.0)
        val (card, distance) = show { StepsCard(steps, onOpen = { opened += it }) }
        val own = card.config[SemanticsProperties.ContentDescription].single()
        assertEquals("Steps, 8,412 of 10,000", own)
        // Nothing else of the card is read but the distance, a stop of its own.
        card.assertReadsOnly("Steps, 8,412 of 10,000, 6.4 kilometers on foot")
        distance.assertReadsOnly("6.4 kilometers on foot")
        assertTrue("${distance.size}", distance.size.height >= 48)
        listOf(card, distance).forEach { it.click() }
        assertEquals(listOf(DetailMetric.Steps, DetailMetric.Distance), opened)
    }

    /** A day without a distance has nothing to open. */
    @Test
    fun aDayWithoutADistanceHasOneStop() {
        val card = show { StepsCard(StepsModel(0, 10_000, 0.0), onOpen = {}) }.single()
        card.assertReadsOnly("Steps, 0 of 10,000")
    }

    @Test
    fun aGoalThatIsMetAndAZeroThatIsNotSyncedAreSaid() {
        val cards = show {
            Column {
                StepsCard(StepsModel(10_412, 10_000, null), onOpen = {})
                StepsCard(StepsModel(300, null, null), onOpen = {}, syncing = true)
                StepsCard(
                    StepsModel(0, 10_000, 0.0),
                    onOpen = {},
                    missing = MissingReason.NotSynced,
                    zeroDay = true,
                )
            }
        }
        assertEquals(
            listOf(
                "Steps, 10,412 of 10,000, Goal of 10,000 met",
                "Steps, 300, Steps still syncing",
                "Steps, 0 of 10,000. Not synced yet.",
            ),
            cards.map { it.talkBackText() },
        )
    }

    @Test
    fun theEnergyTilesReadTheTimeAndTheGoal() {
        val intensity = IntensityModel(minutes = 90, goal = 150, isWeekly = true)
        val tiles = show {
            EnergyAndIntensityRow(
                bodyBattery,
                intensity,
                afternoon,
                MissingReason.NotSynced,
                onOpen = { opened += it },
            )
        }
        val spoken = listOf(
            "Body Battery, 64, at 14:10, energy, of 100, highest 88, lowest 31",
            "Intensity, 90 of 150, active minutes this week",
        )
        assertEquals(spoken, tiles.map { it.talkBackText() })
        tiles.zip(spoken).forEach { (tile, text) -> tile.assertReadsOnly(text) }
        tiles.forEach { it.click() }
        assertEquals(listOf(DetailMetric.BodyBattery, DetailMetric.Intensity), opened)
    }

    /** "now" only while it is; the level of a day that is over says so; no time, no claim. */
    @Test
    fun theLevelSaysWhenItWasMeasured() {
        val days = listOf(
            bodyBattery to PairDay(isToday = true, now = LocalTime.of(14, 40)),
            bodyBattery to PairDay(isToday = true, now = LocalTime.of(14, 41)),
            bodyBattery.copy(levelAt = null) to afternoon,
            bodyBattery.copy(levelAt = 24.0) to afternoon.copy(isToday = false),
        )
        val tiles = show {
            Column {
                days.forEach { (model, day) ->
                    val intensity = IntensityModel(null, 150, isWeekly = true)
                    EnergyAndIntensityRow(model, intensity, day, MissingReason.NoReading, {})
                }
            }
        }.map { it.talkBackText() }.filter { it.startsWith("Body Battery") }
        assertEquals(
            listOf("now", "at 14:10", "energy", "end of day"),
            tiles.map { it.split(", ")[2] },
        )
    }

    @Test
    fun theCaloriesReadBothPartsOnce() {
        val calories = DayCalories(total = 2_087, active = 487, resting = 1_600)
        val card = show { CaloriesCard(calories, onOpen = { opened += it }) }.single()
        card.assertReadsOnly("Calories so far, 2,087 kilocalories: 487 active, 1,600 resting")
        card.click()
        assertEquals(listOf(DetailMetric.Calories), opened)
    }

    @Test
    fun theVitalsTilesReadTheirUnitsInWords() {
        val vitals = VitalsModel(
            restingHr = 52,
            restingHrTrend = Trend(TrendDirection.Down, -3.0),
            hrv = HrvTile(
                lastNight = 42,
                weeklyAvg = 45,
                status = "BALANCED",
                balancedLow = 38,
            ),
            stress = StressTile(
                average = 28,
                band = StressBand.Low,
                restPercent = null,
                lowPercent = null,
                mediumPercent = null,
                highPercent = null,
            ),
        )
        val tiles = show { VitalsRow(vitals, onOpen = { opened += it }) }
        val spoken = listOf(
            "Resting heart rate, 52 beats per minute, 3 below usual",
            "HRV, 42 milliseconds, last night, 7-day average: Balanced",
            "Stress, 28 of 100, Low",
        )
        assertEquals(spoken, tiles.map { it.talkBackText() })
        tiles.zip(spoken).forEach { (tile, text) -> tile.assertReadsOnly(text) }
        tiles.forEach { it.click() }
        assertEquals(
            listOf(DetailMetric.HeartRate, DetailMetric.Hrv, DetailMetric.Stress),
            opened,
        )
    }

    @Test
    fun aVitalsTileNamesTheValueItShows() {
        val vitals = VitalsModel(
            restingHr = null,
            restingHrTrend = null,
            hrv = HrvTile(
                lastNight = null,
                weeklyAvg = 45,
                status = "LOW",
                balancedLow = null,
            ),
            stress = null,
        )
        val tiles = show { VitalsRow(vitals, missing = MissingReason.NotSynced) }
        assertEquals(
            listOf(
                "Resting heart rate, not synced yet",
                "HRV, 45 milliseconds, 7-day average: Low",
                "Stress, not synced yet",
            ),
            tiles.map { it.talkBackText() },
        )
    }

    @Test
    fun anEarlierDayAndAMissingStatusAreSaid() {
        val vitals = VitalsModel(52, null, HrvTile(42, null, null, null), null)
        val tile = show { VitalsRow(vitals, isToday = false) }[1]
        assertEquals(
            "HRV, 42 milliseconds, that night, Building baseline",
            tile.talkBackText(),
        )
    }

    @Test
    fun aTapOnAVitalsTileOpensItsMetric() {
        val vitals = VitalsModel(52, null, null, null)
        val tile = show { VitalsRow(vitals, onOpen = { opened += it }) }.first()
        tile.click()
        assertEquals(listOf(DetailMetric.HeartRate), opened)
    }

    @Test
    fun theSleepCardReadsItsTimesInWordsOnce() {
        val sleep = SleepModel(
            score = 82,
            qualifier = "GOOD",
            sleepSeconds = 26_160,
            deepSeconds = 6_240,
            lightSeconds = 14_100,
            remSeconds = 5_820,
            awakeSeconds = 1_320,
            bedtime = LocalTime.of(23, 38),
            wake = LocalTime.of(7, 19),
        )
        val insight = Insight(InsightRule.R4, shortNights = 3)
        val card = show { SleepCard(sleep, onOpen = { opened += it }, insight = insight) }.single()
        val spoken = card.talkBackText()
        card.assertReadsOnly(spoken)
        listOf(
            "Sleep, 7 hours 16 minutes",
            "Last night: Good 82",
            "Last 7 nights: 3 under 7 hours",
            "Deep 1 hour 44 minutes",
            "Awake 22 minutes",
            "7:19",
        ).forEach { assertTrue("$it: $spoken", it in spoken) }
        assertFalse(spoken, SHORT_DURATION.containsMatchIn(spoken))
        card.click()
        assertEquals(listOf(DetailMetric.Sleep), opened)
    }

    @Test
    fun theChangeAndTheStressAreReadOnce() {
        val model = BodyBatteryStressModel(
            bodyBattery = bodyBattery,
            stress = StressTile(
                average = 28,
                band = StressBand.Low,
                restPercent = 45.0,
                lowPercent = 30.0,
                mediumPercent = 15.0,
                highPercent = 5.0,
            ),
        )
        val tiles = show { ChangeAndStressRow(model, isToday = true, { opened += it }) }
        val spoken = listOf(
            "Body Battery, change today, charged 60, drained 45, High 88 at 06:00, " +
                "Low 31 at 11:30",
            "Stress, so far today, Rest 45%, Low 30%, Medium 15%, High 5%, Not measured 5%",
        )
        assertEquals(spoken, tiles.map { it.talkBackText() })
        tiles.zip(spoken).forEach { (tile, text) -> tile.assertReadsOnly(text) }
        tiles.forEach { it.click() }
        assertEquals(listOf(DetailMetric.BodyBattery, DetailMetric.Stress), opened)
    }

    @Test
    fun theHeartRateIsReadInWords() {
        val hr = HeartRateModel(listOf(0.0, 14.0), listOf(55.0, 82.0), 50, 150, resting = 52)
        val card = show { HeartRateCard(hr, isToday = true, { opened += it }) }.single()
        assertEquals("one stop", emptyList<SemanticsNode>(), card.stopsInside())
        val spoken = card.talkBackText()
        listOf(
            "lowest 50, highest 150 beats per minute",
            "82 beats per minute at 14:00",
        ).forEach { assertTrue("$it: $spoken", it in spoken) }
        val texts = card.exposedTexts()
        assertTrue("$texts", texts.none { "bpm" in it })
        card.click()
        assertEquals(listOf(DetailMetric.HeartRate), opened)
    }

    @Test
    fun aDayWithoutANightIsOneStop() {
        val card = show { NoSleepCard(isToday = true, { opened += it }) }.single()
        assertEquals("one stop", emptyList<SemanticsNode>(), card.stopsInside())
        assertEquals("Sleep, No sleep recorded last night", card.talkBackText())
        card.click()
        assertEquals(listOf(DetailMetric.Sleep), opened)
    }

    @Test
    fun anActivityReadsItsValuesInWordsAndCanBeShared() {
        val row = ActivityRowModel(
            id = 1L,
            name = "Lunch run",
            typeKey = "running",
            group = ActivityGroup.Run,
            start = LocalDateTime.parse("2026-12-05T12:10:00"),
            durationSeconds = 1_835.0,
            distanceMeters = 5_200.0,
            averageHr = 152,
            averageSpeedMps = 5_200.0 / 1_835,
        )
        val did = mutableListOf<String>()
        val actions = ActivityActions(
            open = { did += "open $it" },
            share = { did += "share $it" },
            openDay = { did += "day" },
        )
        val nodes = show { ActivityCard(listOf(row, row.copy(id = 2), row.copy(id = 3)), actions) }
        val spoken = nodes.first().talkBackText()
        nodes.first().assertReadsOnly(spoken)
        listOf(
            "Lunch run, 12:10",
            "30 minutes",
            "5.2 kilometers",
            "Average pace, 5:53 per kilometer",
        ).forEach { assertTrue("$it: $spoken", it in spoken) }
        // Read as the card shows it, in minutes (#354).
        assertFalse(spoken, "seconds" in spoken)
        assertEquals(listOf("Share", "+2 more"), nodes.drop(1).map { it.talkBackText() })
        nodes.forEach { it.click() }
        assertEquals(listOf("open 1", "share 1", "day"), did)
    }

    /** "Max" is the name a person gave, not the short label of a maximum. */
    @Test
    fun theNameOfAnActivityIsReadAsWritten() {
        val row = TodaySamples.activity("running", ActivityGroup.Run).copy(name = "Max")
        val actions = ActivityActions(open = {}, share = {}, openDay = {})
        val spoken = show { ActivityCard(listOf(row), actions) }.first().talkBackText()
        assertTrue(spoken, "Max, " in spoken)
        assertFalse(spoken, "Maximum" in spoken)
    }

    /** Joined sessions are one stop that says how many they are, and open and share as one. */
    @Test
    fun joinedSessionsAreReadAsOneRow() {
        val joined = TodaySamples.activity("wakesurfing", ActivityGroup.WaterSports, id = 7)
        val did = mutableListOf<String>()
        val actions = ActivityActions({ did += "open $it" }, { did += "share $it" }, openDay = {})
        val nodes = show { ActivityCard(listOf(joined.copy(parts = 2)), actions) }
        val spoken = nodes.first().talkBackText()
        assertTrue(spoken, spoken.startsWith("Wakesurf, 2 parts, 12:41"))
        assertEquals(listOf("Share"), nodes.drop(1).map { it.talkBackText() })
        nodes.forEach { it.click() }
        assertEquals(listOf("open 7", "share 7"), did)
    }

    @Test
    fun theQuietRowsAreReadOnceWithTheirUnitsInWords() {
        val rows = show {
            Column {
                Spo2Row(Spo2Model(96, 91), onOpen = { opened += it })
                NewVo2Row(NewVo2Model(48, Vo2Sport.Running), onOpen = { opened += it })
            }
        }
        assertEquals(
            listOf(
                "Blood oxygen (SpO2), 96 percent, lowest 91%",
                "New VO2max estimate, 48 millilitres per kilogram per minute, Running",
            ),
            rows.map { it.talkBackText() },
        )
        rows.forEach { it.click() }
        assertEquals(listOf(DetailMetric.Spo2, DetailMetric.Vo2Max), opened)
    }

    /** A title gets a pause before the body; a question keeps its own mark. */
    @Test
    fun aHintIsReadAsSentences() {
        show {
            Column {
                SaltboardHintCard(
                    "No data yet",
                    "Wear it.",
                    SaltboardRetryIcon,
                    caption = "Refresh.",
                )
                SaltboardHintCard("Why is Sleep empty?", "Nothing came.", SaltboardRetryIcon)
            }
        }
        listOf("No data yet. Wear it. Refresh.", "Why is Sleep empty? Nothing came.").forEach {
            compose.onNode(hasContentDescription(it), useUnmergedTree = true).assertExists()
        }
    }

    /** Shows [content] and returns its tap targets, top to bottom. */
    private fun show(content: @Composable () -> Unit): List<SemanticsNode> {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) { content() }
        }
        return compose.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
    }

    private fun SemanticsNode.click() {
        val action = config.getOrNull(SemanticsActions.OnClick)?.action
        compose.runOnUiThread { checkNotNull(action).invoke() }
    }

    private companion object {
        /** A duration in symbols: "7h 16m", "22m". */
        val SHORT_DURATION = Regex("""\d+[hm]\b""")
    }
}
