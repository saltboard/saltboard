// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.SaltboardTheme
import java.time.LocalDate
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
 * Today's Weight card on Robolectric (#107, docs/ux-home.md §5.6): an earlier weigh-in carries
 * "Last weigh-in ‹date›", which TalkBack reads with the month spelled out, the shown day's own
 * weigh-in has no date line, and the date line wraps at 200 % font instead of being cut.
 * Synthetic values only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h800dp", application = android.app.Application::class)
class TodayWeightCardRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.parse("2026-12-12")
    private val earlierDay = LocalDate.parse("2026-12-03")

    private fun string(id: Int, vararg args: Any): String =
        RuntimeEnvironment.getApplication().getString(id, *args)

    private fun lastWeighIn(day: LocalDate, long: Boolean = false) =
        string(R.string.composition_last_weigh_in, Format.weighInDate(day, today, long = long))

    private fun show(weight: WeightModel, fontScale: Float = 1f) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    Box(Modifier.width(360.dp)) { WeightCard(weight, today) }
                }
            }
        }
    }

    private fun weight(date: LocalDate, outOfDate: Boolean = false) = WeightModel(
        kg = 79.6,
        bodyFatPercent = 21.0,
        bmi = null,
        date = date,
        earlier = date.isBefore(today),
        outOfDate = outOfDate,
    )

    @Test
    fun anEarlierWeighInIsDatedAndReadInWords() {
        show(weight(earlierDay))
        compose.onNodeWithText(lastWeighIn(earlierDay), useUnmergedTree = true).assertExists()
        val spoken = lastWeighIn(earlierDay, long = true)
        compose.onNode(hasContentDescription(spoken, substring = true)).assertExists()
    }

    @Test
    fun anOldWeighInFromLastYearNamesItsYear() {
        val lastYear = LocalDate.parse("2025-11-02")
        show(weight(lastYear, outOfDate = true))
        compose.onNodeWithText(lastWeighIn(lastYear), useUnmergedTree = true).assertExists()
        assertTrue("2025" in lastWeighIn(lastYear))
    }

    @Test
    fun theShownDaysOwnWeighInHasNoDateLine() {
        show(weight(today))
        val prefix = string(R.string.composition_last_weigh_in, "").trim()
        compose.onAllNodesWithText(prefix, substring = true, useUnmergedTree = true)
            .assertCountEquals(0)
    }

    @Test
    fun theDateLineWrapsAtDoubleFontSize() {
        show(weight(earlierDay, outOfDate = true), fontScale = 2f)
        val node = compose.onNodeWithText(lastWeighIn(earlierDay), useUnmergedTree = true)
            .fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.first()
        // The whole line is laid out (no line cut off) inside the 360 dp card.
        assertFalse(layout.multiParagraph.didExceedMaxLines)
        assertFalse(layout.isLineEllipsized(layout.lineCount - 1))
        assertTrue(node.boundsInRoot.right <= with(compose.density) { 360.dp.toPx() } + 1f)
    }
}
