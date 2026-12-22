// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessAgeTile
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Tile
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.assertReadsOnly
import io.github.saltboard.testing.talkBackText
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The shared Fitness card on Robolectric (#107, docs/ux-fitness-metrics.md sections 2.1 and 6):
 * a stale VO2max estimate says "No new estimate since ‹date›" (read with the month spelled out)
 * with the info button in the title row, which opens the water-sports sheet; a recent estimate
 * names its day and has no button; a fitness age of an earlier day names its day too, and the
 * date lines wrap at 200 % font. Synthetic values only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp", application = android.app.Application::class)
class FitnessCardRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val estimateDay = LocalDate.parse("2026-09-26")

    private fun string(id: Int, vararg args: Any): String =
        RuntimeEnvironment.getApplication().getString(id, *args)

    private val ageDay = LocalDate.parse("2026-12-01")

    private fun show(
        stale: Boolean,
        ageFrom: LocalDate? = null,
        fontScale: Float = 1f,
        change: Change? = null,
    ) {
        val model = FitnessCardModel(
            vo2 = Vo2Tile(
                estimate = Vo2Estimate(estimateDay, 42.3, 42, Vo2Sport.Running),
                change = change,
                changeDays = 90,
                stale = stale,
            ),
            fitnessAge = FitnessAgeTile(
                age = 35,
                actualAge = 40,
                achievable = null,
                from = ageFrom,
            ),
        )
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.width(360.dp)) {
                        FitnessCard(
                            model,
                            changeText = { value, spoken ->
                                fitnessChangeText(value, DetailRange.D90, spoken)
                            },
                            onOpenVo2Max = {},
                        )
                    }
                }
            }
        }
    }

    private fun day(skeleton: String, date: LocalDate = estimateDay) = Format.date(date, skeleton)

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

    @Test
    fun eachTileIsReadOnceWithItsUnitInWords() {
        show(stale = false)
        val tiles = compose.onAllNodes(
            hasContentDescription("42 millilitres per kilogram per minute", substring = true) or
                hasContentDescription("35 years", substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertEquals(2, tiles.size)
        tiles.forEach { it.assertReadsOnly(it.talkBackText()) }
        // The VO2max tile still opens its detail.
        assertTrue(tiles.first().config.contains(SemanticsActions.OnClick))
    }

    @Test
    fun anIncreaseIsDrawnWithItsArrowAndReadInWords() =
        assertChangeRead(Change(1.7, Direction.Up, Tone.Good), "1.7 higher in 90 days")

    @Test
    fun aDecreaseIsDrawnWithItsArrowAndReadInWords() =
        assertChangeRead(Change(-1.7, Direction.Down, Tone.Attention), "1.7 lower in 90 days")

    /** The tile draws "1.7 in 90 days" next to an arrow, which TalkBack cannot read. */
    private fun assertChangeRead(change: Change, spoken: String) {
        show(stale = false, change = change)
        compose.onNodeWithText("1.7 in 90 days", useUnmergedTree = true).assertExists()
        val tile = compose.onNode(
            hasContentDescription(spoken, substring = true),
            useUnmergedTree = true,
        ).fetchSemanticsNode()
        tile.assertReadsOnly(tile.talkBackText())
    }

    @Test
    fun anEarlierFitnessAgeNamesItsDay() {
        show(stale = false, ageFrom = ageDay)
        val updated = string(R.string.fitness_age_updated, day(DateSkeleton.DAY_MONTH, ageDay))
        compose.onNodeWithText(updated, useUnmergedTree = true).assertExists()
        // TalkBack reads the day with the month spelled out.
        val spoken = string(R.string.fitness_age_updated, day(DateSkeleton.DAY_MONTH_LONG, ageDay))
        compose.onNode(hasContentDescription(spoken, substring = true)).assertExists()
    }

    @Test
    fun theDayOwnFitnessAgeHasNoDate() {
        show(stale = false)
        val updated = string(R.string.fitness_age_updated, day(DateSkeleton.DAY_MONTH, ageDay))
        compose.onNodeWithText(updated, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theFitnessAgeDateLineWrapsAtDoubleFontSize() {
        show(stale = false, ageFrom = ageDay, fontScale = 2f)
        val updated = string(R.string.fitness_age_updated, day(DateSkeleton.DAY_MONTH, ageDay))
        val node = compose.onNodeWithText(updated, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.first()
        // The whole line is laid out (no line cut off) inside the 360 dp card.
        assertFalse(layout.multiParagraph.didExceedMaxLines)
        assertFalse(layout.isLineEllipsized(layout.lineCount - 1))
        assertTrue(node.boundsInRoot.right <= with(compose.density) { 360.dp.toPx() } + 1f)
    }
}
