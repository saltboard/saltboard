// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.LocaleRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TalkBack steps through the values of a chart with "Previous point" and "Next point" and reads the
 * text of the marker as the chart's state, in the diverging bars as in the line chart.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ChartStepsTalkBackTest {
    @get:Rule
    val locales = LocaleRule(phone = "en-US")

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun chart(): SemanticsNode =
        compose.onNodeWithContentDescription(CHART).fetchSemanticsNode()

    private fun state() = chart().config.getOrNull(SemanticsProperties.StateDescription)

    private fun actions() = chart().config.getOrNull(SemanticsActions.CustomActions).orEmpty()

    /** Takes the step [label] and returns what TalkBack then reads. */
    private fun step(label: String): String? {
        compose.runOnUiThread { actions().single { it.label == label }.action() }
        compose.waitForIdle()
        return state()
    }

    private fun bar(tooltip: String?, style: DivergingBarStyle = DivergingBarStyle.Muted) =
        DivergingBar(weight = 1.0, value = 1.0, style = style, tooltip = tooltip)

    private fun showBars(bars: () -> List<DivergingBar>) = compose.setContent {
        SaltboardTheme(darkTheme = false, dynamicColor = false) {
            SaltboardDivergingBarChart(
                bars = bars(),
                span = 5.0,
                color = Color.Red,
                upLabel = "faster",
                downLabel = "slower",
                topAxis = "",
                zeroAxis = "",
                bottomAxis = "",
                description = CHART,
            )
        }
    }

    @Test
    fun theLineChartStepsFromEitherEndAndStopsThere() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                SaltboardLineChart(
                    x = listOf(0.0, 1.0, 2.0),
                    y = listOf(4.0, 5.0, 6.0),
                    tooltip = { "value ${it + 1}" },
                    contentDescription = CHART,
                )
            }
        }
        assertSteps("value 1", "value 2", "value 3")
    }

    @Test
    fun theDivergingBarsStepInTheSameWay() {
        val bars = listOf(bar("value 1"), bar("value 2"), bar("value 3"))
        showBars { bars }
        assertSteps("value 1", "value 2", "value 3")
    }

    private fun assertSteps(first: String, second: String, third: String) {
        assertEquals(listOf(PREVIOUS, NEXT), actions().map { it.label })
        assertNull("nothing is chosen yet", state())
        val forward = List(4) { step(NEXT) }
        assertEquals(listOf(first, second, third, third), forward)
        assertEquals(listOf(second, first, first), List(3) { step(PREVIOUS) })
    }

    /** The first step back goes to the newest value. */
    @Test
    fun theFirstStepBackGoesToTheLastBar() {
        showBars { listOf(bar("value 1"), bar("value 2")) }
        assertEquals("value 2", step(PREVIOUS))
    }

    /** A pool rest and a lap without a pace have nothing to read. */
    @Test
    fun barsWithoutAValueAreSteppedOver() {
        showBars {
            listOf(
                bar("rest", DivergingBarStyle.Tick),
                bar("value 1"),
                bar("rest", DivergingBarStyle.Tick),
                bar(null),
                bar("value 2"),
            )
        }
        assertEquals(listOf("value 1", "value 2", "value 2"), List(3) { step(NEXT) })
    }

    @Test
    fun aChartWithoutValuesOffersNoSteps() {
        showBars { listOf(bar("rest", DivergingBarStyle.Tick)) }
        assertEquals(emptyList<String>(), actions().map { it.label })
    }

    /** Other bars, for example of another unit system: the chosen one is read as it is now. */
    @Test
    fun theChosenBarFollowsNewBars() {
        var bars by mutableStateOf(listOf(bar("value 1"), bar("value 2")))
        showBars { bars }
        step(PREVIOUS)
        bars = listOf(bar("one"), bar("two"))
        compose.waitForIdle()
        assertEquals("two", state())
        bars = listOf(bar("one"))
        compose.waitForIdle()
        assertNull(state())
        assertEquals("one", step(NEXT))
    }

    private companion object {
        const val CHART = "the chart"
        const val PREVIOUS = "Previous point"
        const val NEXT = "Next point"
    }
}
