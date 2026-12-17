// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlin.math.max
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * [SaltboardHorizontalPager] on Robolectric (mdpi: 1 px = 1 dp, a 400 dp page): foundation's snap
 * fling stops at the target page even with a bouncy spring, which is why the pager settles with
 * its own fling; that fling and [springToPage] run on the scheme's fast spatial spring, overshoot
 * clearly but at most 3 % / 12 dp and land on the page; a user swipe clicks once per page change,
 * also with TalkBack on (its two-finger swipe reaches the app as a drag), a pull at an end once per
 * gesture, a snap-back not at all, and programmatic moves and accessibility scroll actions are
 * silent (android/docs/design.md §2.4, §8, #160).
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class SaltboardHorizontalPagerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = RecordingHaptics()
    private lateinit var state: PagerState
    private lateinit var scope: CoroutineScope
    private lateinit var motion: PagerMotion
    private lateinit var stockFling: TargetedFlingBehavior

    private fun setPager(reverseLayout: Boolean = false, stock: Boolean = false) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    state = rememberPagerState { PAGES }
                    scope = rememberCoroutineScope()
                    motion = rememberPagerMotion()
                    val modifier = Modifier.size(WIDTH_DP.dp, 200.dp).testTag(TAG)
                    if (stock) {
                        stockFling = PagerDefaults.flingBehavior(
                            state,
                            snapAnimationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        )
                        HorizontalPager(state, modifier, flingBehavior = stockFling) {
                            Box(Modifier.fillMaxSize())
                        }
                    } else {
                        SaltboardHorizontalPager(state, modifier, reverseLayout) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun position() = state.currentPage + state.currentPageOffsetFraction

    /** Runs [move] frame by frame and returns the furthest position (pages) it reached. */
    private fun peakDuring(move: suspend () -> Unit): Float {
        compose.mainClock.autoAdvance = false
        var peak = position()
        val job = scope.launch { move() }
        repeat(FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            peak = max(peak, position())
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertTrue("the move is still running", job.isCompleted)
        return peak
    }

    /** Drags 30 % of a page forward and flings on at 2000 px/s with [fling]. */
    private fun dragAndFling(fling: TargetedFlingBehavior): Float = peakDuring {
        state.scroll {
            scrollBy(0.3f * WIDTH_DP)
            with(fling) { performFling(2000f) }
        }
    }

    @Test
    fun foundationsSnapFlingStopsAtTheTargetWithABouncySpring() {
        setPager(stock = true)
        val peak = dragAndFling(stockFling)
        assertEquals(1f, position(), 0.001f)
        assertTrue("stock snap went past the page: $peak", peak <= 1f + 0.001f)
    }

    @Test
    fun theSettleSpringIsTheSchemesFastSpatialSpring() {
        setPager()
        assertEquals(MotionScheme.expressive().fastSpatialSpec<Float>(), motion.spec)
    }

    @Test
    fun theFlingOvershootsClearlyWithinTheLimitAndLandsOnThePage() {
        setPager()
        val peak = dragAndFling(pagerFlingBehavior(state, motion))
        assertEquals(1f, position(), 0.001f)
        // More than 8 dp: a lively bounce (the default spatial spring gives about 4 dp here).
        assertTrue("overshoot too small: $peak", peak > 1.02f)
        assertTrue("overshoot past 3 %: $peak", peak <= 1.03f + 0.001f)
    }

    /**
     * A fling past the first page (the edge spring takes the pull, the pager is on the page) does
     * not settle: no swing into page 1 and back, which would compose it at the reader's old place.
     */
    @Test
    fun aFlingPastTheFirstPageStaysOnIt() {
        setPager()
        val fling = pagerFlingBehavior(state, motion)
        val peak = peakDuring {
            state.scroll {
                scrollBy(-0.1f * WIDTH_DP)
                with(fling) { performFling(-2000f) }
            }
        }
        assertEquals(0f, position(), 0f)
        assertEquals("swung into page 1", 0f, peak, 0f)
    }

    @Test
    fun arrowsAndThePickerUseTheSameSpringAndAreSilent() {
        setPager()
        val peak = peakDuring { state.springToPage(2, motion) }
        assertEquals(2f, position(), 0.001f)
        assertTrue("no overshoot: $peak", peak > 2.002f)
        assertTrue("overshoot past 12 dp: $peak", peak <= 2f + 12f / WIDTH_DP + 0.001f)
        assertEquals(emptyList<HapticFeedbackType>(), haptics.played)
    }

    @Test
    fun aSwipeChangesThePageWithOneClick() {
        setPager()
        compose.onNodeWithTag(TAG).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(1f, position(), 0.001f)
        assertEquals(listOf(HapticFeedbackType.VirtualKey), haptics.played)
    }

    /**
     * With TalkBack on, its two-finger swipe reaches the app as a one-finger drag: the same one
     * click per page change as without TalkBack (#160).
     */
    @Test
    fun aSwipeWithTalkBackOnClicksOnceAsWithout() {
        val accessibility = compose.activity.getSystemService(AccessibilityManager::class.java)
        shadowOf(accessibility).setEnabled(true)
        shadowOf(accessibility).setTouchExplorationEnabled(true)
        setPager()
        compose.onNodeWithTag(TAG).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(1f, position(), 0.001f)
        assertEquals(listOf(HapticFeedbackType.VirtualKey), haptics.played)
    }

    /**
     * Accessibility scroll actions (TalkBack's scroll actions, Switch Access, Voice Access) move
     * the pager without a finger on it: silent, as arrows and pickers (#160).
     */
    @Test
    fun accessibilityScrollActionsAreSilent() {
        setPager()
        compose.onNodeWithTag(TAG).performScrollToIndex(2)
        compose.waitForIdle()
        assertEquals(2f, position(), 0.001f)
        compose.onNodeWithTag(TAG).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(-WIDTH_DP, 0f)
        }
        compose.waitForIdle()
        assertEquals(1, state.currentPage)
        assertEquals(emptyList<HapticFeedbackType>(), haptics.played)
    }

    @Test
    fun aReversedPagerSwipesTheOtherWay() {
        setPager(reverseLayout = true)
        compose.onNodeWithTag(TAG).performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(1f, position(), 0.001f)
        assertEquals(listOf(HapticFeedbackType.VirtualKey), haptics.played)
    }

    @Test
    fun pullingPastTheFirstPageRejectsOnceAsAWall() {
        setPager()
        compose.onNodeWithTag(TAG).performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(0f, position(), 0.001f)
        assertEquals(listOf(HapticFeedbackType.Reject), haptics.played)
    }

    /**
     * A short drag on the first page that springs back plays nothing and ends the gesture: the
     * settle lands exactly on the page, so a later arrow or picker move stays silent.
     */
    @Test
    fun aSnapBackAtTheFirstPageIsSilentAndEndsTheGesture() {
        setPager()
        compose.onNodeWithTag(TAG).performTouchInput {
            down(center)
            repeat(15) { moveBy(Offset(-4f, 0f)) }
            up()
        }
        compose.waitForIdle()
        assertEquals("snap-back", 0f, position(), 0f)
        scope.launch { state.springToPage(2, motion) }
        compose.waitForIdle()
        assertEquals(2f, position(), 0.001f)
        assertEquals(emptyList<HapticFeedbackType>(), haptics.played)
    }

    /** Records the feedback the pager plays. */
    private class RecordingHaptics : HapticFeedback {
        val played = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            played += hapticFeedbackType
        }
    }

    private companion object {
        const val TAG = "pager"
        const val PAGES = 5
        const val WIDTH_DP = 400f
        const val FRAMES = 120
    }
}
