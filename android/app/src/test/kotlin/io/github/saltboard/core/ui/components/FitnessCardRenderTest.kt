// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Tile
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The shared Fitness card on Robolectric (#107, docs/ux-fitness-metrics.md sections 2.1 and 6):
 * a stale VO2max estimate says "No new estimate since ‹date›" (read with the month spelled out)
 * with the info button in the title row, which opens the water-sports sheet; a recent estimate
 * names its day and has no button. Synthetic values only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp", application = android.app.Application::class)
class FitnessCardRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val estimateDay = LocalDate.parse("2026-09-26")

    private fun string(id: Int, vararg args: Any): String =
        RuntimeEnvironment.getApplication().getString(id, *args)

    private fun show(stale: Boolean) {
        val model = FitnessCardModel(
            vo2 = Vo2Tile(
                estimate = Vo2Estimate(estimateDay, 42.3, 42, Vo2Sport.Running),
                change = null,
                changeDays = 90,
                stale = stale,
            ),
            fitnessAge = FitnessAgeTile(age = 35, actualAge = 40, achievable = null),
        )
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                FitnessCard(model, changeText = { "" }, onOpenVo2Max = {})
            }
        }
    }

    private fun day(skeleton: String) = Format.date(estimateDay, skeleton)

    @Test
    fun aStaleEstimateNamesItsDayAndExplainsWhy() {
        show(stale = true)
        compose.onNodeWithText(
            string(R.string.fitness_vo2_stale, day(DateSkeleton.DAY_MONTH)),
            useUnmergedTree = true,
        ).assertExists()
        val spoken = string(R.string.fitness_vo2_stale, day(DateSkeleton.DAY_MONTH_LONG))
        compose.onNode(hasContentDescription(spoken, substring = true)).assertExists()

        val why = compose.onNodeWithContentDescription(string(R.string.fitness_vo2_stale_why))
        why.assertHasClickAction()
        why.performClick()
        compose.onNodeWithText(string(R.string.fitness_vo2_info)).assertExists()
    }

    @Test
    fun aRecentEstimateNamesItsDayWithoutTheButton() {
        show(stale = false)
        val updated = string(
            R.string.fitness_updated,
            day(DateSkeleton.DAY_MONTH),
            string(R.string.fitness_sport_run),
        )
        compose.onNodeWithText(updated, useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription(string(R.string.fitness_vo2_stale_why))
            .assertDoesNotExist()
    }
}
