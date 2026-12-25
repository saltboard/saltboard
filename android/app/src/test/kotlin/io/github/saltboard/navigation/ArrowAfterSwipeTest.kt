// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.RecordingHaptics
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * An arrow tapped while a flick still moves the pages goes one period on from the page the flick is
 * heading for (#378), on every screen with periods, and the tap clicks once. The ‹ of the bar names
 * the period before the shown one, so its name says which period the screen shows.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-ldltr-w411dp-h914dp-mdpi",
)
class ArrowAfterSwipeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = RecordingHaptics()

    @Test
    fun onToday() = check(QaStart())

    @Test
    fun onTheWeeksOfTrends() = check(QaStart(TrendsPeriod.Week))

    @Test
    fun onTheMonthsOfTrends() = check(QaStart(TrendsPeriod.Month))

    @Test
    fun onAMetricDetail() = check(QaStart(), DetailMetric.Steps)

    private fun check(start: QaStart, metric: DetailMetric? = null) {
        open(start, metric)
        // The periods from the current one back, as the arrows reach them one by one.
        val periods = buildList {
            add(shown())
            repeat(3) {
                arrow(PREVIOUS).performClick()
                compose.settle(STEPS)
                add(shown())
            }
        }
        repeat(3) {
            arrow(NEXT).performClick()
            compose.settle(STEPS)
        }
        assertEquals("back at the start", periods[0], shown())

        flickAndTap(older = true, PREVIOUS)
        assertEquals("a flick back, then ‹", periods[2], shown())
        flickAndTap(older = true, NEXT)
        assertEquals("a flick back, then ›", periods[2], shown())
        flickAndTap(older = false, PREVIOUS)
        assertEquals("a flick on, then ‹", periods[2], shown())
        flickAndTap(older = false, NEXT)
        assertEquals("a flick on, then ›", periods[0], shown())
        flickAndTap(older = true, NEXT)
        assertEquals("a flick back from the current period, then ›", periods[0], shown())
    }

    private fun open(start: QaStart, metric: DetailMetric?) {
        val app = SyntheticApp(compose.activity)
        app.applySettings(start)
        val route = metric?.let {
            MetricDetailRoute(it.name, "${app.account.today}", it.defaultRange.name)
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                SaltboardRoot(app.container, route)
            }
        }
        compose.settleUntil(STEPS, "the loaded page") {
            !compose.showsLoading() &&
                compose.onAllNodes(arrowNamed(PREVIOUS)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /** Flicks the pages from the side gutter, beside the charts, and taps [arrow] at once. */
    private fun flickAndTap(older: Boolean, arrow: String) {
        val before = shown()
        compose.onRoot().performTouchInput {
            val gutter = GUTTER_DP * density
            val step = width * 0.3f / FLICK_FRAMES
            down(Offset(if (older) gutter else width - gutter, height / 3f))
            repeat(FLICK_FRAMES) { moveBy(Offset(if (older) step else -step, 0f)) }
            up()
        }
        repeat(MOVING_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        assertEquals("the flick rests already", before, shown())
        haptics.take()
        arrow(arrow).performClick()
        compose.settle(STEPS)
        assertEquals("the tap on $arrow", listOf(HapticFeedbackType.VirtualKey), haptics.take())
    }

    private fun arrow(name: String): SemanticsNodeInteraction = compose.onNode(arrowNamed(name))

    private fun arrowNamed(name: String) =
        hasClickAction() and hasContentDescription(name, substring = true)

    private fun shown(): String = arrow(PREVIOUS).fetchSemanticsNode()
        .config[SemanticsProperties.ContentDescription].single()

    private companion object {
        const val PREVIOUS = "Previous "
        const val NEXT = "Next "
        const val STEPS = 20
        const val GUTTER_DP = 8f
        const val FLICK_FRAMES = 5

        /** Few enough that the pages still move after them. */
        const val MOVING_FRAMES = 3
    }
}
