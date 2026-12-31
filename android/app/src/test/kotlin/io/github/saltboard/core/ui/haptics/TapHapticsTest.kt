// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.haptics

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.chart.DivergingBar
import io.github.saltboard.core.ui.chart.DivergingBarStyle
import io.github.saltboard.core.ui.chart.SaltboardDivergingBarChart
import io.github.saltboard.core.ui.components.ChoiceChip
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.RecordingHaptics
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * One feedback where a tap changes something, none where it does not (android/docs/design.md §8).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-mdpi",
)
class TapHapticsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = RecordingHaptics()
    private var chosen by mutableIntStateOf(0)

    private fun show(content: @Composable () -> Unit) = compose.setContent {
        CompositionLocalProvider(LocalHapticFeedback provides haptics) {
            SaltboardTheme(darkTheme = false, dynamicColor = false) { Column { content() } }
        }
    }

    private fun tap(text: String): List<HapticFeedbackType> {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
        return haptics.take()
    }

    @Test
    fun aChipTicksWhenTheChoiceChanges() {
        show {
            ChoiceChip(chosen == 0, { chosen = 0 }, { Text("Whole") }, canUndo = false)
            ChoiceChip(chosen == 1, { chosen = 1 - chosen }, { Text("Lap") })
        }
        assertEquals("the chosen one", SILENT, tap("Whole"))
        assertEquals("another one", TICK, tap("Lap"))
        assertEquals("taken back", TICK, tap("Lap"))
        assertEquals(0, chosen)
    }

    @Test
    fun aConnectedButtonTicksWhenTheChoiceChanges() {
        show { ConnectedChoiceRow(listOf(0, 1), chosen, { "Choice $it" }, { chosen = it }) }
        assertEquals(TICK, tap("Choice 1"))
        assertEquals(SILENT, tap("Choice 1"))
    }

    @Test
    fun aPeriodClicksWhenItIsAnotherOne() {
        show {
            val tapPeriod = periodTap { chosen }
            Button({ tapPeriod { chosen = 3 } }) { Text("Pick the third") }
        }
        assertEquals(CLICK, tap("Pick the third"))
        assertEquals(SILENT, tap("Pick the third"))
    }

    /** The laps chart answers a tap like the other charts: a tick for each newly marked bar. */
    @Test
    fun aTapOnABarOfTheLapsTicks() {
        val bars = List(2) { DivergingBar(1.0, 2.0, DivergingBarStyle.Strong, tooltip = "Lap $it") }
        show {
            SaltboardDivergingBarChart(
                bars = bars,
                span = 5.0,
                color = Color.Red,
                upLabel = "faster",
                downLabel = "slower",
                topAxis = "",
                zeroAxis = "",
                bottomAxis = "",
                description = "",
                modifier = Modifier.width(CHART_WIDTH.dp).testTag(CHART),
            )
        }
        fun tapAt(x: Float): List<HapticFeedbackType> {
            compose.onNodeWithTag(CHART).performTouchInput { click(Offset(x, centerY)) }
            compose.mainClock.advanceTimeByFrame()
            return haptics.take()
        }
        // A tap finds its bar where the last draw put it. The tooltip hides after two seconds.
        compose.onNodeWithTag(CHART).captureToImage()
        compose.mainClock.autoAdvance = false
        assertEquals("the first bar", TICK, tapAt(CHART_WIDTH * 0.2f))
        assertEquals("the same bar", SILENT, tapAt(CHART_WIDTH * 0.2f))
        assertEquals("the next bar", TICK, tapAt(CHART_WIDTH * 0.7f))
    }

    private companion object {
        const val CHART = "chart"
        const val CHART_WIDTH = 300f
        val CLICK = listOf(HapticFeedbackType.VirtualKey)
        val TICK = listOf(HapticFeedbackType.SegmentTick)
        val SILENT = emptyList<HapticFeedbackType>()
    }
}
