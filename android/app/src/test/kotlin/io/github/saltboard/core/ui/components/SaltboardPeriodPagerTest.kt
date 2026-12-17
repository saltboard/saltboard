// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [SaltboardPeriodPager], the one host of the period screens (Today, Week, Month, the metric
 * details): page 0 is at the end, so a swipe to the right shows the older page and reports it; a
 * page the screen sets (arrows, picker) is reached on the pager's own spring and reported once; a
 * swipe past the current period stays on it.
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
    private val settled = mutableListOf<Int>()

    private fun setPager() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                SaltboardPeriodPager(
                    page = page,
                    pageCount = PAGES,
                    onSettle = { settled += it },
                    modifier = Modifier.size(400.dp, 200.dp).testTag(TAG),
                ) { index ->
                    Box(Modifier.fillMaxSize().testTag("page-$index"))
                }
            }
        }
        compose.waitForIdle()
    }

    /** The page the pager shows: the one whose start is at the pager's start. */
    private fun shownPage(): Int = (0 until PAGES).single { index ->
        compose.onAllNodesWithTag("page-$index").fetchSemanticsNodes().any { node ->
            abs(node.boundsInRoot.left) < 1f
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

    private companion object {
        const val PAGES = 10
        const val TAG = "pager"
    }
}
