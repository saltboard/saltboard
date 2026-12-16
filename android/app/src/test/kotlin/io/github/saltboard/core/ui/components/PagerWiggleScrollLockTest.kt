// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Diagnostics for #147 (wiggle locks vertical scrolling); temporary. */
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
    private val lists = mutableMapOf<Int, LazyListState>()
    private val effects = mutableListOf<OverscrollEffect>()
    private var generation by mutableIntStateOf(0)
    private var hardware = false
    private var stuckOverscroll = false
    private var startPage = 0

    private val recordingFactory = object : OverscrollFactory {
        var delegate: OverscrollFactory? = null

        override fun createOverscrollEffect(): OverscrollEffect {
            val real = delegate!!.createOverscrollEffect()
            val effect = if (stuckOverscroll) StuckOverscroll(real) else real
            effects += effect
            return effect
        }

        override fun equals(other: Any?): Boolean = other === this

        override fun hashCode(): Int = 1
    }

    private class StuckOverscroll(val real: OverscrollEffect) : OverscrollEffect by real {
        override val isInProgress: Boolean get() = true
    }

    @OptIn(ExperimentalMaterial3Api::class)
    private fun setScreen() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                hardware = LocalView.current.isHardwareAccelerated
                recordingFactory.delegate = recordingFactory.delegate ?: LocalOverscrollFactory.current
                CompositionLocalProvider(LocalOverscrollFactory provides recordingFactory) {
                    key(generation) {
                        val behavior = TopAppBarDefaults.pinnedScrollBehavior()
                        Scaffold(
                            modifier = Modifier
                                .size(400.dp, 800.dp)
                                .nestedScroll(behavior.nestedScrollConnection),
                            topBar = {
                                TopAppBar(title = { Text("Day") }, scrollBehavior = behavior)
                            },
                        ) { padding ->
                            Box(Modifier.padding(padding)) { Content(startPage) }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Content(initialPage: Int) {
        state = rememberPagerState(initialPage) { PAGES }
        SaltboardPullToRefreshBox(
            isRefreshing = false,
            onRefresh = {},
            modifier = Modifier.fillMaxSize(),
        ) {
            SaltboardHorizontalPager(
                state = state,
                modifier = Modifier.fillMaxSize().testTag(TAG),
                reverseLayout = true,
            ) { page ->
                val list = rememberLazyListState()
                lists[page] = list
                LazyColumn(Modifier.fillMaxSize(), state = list) {
                    items(ROWS) { Box(Modifier.fillMaxWidth().height(80.dp)) }
                }
            }
        }
    }

    private fun reset() {
        effects.clear()
        lists.clear()
        generation++
        compose.waitForIdle()
    }

    private fun describe(): String =
        "page ${state.currentPage} off ${state.currentPageOffsetFraction} " +
            "scrolling ${state.isScrollInProgress} " +
            "overscroll ${effects.map { it.isInProgress }}"

    private fun scrolls(): String {
        val page = state.currentPage
        val list = lists.getValue(page)
        val before = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        compose.onNodeWithTag(TAG).performTouchInput { swipeUp() }
        compose.waitForIdle()
        val after = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset
        return if (after != before) "scrolls" else "LOCKED"
    }

    private fun wiggle(steps: List<Pair<Offset, Int>>, hold: Boolean): String {
        compose.onNodeWithTag(TAG).performTouchInput {
            down(center)
            for ((delta, frames) in steps) repeat(frames) { moveBy(delta) }
        }
        val during = describe()
        compose.onNodeWithTag(TAG).performTouchInput {
            if (hold) repeat(HOLD) { moveBy(Offset.Zero) }
            up()
        }
        compose.waitForIdle()
        val after = describe()
        val same = scrolls()
        val sameAfter = describe()
        compose.onNodeWithTag(TAG).performTouchInput { swipeRight() }
        compose.waitForIdle()
        val other = scrolls()
        return "during [$during] after [$after] same $same [$sameAfter] other page " +
            "${state.currentPage} $other [${describe()}]"
    }

    private fun run(): List<String> {
        setScreen()
        val out = mutableListOf("hardware $hardware")
        for (page in listOf(0, 2)) {
            for ((name, pattern) in PATTERNS) {
                for (hold in listOf(false, true)) {
                    startPage = page
                    reset()
                    out += "p$page $name hold $hold: ${wiggle(pattern, hold)}"
                }
            }
        }
        return out
    }

    @Test
    fun diagnoseLegacy() {
        fail("\n" + run().joinToString("\n"))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun diagnoseNative() {
        fail("\n" + run().joinToString("\n"))
    }

    @Test
    fun diagnoseStuckOverscrollMechanism() {
        stuckOverscroll = true
        setScreen()
        val out = mutableListOf<String>()
        out += "before: ${describe()}"
        out += "vertical: ${scrolls()} [${describe()}]"
        compose.onNodeWithTag(TAG).performTouchInput { swipeRight() }
        compose.waitForIdle()
        out += "horizontal: ${describe()}"
        out += "vertical other page: ${scrolls()}"
        fail("\n" + out.joinToString("\n"))
    }

    @Test
    fun diagnoseEnvironment() {
        val out = mutableListOf<String>()
        val loader = javaClass.classLoader!!
        for (name in listOf(
            "androidx.compose.foundation_foundation",
            "androidx.compose.material3_material3",
            "androidx.compose.ui_ui",
        )) {
            val text = loader.getResource("META-INF/$name.version")?.readText()?.trim()
            out += "$name $text"
        }
        out += "animators ${android.animation.ValueAnimator.areAnimatorsEnabled()}"
        var canvasHw: Boolean? = null
        compose.setContent {
            Box(
                Modifier.size(100.dp).drawBehind {
                    canvasHw = drawContext.canvas.nativeCanvas.isHardwareAccelerated
                },
            )
        }
        compose.waitForIdle()
        out += "draw canvas hardware $canvasHw"
        val context = compose.activity
        val edge = android.widget.EdgeEffect(context)
        edge.setSize(400, 400)
        val type = runCatching {
            android.widget.EdgeEffect::class.java.getDeclaredField("mEdgeEffectType")
                .apply { isAccessible = true }.get(edge)
        }.getOrElse { it.toString() }
        out += "edge type $type getType ${runCatching { edge.javaClass.getMethod("getType").invoke(edge) }.getOrNull()}"
        val consumed = edge.onPullDistance(0.1f, 0.5f)
        out += "pull consumed $consumed distance ${edge.distance} finished ${edge.isFinished}"
        edge.onRelease()
        out += "released distance ${edge.distance} finished ${edge.isFinished}"
        fail("\n" + out.joinToString("\n"))
    }

    private companion object {
        const val TAG = "pager"
        const val PAGES = 5
        const val ROWS = 50
        const val HOLD = 13

        fun x(px: Float, frames: Int) = Offset(px, 0f) to frames

        fun xy(px: Float, py: Float, frames: Int) = Offset(px, py) to frames

        val PATTERNS: List<Pair<String, List<Pair<Offset, Int>>>> = listOf(
            "inner" to listOf(x(5f, 10), x(-5f, 5), x(5f, 5), x(-5f, 5), x(5f, 5)),
            "cross end" to listOf(x(6f, 5), x(-6f, 10), x(6f, 10), x(-6f, 10), x(6f, 5)),
            "big" to listOf(x(10f, 8), x(-10f, 16), x(10f, 16), x(-10f, 16), x(10f, 16), x(-10f, 8)),
            "past end" to listOf(x(-6f, 5), x(6f, 3), x(-6f, 3), x(6f, 3), x(-6f, 3)),
            "jitter" to listOf(
                xy(6f, 3f, 5), xy(-6f, -3f, 10), xy(6f, 3f, 10), xy(-6f, -3f, 10), xy(6f, 2f, 5),
            ),
            "fast end" to listOf(x(8f, 6), x(-8f, 12), x(8f, 12), x(-20f, 3)),
            "tiny" to listOf(x(2f, 4), x(-2f, 8), x(2f, 8), x(-2f, 8), x(2f, 8), x(-2f, 4)),
        )
    }
}
