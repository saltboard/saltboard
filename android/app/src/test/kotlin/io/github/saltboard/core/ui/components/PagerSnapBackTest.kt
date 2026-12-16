// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A short sideways drag that snaps back to its page leaves [SaltboardHorizontalPager] exactly on
 * the page and idle, so the vertical list on the page scrolls at once (#147). Robolectric at mdpi:
 * 1 px = 1 dp, a 400 dp page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class PagerSnapBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var state: PagerState
    private lateinit var scope: CoroutineScope
    private lateinit var motion: PagerMotion
    private val lists = mutableMapOf<Int, LazyListState>()

    private fun setPager(initialPage: Int = 0, reverseLayout: Boolean = false) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                state = rememberPagerState(initialPage) { PAGES }
                scope = rememberCoroutineScope()
                motion = rememberPagerMotion()
                SaltboardHorizontalPager(
                    state = state,
                    modifier = Modifier.size(WIDTH_DP.dp, HEIGHT_DP.dp).testTag(TAG),
                    reverseLayout = reverseLayout,
                ) { page ->
                    val list = rememberLazyListState()
                    lists[page] = list
                    LazyColumn(Modifier.fillMaxSize(), state = list) {
                        items(ROWS) { Box(Modifier.fillMaxWidth().height(ROW_DP.dp)) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun describe(): String {
        val fraction = state.currentPageOffsetFraction
        return "page ${state.currentPage}, offset $fraction, scrolling ${state.isScrollInProgress}"
    }

    /**
     * Drags [steps] moves of [stepPx] (px, every 16 ms, so `stepPx * 62.5` px/s) and releases,
     * still moving ([hold] false) or after holding still for 200 ms ([hold] true).
     */
    private fun shortDrag(stepPx: Float, steps: Int, hold: Boolean = false) {
        compose.onNodeWithTag(TAG).performTouchInput {
            down(center)
            repeat(steps) { moveBy(Offset(stepPx, 0f)) }
            if (hold) {
                repeat(HOLD_FRAMES) { moveBy(Offset.Zero) }
            }
            up()
        }
        compose.waitForIdle()
    }

    /** Swipes up on the pager and fails with [case] unless the visible page's list scrolled. */
    private fun assertScrollsVertically(case: String) {
        val before = describe()
        val page = state.currentPage
        compose.onNodeWithTag(TAG).performTouchInput { swipeUp() }
        compose.waitForIdle()
        val list = lists.getValue(page)
        assertTrue(
            "$case: the list did not scroll after the drag ($before)",
            list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 0,
        )
    }

    private fun assertOnThePage(case: String, page: Int) {
        val onPage = state.currentPage == page && state.currentPageOffsetFraction == 0f
        assertTrue(
            "$case: not exactly on page $page (${describe()})",
            onPage && !state.isScrollInProgress,
        )
    }

    @Test
    fun aSnapBackStillMovingAwayFromThePageLeavesVerticalScrolling() {
        setPager()
        // 4 px every 16 ms: 250 px/s towards page 1, below the 400 px/s fling threshold.
        shortDrag(stepPx = -4f, steps = 15)
        assertScrollsVertically("released moving on")
        assertOnThePage("released moving on", 0)
    }

    @Test
    fun aSnapBackReleasedAtRestLeavesVerticalScrolling() {
        setPager()
        shortDrag(stepPx = -4f, steps = 15, hold = true)
        assertScrollsVertically("released at rest")
        assertOnThePage("released at rest", 0)
    }

    @Test
    fun aSnapBackOnAMiddlePageLeavesVerticalScrolling() {
        setPager(initialPage = 2)
        shortDrag(stepPx = 4f, steps = 15)
        assertScrollsVertically("middle page")
        assertOnThePage("middle page", 2)
    }

    @Test
    fun aSnapBackOnAReversedPagerLeavesVerticalScrolling() {
        // Today, Week and Month: page 0 on the right, older pages to the left.
        setPager(reverseLayout = true)
        shortDrag(stepPx = 4f, steps = 15)
        assertScrollsVertically("reversed")
        assertOnThePage("reversed", 0)
    }

    @Test
    fun aPullPastTheFirstPageLeavesVerticalScrolling() {
        setPager()
        shortDrag(stepPx = 4f, steps = 15)
        assertScrollsVertically("edge pull")
        assertOnThePage("edge pull", 0)
    }

    /** A pager left a pixel off its page: shows whether foundation then takes vertical drags. */
    @Test
    fun aPagerOffItsPageByAPixel() {
        setPager(initialPage = 2)
        scope.launch { state.scroll { scrollBy(1f) } }
        compose.waitForIdle()
        assertScrollsVertically("one pixel off")
    }

    /** As [aPagerOffItsPageByAPixel], on the first page. */
    @Test
    fun aPagerOffItsFirstPageByAPixel() {
        setPager()
        scope.launch { state.scroll { scrollBy(1f) } }
        compose.waitForIdle()
        assertScrollsVertically("one pixel off the first page")
    }

    /**
     * Every snap-back settle, from whole and fractional drags, released towards or away from the
     * page or at rest, with and without reduced motion, ends exactly on the page.
     */
    @Test
    fun everySnapBackSettleEndsExactlyOnThePage() {
        setPager(initialPage = 2)
        val reduced = PagerMotion(motion.spec, motion.overshootCapPx, motion.flingThresholdPx, true)
        val failures = listOf(motion, reduced).flatMap { m ->
            listOf(0, 2).flatMap { start ->
                DRAGS.flatMap { drag ->
                    VELOCITIES.mapNotNull { settleOffPage(m, start, drag, it) }
                }
            }
        }
        assertTrue("settles off the page:\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    /**
     * Drags [dragPx] from [start] and releases at [velocity] (px/s) on [m]; describes the result
     * when the settle ends anywhere but exactly on [start].
     */
    private fun settleOffPage(m: PagerMotion, start: Int, dragPx: Float, velocity: Float): String? {
        scope.launch { state.scrollToPage(start) }
        compose.waitForIdle()
        val fling = pagerFlingBehavior(state, m)
        scope.launch {
            state.scroll {
                scrollBy(dragPx)
                with(fling) { performFling(velocity) }
            }
        }
        compose.waitForIdle()
        if (state.currentPage == start && state.currentPageOffsetFraction == 0f) return null
        val case = "reduced ${m.reduceMotion}, page $start, drag $dragPx px, $velocity px/s"
        return "$case: ${describe()}"
    }

    private companion object {
        const val TAG = "pager"
        const val PAGES = 5
        const val WIDTH_DP = 400f
        const val HEIGHT_DP = 400f
        const val ROW_DP = 80f
        const val ROWS = 50
        const val HOLD_FRAMES = 13
        val DRAGS = listOf(20f, 52f, 60.37f, 119.6f, 150f, -20f, -60.37f, -150f)
        val VELOCITIES = listOf(300f, 0f, -300f, 150f, -150f)
    }
}
