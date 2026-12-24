// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.feature.today.TodayFitTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The strong card of the activity detail and the table of the waves in every language, on phones of
 * 320, 360 and 411 dp and at 100, 130 and 200 % font: no text is cut or broken inside a word.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], application = android.app.Application::class)
class DetailCardsFitTest(language: String) : TodayFitTest(language) {
    private val summary = ActivitySummary(
        distance = 123_400.0,
        duration = 26 * 3_600.0 + 14 * 60 + 5,
        averageMovingSpeed = 2.8,
        maxSpeed = 11.4,
        averageHR = 158.0,
        maxHR = 187.0,
        elevationGain = 1_284.0,
        calories = 4_120.0,
    )

    private val waves = ActivityRuns(
        runs = (1..3).map {
            ActivityRun(
                it,
                distanceMeters = 512.0 * it,
                timerSeconds = 115.0 * it,
                avgSpeed = 5.1,
                maxSpeed = 6.2,
                avgHr = 131.0,
                maxHr = 148,
                calories = 12,
            )
        },
        activeSeconds = 690.0,
        maxSpeed = 6.2,
    )

    private fun ui(type: String, fit: ActivityRuns? = null) = buildActivityDetailUi(
        Activity(activityTypeDTO = ActivityType(typeKey = type), summaryDTO = summary),
        null,
        null,
        fit,
    )

    @Test
    fun theCardsAreWhole() {
        val surf = ui("wakesurfing", waves)
        assertWhole(
            mapOf(
                "run" to { Hero(ui("running")) },
                "swim" to { Hero(ui("open_water_swimming")) },
                "ride" to { Hero(ui("road_biking")) },
                "strength" to { Hero(ui("strength_training")) },
                "surf" to { Hero(surf) },
                "wave" to { Hero(surf, selected = 3) },
                "waves" to { RunsCard(surf.runs!!, Color.Blue, selected = 2) },
            ),
        )
    }

    @Composable
    private fun Hero(ui: ActivityDetailUi, selected: Int? = null) {
        val scopes = ui.scopeSet
        DetailHero(ui, scopes, scopes?.scope(selected), surfArt = true)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
