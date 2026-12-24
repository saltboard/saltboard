// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.runtime.Composable
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import java.time.LocalDate
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** [TodayFitTest] of the cards from sleep down, as [TodayUpperCardsFitTest]. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class TodayLowerCardsFitTest(language: String) : TodayFitTest(language) {
    private val today = LocalDate.of(2026, 12, 3)
    private val nights = Insight(InsightRule.R4, shortNights = 5)

    @Test
    fun theNightIsWhole() {
        assertWhole(theNight)
        val score = Format.integer(100)
        assertChipHolds("evening", score, ChipCorner)
        assertChipHolds("that night", score, ChipCorner)
        val noScore = RuntimeEnvironment.getApplication().getString(R.string.today_sleep_no_score)
        assertChipHolds("no score", noScore, ChipCorner)
    }

    private val theNight = mapOf<String, @Composable () -> Unit>(
        "evening" to {
            SleepCard(TodaySamples.night, onOpen = {}, showTonight = true, insight = nights)
        },
        "that night" to {
            val poor = TodaySamples.night.copy(qualifier = "EXCELLENT")
            SleepCard(poor, onOpen = {}, isToday = false, insight = Insight(InsightRule.R3))
        },
        "no score" to { SleepCard(TodaySamples.night.copy(score = null), onOpen = {}) },
        "no night" to { NoSleepCard(isToday = true) },
    )

    @Test
    fun theDayAndTheQuietRowsAreWhole() {
        val both = BodyBatteryStressModel(TodaySamples.bodyBattery, TodaySamples.stress)
        val undated = TodaySamples.bodyBattery.copy(highAt = null)
        val weight = WeightModel(
            kg = 178.3,
            bodyFatPercent = 21.4,
            date = today.minusYears(1),
            earlier = true,
            outOfDate = true,
        )
        assertWhole(
            cards = mapOf<String, @Composable () -> Unit>(
                "heart rate" to { HeartRateCard(TodaySamples.heartRate, isToday = true, {}) },
                "change and stress" to { ChangeAndStressRow(both, isToday = true, {}) },
                "past change" to { ChangeAndStressRow(both, isToday = false, {}) },
                "change alone" to {
                    ChangeAndStressRow(BodyBatteryStressModel(undated, null), isToday = true, {})
                },
                "blood oxygen" to { Spo2Row(Spo2Model(100, 100), onOpen = {}) },
                "weight" to { WeightRow(weight, today, onOpen = {}) },
                "fitness" to { FitnessRows(TodaySamples.fitness, onOpen = {}) },
            ),
        )
        assertSideBySide("change and stress", "past change")
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
