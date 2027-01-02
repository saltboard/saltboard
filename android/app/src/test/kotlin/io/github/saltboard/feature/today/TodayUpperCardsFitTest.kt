// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.runtime.Composable
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DayCalories
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.testing.WindowSize
import io.github.saltboard.testing.shippedLanguages
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [TodayFitTest] of the cards down to the calories: with the longest values, with their other
 * lines, and loading in the size of the loaded card.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class TodayUpperCardsFitTest(language: String) : TodayFitTest(language) {
    private val actions = ActivityActions(open = {}, share = {}, openDay = {})
    private val surf = TodaySamples.activity("wakesurfing", ActivityGroup.WaterSports)
    private val swim = TodaySamples.activity("open_water_swimming", ActivityGroup.Swim)
    private val today = PairDay(isToday = true, now = LocalTime.of(15, 42))
    private val pastDay = PairDay(isToday = false, now = LocalTime.of(15, 42))

    @Test
    fun theStepsAndTheActivityAreWhole() {
        assertWhole(stepsAndActivity, stepsLoading)
        // One row on the most common narrow phone too, where the time and the duration may take a
        // line each. With the longest names and numbers the title takes two, or start, duration and
        // distance three, as none of them is ever split.
        val narrow = WindowSize(360, 1f)
        assertLow(narrow, 116, "usual swim", "usual run", "usual surf")
        assertLow(narrow, 144, "swim", "surf alone")
    }

    private fun usual(type: String, group: ActivityGroup) = TodaySamples.activity(type, group).copy(
        start = LocalDateTime.of(2026, 11, 29, 7, 30),
        durationSeconds = 4_292.0,
        distanceMeters = 1_500.0,
    )

    private val stepsAndActivity = mapOf<String, @Composable () -> Unit>(
        "goal met" to { StepsCard(TodaySamples.steps, onOpen = {}) },
        "on the way" to { StepsCard(StepsModel(4_026, 8_000, 3_100.0), onOpen = {}) },
        "a long day" to { StepsCard(StepsModel(45_678, 8_000, 37_200.0), onOpen = {}) },
        "syncing" to { StepsCard(StepsModel(4_026, 8_000, 3_100.0), {}, syncing = true) },
        "no goal" to { StepsCard(StepsModel(0, null, 0.0), onOpen = {}) },
        "missing" to {
            StepsCard(StepsModel(null, 8_000, null), {}, missing = MissingReason.NotLoaded)
        },
        "surf" to {
            val insight = Insight(InsightRule.R8)
            ActivityCard(listOf(surf, swim, surf), actions, insight = insight)
        },
        "swim" to { ActivityCard(listOf(swim), actions) },
        "surf alone" to { ActivityCard(listOf(surf), actions) },
        "usual swim" to {
            ActivityCard(listOf(usual("lap_swimming", ActivityGroup.Swim)), actions)
        },
        "usual run" to {
            val run = usual("running", ActivityGroup.Run)
            ActivityCard(listOf(run.copy(averageSpeedMps = 2.8)), actions)
        },
        "usual surf" to {
            val session = usual("wakesurfing", ActivityGroup.WaterSports)
            ActivityCard(listOf(session.copy(maxSpeedMps = 6.2)), actions)
        },
        "joined" to { ActivityCard(listOf(surf.copy(parts = 3), swim), actions) },
        "latest" to { ActivityCard(listOf(swim), actions, latest = true) },
        "steps" to { StepsCard(StepsModel(8_000, 10_000, 6_000.0), onOpen = {}) },
    )
    private val stepsLoading = mapOf<String, @Composable () -> Unit>("steps" to { StepsSkeleton() })

    @Test
    fun theTilesAndTheCaloriesAreWhole() {
        assertWhole(tilesAndCalories, caloriesLoading)
        assertSideBySide("usual pair", "pair", "past day", "intensity first")
    }

    private val tilesAndCalories = mapOf<String, @Composable () -> Unit>(
        "usual pair" to {
            val battery = TodaySamples.bodyBattery.copy(level = 55)
            Pair(battery, TodaySamples.intensity.copy(minutes = 123), today)
        },
        "pair" to { Pair(TodaySamples.bodyBattery, TodaySamples.intensity, today) },
        "past day" to {
            Pair(
                TodaySamples.bodyBattery.copy(levelAt = 24.0),
                TodaySamples.intensity.copy(isWeekly = false),
                pastDay,
            )
        },
        "missing pair" to {
            Pair(BodyBatteryModel(), TodaySamples.intensity.copy(minutes = null), today)
        },
        "body battery alone" to { Alone(TodayCard.BodyBattery) },
        "intensity alone" to { Alone(TodayCard.Intensity) },
        "intensity first" to {
            EnergyAndIntensityRow(
                TodaySamples.bodyBattery,
                TodaySamples.intensity,
                today,
                MissingReason.NotLoaded,
                onOpen = {},
                cards = listOf(TodayCard.Intensity, TodayCard.BodyBattery),
            )
        },
        "calories" to { CaloriesCard(DayCalories(2_345, 1_234, 1_111), onOpen = {}) },
        "usual calories" to { CaloriesCard(DayCalories(2_087, 487, 1_600), onOpen = {}) },
        "total only" to {
            CaloriesCard(DayCalories(0, null, null), {}, caption = CaloriesCaption.AfterSync)
        },
        "missing calories" to { CaloriesCard(null, onOpen = {}) },
    )
    private val caloriesLoading = mapOf<String, @Composable () -> Unit>(
        "usual calories" to { CaloriesSkeleton() },
    )

    @Composable
    private fun Alone(card: TodayCard) = EnergyAndIntensityRow(
        TodaySamples.bodyBattery,
        TodaySamples.intensity,
        today,
        MissingReason.NotLoaded,
        onOpen = {},
        cards = listOf(card),
    )

    @Composable
    private fun Pair(bodyBattery: BodyBatteryModel, intensity: IntensityModel, day: PairDay) =
        EnergyAndIntensityRow(bodyBattery, intensity, day, MissingReason.NotLoaded, onOpen = {})

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
