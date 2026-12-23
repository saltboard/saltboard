// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.motion

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.haptics.rememberScrollHaptics
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The edge stretch and spring-back of the scrolling chip rows (Activity detail's run chips, the
 * Activities filters) and the pager ([EdgeSpring], android/docs/design.md §2.4, §8), on rows wired
 * as the screens wire them: a drag past either end stretches the row and plays one double click
 * per pull, the release springs it back at once to rest and never past it, also when the chips
 * fit, mirrored in RTL, and "Remove animations" keeps the click but drops the stretch.
 * Robolectric at mdpi: 1 px = 1 dp, a 400 dp row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class EdgeSpringTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = RecordingHaptics()
    private lateinit var spring: EdgeSpring
    private lateinit var scope: CoroutineScope
    private lateinit var list: LazyListState

    /** A filter-style row ([chips] chips of 80 dp) in a `horizontalScroll`. */
    private fun setScrollRow(chips: Int) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    val scroll = rememberScrollState()
                    val edgeHaptics = rememberScrollHaptics(scroll.interactionSource)
                    spring = rememberEdgeSpring(scroll.interactionSource)
                    scope = rememberCoroutineScope()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag(TAG)
                            .edgeSpring(spring, edgeHaptics)
                            .horizontalScroll(scroll, overscrollEffect = null),
                    ) {
                        repeat(chips) { Box(Modifier.width(CHIP_DP.dp).height(40.dp)) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** A run-chip-style `LazyRow` of [chips] chips of 80 dp in [direction]. */
    private fun setLazyRow(chips: Int, direction: LayoutDirection = LayoutDirection.Ltr) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                CompositionLocalProvider(
                    LocalHapticFeedback provides haptics,
                    LocalLayoutDirection provides direction,
                ) {
                    list = rememberLazyListState()
                    val edgeHaptics = rememberScrollHaptics(list.interactionSource)
                    spring = rememberEdgeSpring(list.interactionSource)
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(TAG)
                            .edgeSpring(spring, edgeHaptics),
                        state = list,
                        overscrollEffect = null,
                    ) {
                        items(chips) { Box(Modifier.width(CHIP_DP.dp).height(40.dp)) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /**
     * Touches down, moves the finger [stepPx] per frame for [frames] frames (slowly, no fling) and
     * runs [then] before it lifts; the clock stands still until the finger lifts.
     */
    private fun pull(
        stepPx: Float,
        frames: Int = PULL_FRAMES,
        then: TouchInjectionScope.() -> Unit = {},
    ) {
        compose.onNodeWithTag(TAG).performTouchInput {
            down(center)
            repeat(frames) { moveBy(Offset(stepPx, 0f)) }
            then()
        }
    }

    private fun lift() {
        compose.onNodeWithTag(TAG).performTouchInput { up() }
    }

    private val edgeClicks get() = haptics.played.count { it == HapticFeedbackType.Reject }

    @Test
    fun aRowWhoseChipsFitStretchesBothWaysAndSpringsBack() {
        setScrollRow(chips = 3)
        pull(stepPx = 4f)
        compose.waitForIdle()
        val right = spring.stretch
        assertTrue("no stretch to the right: $right", right > 0f)
        assertTrue("past 6 %: $right", right <= 0.06f * WIDTH_DP)
        lift()
        compose.waitForIdle()
        assertEquals("did not spring back", 0f, spring.stretch, 0f)
        pull(stepPx = -4f)
        compose.waitForIdle()
        assertTrue("no stretch to the left: ${spring.stretch}", spring.stretch < 0f)
        lift()
        compose.waitForIdle()
        assertEquals(0f, spring.stretch, 0f)
        assertEquals("one double click per pull", 2, edgeClicks)
    }

    @Test
    fun anOverflowingRowStretchesOnlyPastItsEnd() {
        setScrollRow(chips = 10)
        // At the start, a finger moving left scrolls the row on: no stretch, no click.
        pull(stepPx = -4f)
        compose.waitForIdle()
        assertEquals(0f, spring.stretch, 0f)
        lift()
        compose.waitForIdle()
        // Back to the start and past it: a stretch and one click.
        pull(stepPx = 8f, frames = 40)
        compose.waitForIdle()
        assertTrue("no stretch past the start: ${spring.stretch}", spring.stretch > 0f)
        lift()
        compose.waitForIdle()
        assertEquals(0f, spring.stretch, 0f)
        assertEquals(1, edgeClicks)
    }

    @Test
    fun aWigglePastTheEndClicksOnceAndDraggingBackTakesTheStretchFirst() {
        setScrollRow(chips = 3)
        pull(stepPx = 4f) {
            // Back by less than the pull: the row stays stretched less, it does not scroll.
            repeat(PULL_FRAMES / 2) { moveBy(Offset(-4f, 0f)) }
        }
        compose.waitForIdle()
        val half = spring.stretch
        assertTrue("the stretch went: $half", half > 0f)
        compose.onNodeWithTag(TAG).performTouchInput {
            repeat(PULL_FRAMES / 2) { moveBy(Offset(4f, 0f)) }
        }
        compose.waitForIdle()
        assertTrue("pulling again did not stretch more", spring.stretch > half)
        lift()
        compose.waitForIdle()
        assertEquals(1, edgeClicks)
    }

    @Test
    fun theReleaseSpringsBackAtOnceAndStopsAtRest() {
        setScrollRow(chips = 3)
        pull(stepPx = 6f)
        compose.waitForIdle()
        val start = spring.stretch
        assertTrue(start > 0f)
        compose.mainClock.autoAdvance = false
        lift()
        val frames = mutableListOf<Float>()
        repeat(RELEASE_FRAMES) {
            compose.mainClock.advanceTimeByFrame()
            frames += spring.stretch
        }
        compose.mainClock.autoAdvance = true
        assertTrue("never below rest: $frames", frames.all { it >= 0f })
        assertTrue("not monotonic: $frames", frames.zipWithNext().all { (a, b) -> b <= a })
        // The fast spatial spring reaches rest within about 100 ms (6 frames); 250 ms is plenty.
        assertEquals("still stretched after 250 ms: $frames", 0f, frames[SETTLED_FRAME], 0f)
        assertTrue("did not start at once: $frames", frames[1] < start)
    }

    /**
     * A fling ends the pull: the spring-back starts and the fling continues at once (a pager
     * settles while the stretch springs back); a fling back into the content only relaxes the
     * stretch, as the platform's does.
     */
    @Test
    fun aFlingStartsTheSpringBackWithoutWaitingForIt() {
        setScrollRow(chips = 3)
        pull(stepPx = 6f)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        var consumed: Velocity? = null
        val fling = scope.launch { consumed = spring.onPreFling(Velocity(-1_000f, 0f)) }
        compose.mainClock.advanceTimeByFrame()
        assertTrue("the fling waited for the spring-back", fling.isCompleted)
        assertTrue("already at rest", spring.stretch > 0f)
        assertEquals(Velocity(-1_000f, 0f), consumed)
        compose.mainClock.autoAdvance = true
        lift()
        compose.waitForIdle()
        assertEquals(0f, spring.stretch, 0f)
    }

    @Test
    fun rightToLeftStretchesPastTheStartOnTheRight() {
        // In Arabic the first chip is on the right; a finger moving right scrolls on.
        setLazyRow(chips = 10, direction = LayoutDirection.Rtl)
        pull(stepPx = 4f)
        compose.waitForIdle()
        assertEquals("scrolling on stretched", 0f, spring.stretch, 0f)
        assertTrue("did not scroll on", list.firstVisibleItemScrollOffset > 0)
        lift()
        compose.waitForIdle()
        // Back to the start and past it: the finger moves left, the stretch grows from the right.
        pull(stepPx = -8f, frames = 40)
        compose.waitForIdle()
        assertTrue("no stretch past the start: ${spring.stretch}", spring.stretch < 0f)
        assertEquals(1f, EdgeStretch.pivotFor(spring.stretch), 0f)
        lift()
        compose.waitForIdle()
        assertEquals(0f, spring.stretch, 0f)
        assertEquals(1, edgeClicks)
    }

    @Test
    fun aLazyRowWhoseChipsFitStretches() {
        setLazyRow(chips = 2)
        pull(stepPx = -4f)
        compose.waitForIdle()
        assertTrue("no stretch: ${spring.stretch}", spring.stretch < 0f)
        lift()
        compose.waitForIdle()
        assertEquals(0f, spring.stretch, 0f)
        assertEquals(1, edgeClicks)
    }

    @Test
    fun removeAnimationsKeepsTheClickWithoutAStretch() {
        val resolver = compose.activity.contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        try {
            setScrollRow(chips = 3)
            pull(stepPx = 4f)
            compose.waitForIdle()
            assertEquals(0f, spring.stretch, 0f)
            lift()
            compose.waitForIdle()
            assertEquals(1, edgeClicks)
        } finally {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        }
    }

    @Test
    fun aChangeOfRemoveAnimationsWhileTheRowIsShownDropsTheStretchAndBringsItBack() {
        val resolver = compose.activity.contentResolver
        val key = Settings.Global.ANIMATOR_DURATION_SCALE
        fun stretchAt(scale: Float): Float {
            Settings.Global.putFloat(resolver, key, scale)
            resolver.notifyChange(Settings.Global.getUriFor(key), null)
            compose.waitForIdle()
            pull(stepPx = 4f)
            compose.waitForIdle()
            val stretch = spring.stretch
            lift()
            compose.waitForIdle()
            return stretch
        }
        setScrollRow(chips = 3)
        try {
            assertTrue("no stretch with animations", stretchAt(1f) > 0f)
            assertEquals("stretch without animations", 0f, stretchAt(0f), 0f)
            assertTrue("no stretch with animations back", stretchAt(1f) > 0f)
        } finally {
            Settings.Global.putFloat(resolver, key, 1f)
        }
    }

    /** Records the feedback the row plays. */
    private class RecordingHaptics : HapticFeedback {
        val played = mutableListOf<HapticFeedbackType>()

        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            played += hapticFeedbackType
        }
    }

    private companion object {
        const val TAG = "row"
        const val WIDTH_DP = 400f
        const val CHIP_DP = 80f
        const val PULL_FRAMES = 20
        const val RELEASE_FRAMES = 20
        const val SETTLED_FRAME = 15
    }
}
