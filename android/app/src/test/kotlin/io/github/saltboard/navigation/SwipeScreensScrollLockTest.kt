// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.components.LingeringStretchFactory
import io.github.saltboard.feature.trends.TrendsPeriod
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.RecordingHaptics
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.showsLoading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The whole app on Today, Trends in both lengths and a metric detail with a synthetic account (as
 * the QA screenshots job renders it): after a sideways wiggle on the screen's first page, which
 * pulls past its end, the page's cards still scroll up and down, and so do those of an older page
 * (#147).
 *
 * [LingeringStretchFactory] stands in for a phone's stretch that does not settle, which
 * Robolectric cannot show, and which the pager never takes (`PagerWiggleScrollLockTest` has the
 * details); the edge double click shows that the wiggle pulled past the end. The preview of Share
 * pages through the same pager, over options that scroll in the place of its cards.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-ldltr-w411dp-h891dp-notnight-xxhdpi",
)
class SwipeScreensScrollLockTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = RecordingHaptics()

    /** True once a user drag pulled past an end (the edge double click played). */
    private val pulledPastTheEnd: Boolean
        get() = HapticFeedbackType.Reject in haptics.played

    /** Opens the app on [start], with [metric]'s detail pushed on it when given. */
    private fun open(start: QaStart, metric: DetailMetric? = null) = open(start) { app ->
        metric?.let { MetricDetailRoute(it.name, "${app.account.today}", it.defaultRange.name) }
    }

    private fun open(start: QaStart, routeIn: (SyntheticApp) -> Any?) {
        val app = SyntheticApp(compose.activity)
        app.applySettings(start)
        compose.mainClock.autoAdvance = false
        val route = routeIn(app)
        compose.setContent {
            val platform = checkNotNull(LocalOverscrollFactory.current)
            CompositionLocalProvider(
                LocalOverscrollFactory provides LingeringStretchFactory(platform),
                LocalHapticFeedback provides haptics,
            ) {
                SaltboardRoot(app.container, launchRoute = route)
            }
        }
        settleOnCards(LOAD_STEPS)
    }

    /** Lets the app work until the page shows its cards, loaded and taller than the window. */
    private fun settleOnCards(steps: Int) = compose.settleUntil(steps, "loaded cards to scroll") {
        !compose.showsLoading() && listRanges().any { it > 0f }
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit) {
        compose.onRoot().performTouchInput(gesture)
        compose.settle(GESTURE_STEPS)
    }

    /** How far each vertical list in the window is scrolled (px). */
    private fun listOffsets(): List<Float> =
        scrollOffsets(SemanticsProperties.VerticalScrollAxisRange)

    /** How far each vertical list in the window can scroll (px). */
    private fun listRanges(): List<Float> = compose
        .onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
            useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .map { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() }

    /** How far each horizontal scrollable in the window, the pager included, is scrolled (px). */
    private fun pagerOffsets(): List<Float> =
        scrollOffsets(SemanticsProperties.HorizontalScrollAxisRange)

    private fun scrollOffsets(axis: SemanticsPropertyKey<ScrollAxisRange>): List<Float> = compose
        .onAllNodes(SemanticsMatcher.keyIsDefined(axis), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .map { it.config[axis].value() }

    /** Drags the cards up by a third of the window and fails with [case] unless a list moved. */
    private fun assertScrollsVertically(case: String) {
        val before = listOffsets()
        touch {
            val start = Offset(centerX, height * 0.7f)
            down(start)
            repeat(DRAG_FRAMES) { moveBy(Offset(0f, -height / 3f / DRAG_FRAMES)) }
            repeat(HOLD_FRAMES) { moveBy(Offset.Zero) }
            up()
        }
        val after = listOffsets()
        assertTrue(
            "$case: no list scrolled up (before $before, after $after, " +
                "scroll ranges ${listRanges()}, pulled past the end $pulledPastTheEnd)",
            (after.maxOrNull() ?: 0f) > (before.maxOrNull() ?: 0f),
        )
    }

    /**
     * Moves the finger at a third of the window's height 6 dp per frame towards the newer side
     * (past the first page) and back, six direction changes, and lifts it while it moves.
     */
    private fun wiggle() {
        touch {
            val step = WIGGLE_STEP_DP * density
            down(Offset(centerX, height / 3f))
            repeat(WIGGLE_FRAMES / 2) { moveBy(Offset(-step, 0f)) }
            repeat(CHANGES) { change ->
                val sign = if (change % 2 == 0) 1f else -1f
                repeat(WIGGLE_FRAMES) { moveBy(Offset(sign * step, 0f)) }
            }
            up()
        }
    }

    /**
     * Swipes to the next older page (older pages are on the left) and fails unless it moved. With
     * [inGutter] the finger starts in the page's side gutter, beside the cards: a metric detail's
     * charts take a drag that starts on them (scrubbing), wherever the scrolled list put them.
     */
    private fun swipeToOlderPage(name: String, inGutter: Boolean) {
        val before = pagerOffsets()
        touch {
            val x = if (inGutter) GUTTER_DP * density else width * 0.2f
            down(Offset(x, height / 3f))
            repeat(SWIPE_FRAMES) { moveBy(Offset(width * 0.6f / SWIPE_FRAMES, 0f)) }
            up()
        }
        val after = pagerOffsets()
        assertTrue(
            "$name: the swipe to an older page did not move the pager " +
                "(before $before, after $after)",
            after != before,
        )
        settleOnCards(steps = 0)
    }

    private fun checkScreen(start: QaStart, metric: DetailMetric? = null) {
        open(start, metric)
        val name = metric?.name ?: "$start"
        wiggle()
        assertTrue("$name: the wiggle did not pull past the first page", pulledPastTheEnd)
        assertScrollsVertically("$name, the first page")
        swipeToOlderPage(name, inGutter = metric != null)
        assertScrollsVertically("$name, an older page")
    }

    @Test
    fun todayScrollsAfterAWiggle() = checkScreen(QaStart())

    @Test
    fun weekScrollsAfterAWiggle() = checkScreen(QaStart(TrendsPeriod.Week))

    @Test
    fun monthScrollsAfterAWiggle() = checkScreen(QaStart(TrendsPeriod.Month))

    /**
     * A metric detail pages through the same pager (#142). Sleep's page (the night, the Sleep
     * coach, the History card) is taller than the window, and its stage bar takes no drag.
     */
    @Test
    fun metricDetailScrollsAfterAWiggle() = checkScreen(QaStart(), DetailMetric.Sleep)

    /** On the first and on the last page, the Story and the Post (#195). */
    @Test
    fun shareOptionsScrollAfterADragOfThePreviewSpringsBack() {
        open(QaStart()) { app -> ShareRoute(app.account.activities.first().id) }
        assertScrollsAfterSpringBacks("the Story")
        val story = pagerOffsets()
        dragPreview(-WIGGLE_STEP_DP * 2, WIGGLE_FRAMES * 2)
        assertNotEquals("the Post", story, pagerOffsets())
        assertScrollsAfterSpringBacks("the Post")
    }

    /** Short drags to both sides, let go while they move and held still, each with a scroll. */
    private fun assertScrollsAfterSpringBacks(page: String) {
        val before = pagerOffsets()
        for ((step, hold) in listOf(-SHORT_STEP_DP to 0, SHORT_STEP_DP to HOLD_LONG_FRAMES)) {
            dragPreview(step, SHORT_FRAMES, hold)
            assertEquals("$page: a drag by $step dp springs back", before, pagerOffsets())
            assertScrollsVertically("$page, after a drag by $step dp a frame")
            touch {
                down(Offset(centerX, height * 0.6f))
                repeat(DRAG_FRAMES) { moveBy(Offset(0f, height / 3f / DRAG_FRAMES)) }
                repeat(HOLD_FRAMES) { moveBy(Offset.Zero) }
                up()
            }
            assertEquals("$page: back at the top", 0f, listOffsets().max(), 0f)
        }
    }

    /** Moves the finger on the preview sideways by [stepDp] a frame, then holds it for [hold]. */
    private fun dragPreview(stepDp: Float, frames: Int, hold: Int = 0) = touch {
        down(Offset(centerX, height / 4f))
        repeat(frames) { moveBy(Offset(stepDp * density, 0f)) }
        repeat(hold) { moveBy(Offset.Zero) }
        up()
    }

    private companion object {
        const val LOAD_STEPS = 60
        const val GESTURE_STEPS = 30
        const val WIGGLE_STEP_DP = 6f
        const val WIGGLE_FRAMES = 10
        const val CHANGES = 6
        const val DRAG_FRAMES = 20
        const val HOLD_FRAMES = 3
        const val SWIPE_FRAMES = 10

        /** 60 dp in all, at 250 dp a second: too short and too slow for the next page. */
        const val SHORT_STEP_DP = 4f
        const val SHORT_FRAMES = 15
        const val HOLD_LONG_FRAMES = 13

        /** Inside the 16 dp side gutter of a page, left of its cards. */
        const val GUTTER_DP = 8f
    }
}
