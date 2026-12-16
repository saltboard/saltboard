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

    @OptIn(ExperimentalMaterial3Api::class)
    private fun setPager(today: Boolean, reverseLayout: Boolean) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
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
        compose.waitForIdle()
    }

    private fun record(step: String) {
        val list = lists[state.currentPage]
        log.append(
            "  $step: page ${state.currentPage} offset ${state.currentPageOffsetFraction} " +
                "scrolling ${state.isScrollInProgress} list ${list?.firstVisibleItemIndex}/" +
                "${list?.firstVisibleItemScrollOffset} listScrolling ${list?.isScrollInProgress}\n",
        )
    }

    private fun scenario(name: String, today: Boolean, reverse: Boolean, idle: Boolean) {
        log.append("$name\n")
        setPager(today, reverse)
        val sign = if (reverse) 1f else -1f
        compose.onNodeWithTag("pager").performTouchInput {
            down(center)
            repeat(15) { moveBy(Offset(sign * width * 0.01f, 0f)) }
            up()
        }
        if (idle) compose.waitForIdle()
        record("after snap-back")
        compose.onNodeWithTag("pager").performTouchInput { swipeUp() }
        compose.waitForIdle()
        record("after swipe up")
        compose.onNodeWithTag("pager").performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(1f, -30f)) }
            up()
        }
        compose.waitForIdle()
        record("after finger drag up")
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp-mdpi")
    fun mdpi() {
        scenario("mdpi bare", today = false, reverse = false, idle = true)
        fail(log.toString())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun xxhdpiBare() {
        scenario("xxhdpi bare", today = false, reverse = false, idle = true)
        fail(log.toString())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun xxhdpiToday() {
        scenario("xxhdpi today", today = true, reverse = true, idle = true)
        fail(log.toString())
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp-xxhdpi")
    fun xxhdpiTodayNoIdle() {
        scenario("xxhdpi today no idle", today = true, reverse = true, idle = false)
        fail(log.toString())
    }

    @Test
    @Config(qualifiers = "w400dp-h800dp-mdpi")
    fun mdpiTodayNoIdle() {
        scenario("mdpi today no idle", today = true, reverse = true, idle = false)
        fail(log.toString())
    }
}
