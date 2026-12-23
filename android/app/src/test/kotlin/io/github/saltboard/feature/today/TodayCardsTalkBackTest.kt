// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.AppLocale
import io.github.saltboard.core.ui.haptics.SaltboardHaptic
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.exposedTexts
import io.github.saltboard.testing.talkBackText
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What TalkBack reads on Today's cards (#278): each ring, calories group, distance, sleep card,
 * Body Battery and stress half and activity row once, with units in words and nothing the card
 * shows left out, and each still opens its detail. Synthetic values.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    qualifiers = "en-rGB-w411dp-h2400dp-mdpi",
    application = android.app.Application::class,
)
class TodayCardsTalkBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val opened = mutableListOf<DetailMetric>()

    private val played = mutableListOf<HapticFeedbackType>()
    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            played += hapticFeedbackType
        }
    }

    @Before
    fun setUp() {
        AppLocale.load(FakeAppLanguage(system = listOf("en-GB")))
    }

    @After
    fun tearDown() {
        AppLocale.unload()
    }

    @Test
    fun theHeroReadsEachRingTheCaloriesAndTheDistanceOnce() {
        val hero = HeroModel(
            steps = 8_412,
            stepGoal = 10_000,
            intensityMinutes = 90,
            intensityGoal = 150,
            intensityIsWeekly = true,
            bodyBattery = 64,
            distanceMeters = 6_400.0,
            activeKcal = 487,
            calories = CaloriesModel(total = 2_087, active = 487, resting = 1_600),
            bodyBatteryHigh = 88,
            bodyBatteryLow = 31,
        )
        val targets = show { HeroCard(hero, onOpen = { opened += it }) }
        val spoken = listOf(
            "Steps, 8,412 of 10,000",
            "Intensity minutes this week, 90 of 150",
            "Body Battery, 64 now. highest 88, lowest 31",
            "Calories so far, 2,087 kilocalories: 487 active, 1,600 resting",
            "Distance, 6.4 kilometers",
        )
        assertEquals(spoken, targets.map { it.talkBackText() })
        targets.zip(spoken).forEach { (node, text) -> node.assertReadsOnly(text) }
        targets.forEach { it.click() }
        assertEquals(
            listOf(
                DetailMetric.Steps,
                DetailMetric.Intensity,
                DetailMetric.BodyBattery,
                DetailMetric.ActiveKcal,
                DetailMetric.Distance,
            ),
            opened,
        )
    }

    @Test
    fun theVitalsTilesReadTheirUnitsInWords() {
        val vitals = VitalsModel(
            restingHr = 52,
            restingHrTrend = Trend(TrendDirection.Down, -3.0),
            restingHr7DayAvg = 53,
            hrv = HrvTile(
                lastNight = 42,
                weeklyAvg = 45,
                status = "BALANCED",
                balancedLow = 38,
                balancedUpper = 60,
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
            "Resting HR, 52 beats per minute, 3 below usual",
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
            restingHr7DayAvg = null,
            hrv = HrvTile(
                lastNight = null,
                weeklyAvg = 45,
                status = "LOW",
                balancedLow = null,
                balancedUpper = null,
            ),
            stress = null,
        )
        val tiles = show { VitalsRow(vitals, missing = MissingReason.NotSynced) }
        assertEquals(
            listOf(
                "Resting HR, not synced yet",
                "HRV, 45 milliseconds, 7-day average: Low",
                "Stress, not synced yet",
            ),
            tiles.map { it.talkBackText() },
        )
    }

    @Test
    fun anEarlierDayAndAMissingStatusAreSaid() {
        val vitals = VitalsModel(52, null, null, HrvTile(42, null, null, null, null), null)
        val tile = show { VitalsRow(vitals, isToday = false) }[1]
        assertEquals(
            "HRV, 42 milliseconds, that night, Building baseline",
            tile.talkBackText(),
        )
    }

    @Test
    fun aTapOnAVitalsTileClicks() {
        val vitals = VitalsModel(52, null, 53, null, null)
        val tile = show { VitalsRow(vitals, onOpen = { opened += it }) }.first()
        assertEquals(emptyList<HapticFeedbackType>(), played)
        tile.click()
        assertEquals(listOf(SaltboardHaptic.CardTap.type), played)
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
            needMinutes = 430,
        )
        val card = show { SleepCard(sleep, onOpen = { opened += it }) }.single()
        val spoken = card.talkBackText()
        card.assertReadsOnly(spoken)
        listOf(
            "Sleep, 7 hours 16 minutes",
            "Garmin sleep need 7 hours 10 minutes",
            "Deep 1 hour 44 minutes",
            "Awake 22 minutes",
            "7:19",
        ).forEach { assertTrue("$it: $spoken", it in spoken) }
        assertFalse(spoken, SHORT_DURATION.containsMatchIn(spoken))
        card.click()
        assertEquals(listOf(DetailMetric.Sleep), opened)
    }

    @Test
    fun theBodyBatteryHalfReadsItsFiguresOnce() {
        val tile = BodyBatteryTile(
            high = 88,
            low = 31,
            charged = 60,
            drained = 45,
        )
        val model = BodyBatteryStressModel(bodyBattery = tile, stress = null)
        val half = show { BodyBatteryStressCard(model) { opened += it } }.single()
        half.assertReadsOnly("Body Battery & stress, Charged 60, Drained 45, highest 88, lowest 31")
        half.click()
        assertEquals(listOf(DetailMetric.BodyBattery), opened)
    }

    @Test
    fun theStressBarReadsItsLineOnce() {
        val model = BodyBatteryStressModel(
            bodyBattery = null,
            stress = StressTile(
                average = 28,
                band = StressBand.Low,
                restPercent = 50.0,
                lowPercent = 30.0,
                mediumPercent = 15.0,
                highPercent = 5.0,
            ),
        )
        val bar = show { BodyBatteryStressCard(model) { opened += it } }.last()
        bar.assertReadsOnly("Stress: rest 50% · low 30% · medium 15% · high 5%")
        bar.click()
        assertEquals(listOf(DetailMetric.Stress), opened)
    }

    @Test
    fun anActivityRowReadsItsValuesInWords() {
        val row = ActivityRowModel(
            id = 1L,
            name = "Lunch run",
            typeKey = "running",
            group = ActivityGroup.Run,
            start = LocalDateTime.parse("2026-12-05T12:10:00"),
            durationSeconds = 1_835.0,
            distanceMeters = 5_200.0,
            averageHr = 152,
        )
        val ids = mutableListOf<Long>()
        val node = show { ActivitiesCard(listOf(row), onOpenActivity = { ids += it }) }.single()
        val spoken = node.talkBackText()
        listOf(
            "Lunch run",
            "30 minutes 35 seconds",
            "5.2 kilometers",
            "152 beats per minute",
        ).forEach { assertTrue("$it: $spoken", it in spoken) }
        val texts = node.exposedTexts()
        assertTrue("$texts", texts.none { "km" in it || "bpm" in it })
        node.click()
        assertEquals(listOf(1L), ids)
    }

    /** Shows [content] and returns its tap targets, top to bottom. */
    private fun show(content: @Composable () -> Unit): List<SemanticsNode> {
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) { content() }
            }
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
