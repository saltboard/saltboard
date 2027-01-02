// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DayCalories
import io.github.saltboard.testing.ShippedLanguageRule
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.showInWindows
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The cards of Today stay as low as the design draws them, so that the first view of a 411 x 914 dp
 * phone holds the steps, an activity, Body Battery and intensity, calories and the start of the
 * night (docs/ux-home.md section 4). Synthetic values, real fonts, English.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "mdpi", application = android.app.Application::class)
class TodayFirstViewTest {
    private val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(ShippedLanguageRule("en")).around(compose)

    private val surf = TodaySamples.activity("wakesurfing", ActivityGroup.WaterSports)
    private val now = PairDay(isToday = true, now = LocalTime.of(15, 42))
    private val night = TodaySamples.night.copy(
        score = 87,
        qualifier = "GOOD",
        sleepSeconds = 24_180,
        deepSeconds = 4_380,
        lightSeconds = 13_290,
        remSeconds = 6_510,
        awakeSeconds = 1_500,
        wake = LocalTime.of(6, 4),
    )

    /** Each card with its height in the design, dp. */
    private val cards = listOf<Triple<String, Int, @Composable () -> Unit>>(
        Triple("steps", 168) { StepsCard(StepsModel(4_026, 8_000, 3_100.0), onOpen = {}) },
        Triple("activity", 82) {
            ActivityCard(listOf(surf), ActivityActions(open = {}, share = {}, openDay = {}))
        },
        Triple("tiles", 166) {
            val battery = TodaySamples.bodyBattery.copy(level = 55, levelAt = 14.2)
            val intensity = IntensityModel(123, 150, isWeekly = true)
            EnergyAndIntensityRow(battery, intensity, now, MissingReason.NotSynced, onOpen = {})
        },
        Triple("calories", 68) { CaloriesCard(DayCalories(1_337, 211, 1_126), onOpen = {}) },
        Triple("sleep", 183) {
            SleepCard(night, onOpen = {}, insight = Insight(InsightRule.R4, shortNights = 3))
        },
        Triple("heart rate", 223) {
            HeartRateCard(TodaySamples.heartRate, isToday = true, onOpen = {})
        },
        Triple("change and stress", 211) {
            val both = BodyBatteryStressModel(TodaySamples.bodyBattery, TodaySamples.stress)
            ChangeAndStressRow(both, isToday = true, onOpen = {})
        },
        Triple("quiet row", 64) { Spo2Row(Spo2Model(96, 91), onOpen = {}) },
    )

    @Test
    fun noCardIsMuchTallerThanInTheDesign() {
        compose.showInWindows(listOf(WindowSize(PHONE, 1f))) {
            cards.forEach { (name, _, card) -> Box(Modifier.testTag(name)) { card() } }
        }
        val heights = cards.map { (name, design, _) ->
            val height = compose.onNodeWithTag(name).fetchSemanticsNode().size.height
            Triple(name, design, with(compose.density) { height.toDp().value })
        }
        val tooTall = heights.filter { (_, design, height) -> height > design * TOLERANCE }
        assertEquals("$heights", emptyList<Any>(), tooTall)
    }

    private companion object {
        /** Width of the phone the design is drawn for, dp. */
        const val PHONE = 411

        /** How much taller than drawn a card may be. */
        const val TOLERANCE = 1.15
    }
}
