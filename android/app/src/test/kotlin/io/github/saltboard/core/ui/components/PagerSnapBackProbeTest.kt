// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Temporary probe for #147: records pager and list state around a snap-back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class PagerSnapBackProbeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var state: PagerState
    private val lists = mutableMapOf<Int, LazyListState>()
    private val log = StringBuilder()
    private val effects = mutableListOf<androidx.compose.foundation.OverscrollEffect>()

    @OptIn(ExperimentalMaterial3Api::class)
    private fun setPager(today: Boolean, reverseLayout: Boolean) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val base = androidx.compose.foundation.LocalOverscrollFactory.current
                val factory = androidx.compose.runtime.remember(base) {
                    object : androidx.compose.foundation.OverscrollFactory {
                        override fun createOverscrollEffect() =
                            base!!.createOverscrollEffect().also { effects += it }

                        override fun equals(other: Any?) = other === this

                        override fun hashCode() = System.identityHashCode(this)
                    }
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.foundation.LocalOverscrollFactory provides factory,
                ) { content(today, reverseLayout) }
            }
        }
        compose.waitForIdle()
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @androidx.compose.runtime.Composable
    private fun content(today: Boolean, reverseLayout: Boolean) {
            run {
                state = rememberPagerState { 5 }
                val pager = @androidx.compose.runtime.Composable {
                    SaltboardHorizontalPager(
                        state = state,
                        modifier = Modifier.fillMaxSize().testTag("pager"),
                        reverseLayout = reverseLayout,
                    ) { page ->
                        val list = rememberLazyListState()
                        lists[page] = list
                        LazyColumn(Modifier.fillMaxSize(), state = list) {
                            items(60) { Box(Modifier.fillMaxWidth().height(80.dp)) }
                        }
                    }
                }
                if (today) {
                    val bar = TopAppBarDefaults.pinnedScrollBehavior()
                    Scaffold(
                        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
                        topBar = { TopAppBar(title = { Text("t") }, scrollBehavior = bar) },
                    ) { padding ->
                        Box(Modifier.padding(padding)) {
                            SaltboardPullToRefreshBox(isRefreshing = false, onRefresh = {}) {
                                pager()
                            }
                        }
                    }
                } else {
                    pager()
                }
            }
    }

    private fun record(step: String) {
        val list = lists[state.currentPage]
        log.append(
            "  $step: page ${state.currentPage} offset ${state.currentPageOffsetFraction} " +
                "scrolling ${state.isScrollInProgress} list ${list?.firstVisibleItemIndex}/" +
                "${list?.firstVisibleItemScrollOffset} listScrolling ${list?.isScrollInProgress} " +
                "overscroll ${effects.map { it.isInProgress }}\n",
        )
    }

    private fun verticalDrag(label: String) {
        compose.onNodeWithTag("pager").performTouchInput { down(center) }
        repeat(8) {
            compose.onNodeWithTag("pager").performTouchInput { moveBy(Offset(0f, -15f)) }
        }
        record("$label moved")
        compose.onNodeWithTag("pager").performTouchInput { up() }
        compose.waitForIdle()
        record("$label up")
    }

    private fun drag(vararg stepsX: Float) {
        compose.onNodeWithTag("pager").performTouchInput {
            down(center)
            stepsX.forEach { moveBy(Offset(it, 0f)) }
            up()
        }
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp-mdpi")
    fun verticalDuringTheSettle() {
        log.append("vertical during the settle\n")
        setPager(today = true, reverseLayout = true)
        drag(*FloatArray(15) { 4f })
        record("released")
        verticalDrag("during settle")
        verticalDrag("second")
        fail(log.toString())
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp-mdpi")
    fun stretchThenBack() {
        log.append("stretch then back\n")
        setPager(today = true, reverseLayout = true)
        // Reversed: page 1 is to the left, a drag to the right moves towards it; left is the end.
        drag(*(FloatArray(8) { -4f } + FloatArray(20) { 4f }))
        compose.waitForIdle()
        record("released")
        verticalDrag("first")
        verticalDrag("second")
        fail(log.toString())
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp-mdpi")
    fun stretchOnly() {
        log.append("stretch only\n")
        setPager(today = true, reverseLayout = true)
        drag(*FloatArray(15) { -4f })
        compose.waitForIdle()
        record("released")
        verticalDrag("first")
        verticalDrag("second")
        fail(log.toString())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun stretchThenBackXxhdpi() {
        log.append("stretch then back xxhdpi\n")
        setPager(today = true, reverseLayout = true)
        drag(*(FloatArray(8) { -10f } + FloatArray(20) { 10f }))
        compose.waitForIdle()
        record("released")
        verticalDrag("first")
        verticalDrag("second")
        fail(log.toString())
    }
}
