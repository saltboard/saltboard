// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A sideways wiggle (the finger moved left and right several times before it lifts) on
 * [SaltboardHorizontalPager] leaves the vertical lists of all its pages scrolling (#147), in the
 * nesting of Today, Week and Month: a Scaffold with a pinned top bar, pull-to-refresh around a
 * reversed pager, a list on every page.
 *
 * At the first page the wiggle pulls past the end (the edge double click says so) and stretches
 * the pager. On a phone a foundation overscroll effect that stayed in progress made the pager take
 * every touch at once, before the touch slop decided its direction, so the lists no longer
 * scrolled up and down on any page. The pager's stretch is its edge spring, a nested scroll
 * connection that never does that, and the pager takes no foundation overscroll effect:
 * [LingeringStretchFactory] stands in for a platform stretch that does not settle, which would
 * lock the lists again if the pager used one. The lists scroll after the wiggle and sideways
 * swipes still work. Robolectric at mdpi: 1 px = 1 dp.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class PagerWiggleScrollLockTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var state: PagerState
    private val haptics = RecordingHaptics()
    private val lists = mutableMapOf<Int, LazyListState>()

    @OptIn(ExperimentalMaterial3Api::class)
    private fun setScreen(
        initialPage: Int = 0,
        reverseLayout: Boolean = true,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val platform = checkNotNull(LocalOverscrollFactory.current)
                CompositionLocalProvider(
                    LocalLayoutDirection provides layoutDirection,
                    LocalHapticFeedback provides haptics,
                    LocalOverscrollFactory provides LingeringStretchFactory(platform),
                ) {
                    val topBar = TopAppBarDefaults.pinnedScrollBehavior()
                    Scaffold(
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(topBar.nestedScrollConnection),
                        topBar = { TopAppBar(title = { Text("Day") }, scrollBehavior = topBar) },
                    ) { padding ->
                        Box(Modifier.padding(padding)) {
                            state = rememberPagerState(initialPage) { PAGES }
                            SaltboardPullToRefreshBox(
                                isRefreshing = false,
                                onRefresh = {},
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                SaltboardHorizontalPager(
                                    state = state,
                                    modifier = Modifier.fillMaxSize().testTag(TAG),
                                    reverseLayout = reverseLayout,
                                ) { page ->
                                    val list = rememberLazyListState()
                                    lists[page] = list
                                    LazyColumn(Modifier.fillMaxSize(), state = list) {
                                        items(ROWS) {
                                            Box(Modifier.fillMaxWidth().height(ROW_DP.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /**
     * Moves the finger [towardsEndPx] per frame (the direction that pulls past the end the pager
     * is on) and back, [CHANGES] direction changes in all, then lifts it while it still moves.
     */
    private fun wiggle(towardsEndPx: Float) {
        compose.onNodeWithTag(TAG).performTouchInput {
            down(center)
            repeat(WIGGLE_FRAMES / 2) { moveBy(Offset(towardsEndPx, 0f)) }
            repeat(CHANGES) { change ->
                val sign = if (change % 2 == 0) -1f else 1f
                repeat(WIGGLE_FRAMES) { moveBy(Offset(sign * towardsEndPx, 0f)) }
            }
            up()
        }
        compose.waitForIdle()
    }

    /** True once a user drag pulled past an end (the edge double click played). */
    private val pulledPastTheEnd: Boolean
        get() = HapticFeedbackType.Reject in haptics.played

    private fun swipe(gesture: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag(TAG).performTouchInput(gesture)
        compose.waitForIdle()
    }

    /** Swipes up and fails with [case] unless the list of the page on screen scrolled. */
    private fun assertScrollsVertically(case: String) {
        val page = state.currentPage
        val list = lists.getValue(page)
        val before = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        compose.onNodeWithTag(TAG).performTouchInput { swipeUp() }
        compose.waitForIdle()
        val after = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        assertTrue(
            "$case: the list of page $page did not scroll up (pulled past the end " +
                "$pulledPastTheEnd, "
                "pager scrolling ${state.isScrollInProgress})",
            after != before,
        )
    }

    @Test
    fun aWiggleAtTheFirstPageLeavesTheListsScrollingOnEveryPage() {
        // Today, Week and Month open on their first page (the newest), on the right in LTR.
        setScreen()
        wiggle(towardsEndPx = -WIGGLE_STEP_PX)
        assertTrue("the wiggle did not pull past the first page", pulledPastTheEnd)
        assertEquals("the wiggle moved the pager on", 0, state.currentPage)
        assertScrollsVertically("the same page")
        // Older pages are on the left in LTR.
        swipe { swipeRight() }
        assertEquals("the swipe to an older page did not move the pager", 1, state.currentPage)
        assertScrollsVertically("an older page")
        swipe { swipeRight() }
        assertEquals("the second swipe did not move the pager", 2, state.currentPage)
        assertScrollsVertically("another older page")
    }

    @Test
    fun aWiggleAtTheFirstPageInRightToLeftLeavesTheListsScrolling() {
        // In Arabic the first page is on the left: pulling past it moves the finger right.
        setScreen(layoutDirection = LayoutDirection.Rtl)
        wiggle(towardsEndPx = WIGGLE_STEP_PX)
        assertTrue("the wiggle did not pull past the first page", pulledPastTheEnd)
        assertScrollsVertically("right to left, the same page")
        swipe { swipeLeft() }
        assertEquals("the swipe to an older page did not move the pager", 1, state.currentPage)
        assertScrollsVertically("right to left, an older page")
    }

    @Test
    fun aWiggleOnAMiddlePageLeavesTheListsScrolling() {
        setScreen(initialPage = 2)
        wiggle(towardsEndPx = -WIGGLE_STEP_PX)
        assertScrollsVertically("a middle page")
        swipe { swipeRight() }
        assertScrollsVertically("the next page")
    }

    @Test
    fun aWiggleAtTheLastPageOfANonReversedPagerLeavesTheListsScrolling() {
        // Share's designs: page 0 on the left; past the last page the finger moves left.
        setScreen(initialPage = PAGES - 1, reverseLayout = false)
        wiggle(towardsEndPx = -WIGGLE_STEP_PX)
        assertTrue("the wiggle did not pull past the last page", pulledPastTheEnd)
        assertScrollsVertically("the last page")
        swipe { swipeRight() }
        assertEquals("the swipe back did not move the pager", PAGES - 2, state.currentPage)
        assertScrollsVertically("the page before")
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
        const val ROWS = 50
        const val ROW_DP = 80f

        /** Finger move per frame (16 ms): 6 px is 375 px/s, below the fling threshold. */
        const val WIGGLE_STEP_PX = 6f

        /** Frames per stroke of the wiggle: 60 px each way. */
        const val WIGGLE_FRAMES = 10

        /** Direction changes before the finger lifts. */
        const val CHANGES = 6
    }
}
