// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.RecordingHaptics
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [SaltboardPeriodPager], the one host of the period screens (Today, Trends, the metric
 * details): page 0 is at the end, so a swipe to the right shows the older page and reports it; a
 * page the screen sets (arrows, picker) is reached on the pager's own spring and reported once; a
 * swipe past the current period stays on it. A page the screen sets while the pages still move is
 * reached, too, and without a click of the pager's own: the tap has had it. With a new series of
 * pages the shown one changes in place.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class SaltboardPeriodPagerTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var page by mutableIntStateOf(0)
    private var pages by mutableIntStateOf(PAGES)
    private var series by mutableStateOf("weeks")
    private val settled = mutableListOf<Int>()
    private val haptics = RecordingHaptics()

    /** Whether the screen's › can be tapped, each time that changes. */
    private val forward = mutableListOf<Boolean>()

    /** Every page composed, by its series and index. */
    private val drawn = mutableListOf<String>()

    private fun setPager() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val heading = rememberPagerHeading()
                val canGoForward = heading.canGoForward(page > 0)
                SideEffect { if (forward.lastOrNull() != canGoForward) forward += canGoForward }
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    SaltboardPeriodPager(
                        page = page,
                        pageCount = pages,
                        onSettle = {
                            settled += it
                            // As the screens do: the period they show is the reported one.
                            page = it
                        },
                        modifier = Modifier.size(400.dp, 200.dp).testTag(TAG),
                        heading = heading,
                        series = series,
                    ) { index ->
                        // What the page keeps while it is composed: which page it was made as.
                        val madeAs = remember { "$series-$index" }
                        drawn += "$series-$index"
                        Box(Modifier.fillMaxSize().testTag("page-$index")) { BasicText(madeAs) }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The page the pager shows: the one whose start is at the pager's start. */
    private fun shownPage(pages: Int = PAGES): Int = restingPages(pages).single()

    /** The page at the pager's start, if any: while the pages move, none is. */
    private fun restingPages(pages: Int): List<Int> = (0 until pages).filter { index ->
        compose.onAllNodesWithTag("page-$index").fetchSemanticsNodes().any { node ->
            // A page the pager composes ahead of a swipe is not placed yet. Its bounds would not do:
            // they are cut at the window, so a page that is still coming in begins there, too.
            node.layoutInfo.isPlaced && abs(node.positionInRoot.x) < 1f
        }
    }

    @Test
    fun aSwipeRightShowsTheOlderPageAndReportsIt() {
        setPager()
        assertEquals(listOf(0), settled)
        compose.onNodeWithTag(TAG).performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(1, shownPage())
        assertEquals(listOf(0, 1), settled)
    }

    @Test
    fun aSwipePastTheCurrentPeriodStaysOnIt() {
        setPager()
        compose.onNodeWithTag(TAG).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(0, shownPage())
        assertEquals(listOf(0), settled)
    }

    @Test
    fun aPageTheScreenSetsIsReachedAndReportedOnce() {
        setPager()
        page = 2
        compose.waitForIdle()
        assertEquals(2, shownPage())
        assertEquals(listOf(0, 2), settled)
        // Further than the animated limit: it jumps there.
        page = PAGES - 1
        compose.waitForIdle()
        assertEquals(PAGES - 1, shownPage())
        assertEquals(listOf(0, 2, PAGES - 1), settled)
    }

    /** The arrow to the newer period, tapped while a swipe to the older one settles. */
    @Test
    fun anArrowDuringASettlingSwipeLeadsToItsPageWithoutAnotherClick() {
        page = 2
        setPager()
        swipeAndTap(dragPx = 160f, page = 1)
        assertEquals(1, shownPage())
        assertEquals(listOf(2, 1), settled)
        assertEquals("after the tap", emptyList<HapticFeedbackType>(), haptics.played)
    }

    /** The same while the pages spring back from a drag too short to change them. */
    @Test
    fun anArrowDuringASnapBackLeadsToItsPageWithoutAClick() {
        setPager()
        swipeAndTap(dragPx = 60f, page = 1, hold = true)
        assertEquals(1, shownPage())
        assertEquals(listOf(0, 1), settled)
        assertEquals("after the tap", emptyList<HapticFeedbackType>(), haptics.played)
    }

    /**
     * Pages dragged past their middle and flicked back: the pager reports the older page when the
     * finger lifts, and the screen naming that page must not take the flick back.
     */
    @Test
    fun aFlickBackFromPastTheMiddleStaysOnItsPage() {
        setPager()
        compose.onNodeWithTag(TAG).performTouchInput {
            down(Offset(width * 0.1f, centerY))
            repeat(DRAG_FRAMES) { moveBy(Offset(width * 0.7f / DRAG_FRAMES, 0f)) }
            repeat(HOLD_FRAMES) { moveBy(Offset.Zero) }
            repeat(FLICK_FRAMES) { moveBy(Offset(-width * 0.04f, 0f)) }
            up()
        }
        compose.waitForIdle()
        assertEquals("reported $settled", 0, shownPage())
        assertEquals("the screen's page", 0, page)
        assertEquals("the page came back", emptyList<HapticFeedbackType>(), haptics.played)
    }

    /** ‹ and at once ›: the pages turn round and end on the first one again. */
    @Test
    fun twoArrowsInARowEndOnTheLastOnesPage() {
        setPager()
        compose.mainClock.autoAdvance = false
        tapArrow(page = 1)
        repeat(SETTLING_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        assertEquals("a page rests still", emptyList<Int>(), restingPages(PAGES))
        tapArrow(page = 0)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(0, shownPage())
        assertEquals(listOf(0), settled)
        assertEquals(emptyList<HapticFeedbackType>(), haptics.played)
    }

    /** A flick lights › when the finger lifts, and it stays lit when the pages come to rest. */
    @Test
    fun theArrowOnLightsOnceForAFlick() {
        setPager()
        compose.onNodeWithTag(TAG).performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(1, page)
        assertEquals(listOf(false, true), forward)
    }

    /** Pages that spring back from a short drag never light › on the current period. */
    @Test
    fun theArrowOnStaysOffWhenThePagesSpringBack() {
        setPager()
        compose.onNodeWithTag(TAG).performTouchInput {
            down(Offset(width * 0.1f, centerY))
            repeat(DRAG_FRAMES) { moveBy(Offset(width * 0.3f / DRAG_FRAMES, 0f)) }
            repeat(HOLD_FRAMES) { moveBy(Offset.Zero) }
            up()
        }
        compose.waitForIdle()
        assertEquals(0, page)
        assertEquals(listOf(false), forward)
    }

    /**
     * The pages spring to an arrow's page, a finger catches them and drags them back: the screen
     * names the page they rest on, not the arrow's.
     */
    @Test
    fun aSpringingPageDraggedBackIsReported() {
        setPager()
        compose.mainClock.autoAdvance = false
        tapArrow(page = 1)
        compose.waitForIdle()
        compose.mainClock.advanceTimeUntil { restingPages(PAGES).isEmpty() }
        val moved = compose.onNodeWithTag("page-0").fetchSemanticsNode().positionInRoot.x
        compose.onNodeWithTag(TAG).performTouchInput {
            // Before the middle the pager itself still counts the old page as the current one.
            assertTrue("caught at $moved of $width", moved < width / 2f)
            down(Offset(width * 0.9f, centerY))
            repeat(DRAG_FRAMES) { moveBy(Offset(-width * 0.8f / DRAG_FRAMES, 0f)) }
            repeat(HOLD_FRAMES) { moveBy(Offset.Zero) }
            up()
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals("the pages", 0, shownPage())
        assertEquals("the screen's page", 0, page)
    }

    /**
     * Drags the pages by [dragPx] towards the older one, resting at the end with [hold], lets go
     * and has the screen set [page] while they still move. [haptics] then holds what the pager
     * played after that.
     */
    private fun swipeAndTap(dragPx: Float, page: Int, hold: Boolean = false) {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(TAG).performTouchInput {
            down(Offset(width * 0.2f, centerY))
            repeat(DRAG_FRAMES) { moveBy(Offset(dragPx / DRAG_FRAMES, 0f)) }
            if (hold) repeat(HOLD_FRAMES) { moveBy(Offset.Zero) }
            up()
        }
        repeat(SETTLING_FRAMES) { compose.mainClock.advanceTimeByFrame() }
        assertEquals("a page rests already", emptyList<Int>(), restingPages(PAGES))
        haptics.take()
        tapArrow(page)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
    }

    private fun tapArrow(page: Int) = compose.runOnUiThread { this.page = page }

    /**
     * Weeks to months and back: the pager stands on the new page in the same frame, without passing
     * others, and the page keeps its composition and its node (TalkBack's focus).
     */
    @Test
    fun aNewSeriesTakesTheShownPagesPlace() {
        page = 7
        setPager()
        val node = compose.onNodeWithTag("page-7").fetchSemanticsNode().id
        settled.clear()
        drawn.clear()
        change("months", page = 2, pages = 4)
        compose.waitForIdle()
        assertEquals(2, shownPage())
        assertEquals(node, compose.onNodeWithTag("page-2").fetchSemanticsNode().id)
        assertEquals("weeks-7", madeAs(2))
        assertEquals(setOf("months-2"), drawn.toSet())
        assertEquals(listOf(2), settled)

        change("weeks", page = 9, pages = PAGES)
        compose.waitForIdle()
        assertEquals(9, shownPage())
        assertEquals(node, compose.onNodeWithTag("page-9").fetchSemanticsNode().id)
        assertEquals(setOf("months-2", "weeks-9"), drawn.toSet())
    }

    /** Also from a page far beyond the end of the new series (an old week to its month). */
    @Test
    fun aNewSeriesTakesThePlaceOfAFarPage() {
        pages = 157
        page = 150
        setPager()
        val node = compose.onNodeWithTag("page-150").fetchSemanticsNode().id
        change("months", page = 34, pages = 37)
        compose.waitForIdle()
        assertEquals(node, compose.onNodeWithTag("page-34").fetchSemanticsNode().id)
        assertEquals(34, shownPage(pages = 37))
    }

    /** The other pages of a new series are its own, also when the shown page's index stays. */
    @Test
    fun theOtherPagesOfANewSeriesAreNew() {
        setPager()
        change("months", page = 0, pages = 4)
        compose.waitForIdle()
        change("weeks", page = 0, pages = PAGES)
        compose.waitForIdle()
        assertEquals("weeks-0", madeAs(0))
        compose.onNodeWithTag(TAG).performTouchInput { swipeRight() }
        compose.waitForIdle()
        assertEquals(1, shownPage())
        assertEquals("weeks-1", madeAs(1))
        compose.onNodeWithTag(TAG).performTouchInput { swipeLeft() }
        compose.waitForIdle()
        assertEquals(0, shownPage())
    }

    /** What page [index] was when it was composed first. */
    private fun madeAs(index: Int): String =
        compose.onNodeWithTag("page-$index").onChild().fetchSemanticsNode()
            .config[SemanticsProperties.Text].single().text

    private fun change(series: String, page: Int, pages: Int) = compose.runOnUiThread {
        this.series = series
        this.page = page
        this.pages = pages
    }

    private companion object {
        const val PAGES = 10
        const val TAG = "pager"
        const val DRAG_FRAMES = 8
        const val HOLD_FRAMES = 10
        const val FLICK_FRAMES = 3

        /** Few enough that the pages still move after them. */
        const val SETTLING_FRAMES = 3
    }
}
