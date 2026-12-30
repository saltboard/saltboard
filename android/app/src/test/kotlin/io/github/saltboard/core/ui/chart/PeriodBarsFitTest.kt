// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.chart

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The numbers of a week as they are drawn, measured in the app's font on the widths of phones. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class PeriodBarsFitTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** Far over, just over, just under and far under the goal, hardly any, today, to come. */
    private val steps = listOf(10_724.0, 8_300.0, 7_900.0, 6_523.0, 300.0, 4_026.0, null)

    /** The thousands separators of the shipped languages. */
    private val separators = listOf(",", ".", "\u00A0", "\u202F", "")

    private fun data(separator: String) = PeriodBarData(
        values = steps,
        labels = List(steps.size) { "M" },
        texts = steps.map { value ->
            value?.toInt()?.toString()?.reversed()?.chunked(3)?.joinToString(separator)?.reversed()
        },
        today = 5,
    )

    /** The plots of a week in the steps card of a window, by the width of the window in dp. */
    private fun plots(
        fontScale: Float = 1f,
        goals: List<Double?> = steps.map { 8_000.0 },
    ): Map<Pair<Int, String>, BarPlot> {
        val plots = mutableMapOf<Pair<Int, String>, BarPlot>()
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(3f, fontScale)) {
                SaltboardTheme(darkTheme = false, dynamicColor = false) {
                    val style = MaterialTheme.typography.labelMedium.tabularNumbers()
                    val measurer = rememberTextMeasurer(cacheSize = 0)
                    val density = LocalDensity.current
                    for (window in WINDOWS) {
                        for (separator in separators) {
                            val data = data(separator)
                            val line = PeriodBarLine(goals)
                            val texts = BarTexts.measure(data, line, style, measurer)
                            plots[window to separator] = with(density) {
                                val card = (window - CARD_MARGINS).dp.toPx()
                                plotOf(data, line, texts, 116.dp, spanOf(texts, card, rtl = false))
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        return plots
    }

    private fun assertClear(name: String, plot: BarPlot) {
        val spots = steps.indices.map { plot.textSpot(it) }
        val shown = spots.count { it != null }
        assertEquals(name, if (plot.showsValues) steps.count { it != null } else 0, shown)
        spots.filterNotNull().zipWithNext()
            .forEach { (a, b) -> assertTrue(name, a.right <= b.left) }
        spots.filterNotNull().forEach { spot ->
            val struck = plot.linePieces(GAP).filter { it.run.y in spot.top..spot.bottom }
            assertTrue(name, struck.none { it.from < spot.right && it.to > spot.left })
        }
        spots.forEachIndexed { i, spot ->
            if (spot != null) {
                val bar = plot.bar(i)!!
                assertTrue(name, spot.left >= bar.left && spot.right <= bar.right)
                assertTrue(name, spot.top >= 0f && spot.bottom <= plot.ground)
            }
        }
    }

    @Test
    fun everyBarHasItsNumberFrom360Dp() {
        for ((key, plot) in plots()) {
            val (window, separator) = key
            val name = "$window dp, separator '$separator'"
            assertClear(name, plot)
            if (window >= 360) assertTrue(name, plot.showsValues)
        }
    }

    /** Goals that change every day, a step up or down beside each number. */
    @Test
    fun changingGoalsLeaveTheNumbersClear() {
        val goals = listOf(10_500.0, 8_100.0, 8_400.0, 2_000.0, 1_500.0, 3_900.0, 3_900.0)
        for ((key, plot) in plots(goals = goals)) assertClear("$key", plot)
    }

    /** No room for five digits: no bar has a number, instead of all but the highest. */
    @Test
    fun largeTextLeavesAllOfThemOut() {
        for ((key, plot) in plots(fontScale = 2f)) {
            assertFalse("$key", plot.showsValues)
            assertClear("$key", plot)
        }
    }

    private companion object {
        /** Between two heights of the line, in px. */
        const val GAP = 4f

        val WINDOWS = listOf(320, 360, 411)

        /** The margins of the page and the padding of the card, at both sides. */
        const val CARD_MARGINS = 64
    }
}
