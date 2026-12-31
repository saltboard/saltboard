// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.R
import io.github.saltboard.qa.QaScroll
import io.github.saltboard.qa.QaScroller
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import io.github.saltboard.testing.wholeBounds
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * A screen opens over a tab and goes back, by the back button and by the back gesture: in every
 * frame the page under it keeps its height, its scroll place and the room at its end, while the tab
 * bar leaves and returns (the page is scrolled to its end, where a change of the room would move
 * it). With each tab bar, on a phone and in a wide window, where the
 * standard one is a rail.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-xhdpi",
)
class TabPageRoomTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theStandardBarLeavesWithoutMovingThePage() = checkPage("use_translucent_bars=off")

    @Test
    fun theTranslucentBarLeavesWithoutMovingThePage() = checkPage("use_translucent_bars=on")

    @Test
    @Config(qualifiers = "en-rUS-w900dp-h1200dp-xhdpi")
    fun theRailLeavesWithoutMovingThePage() = checkPage("use_translucent_bars=off")

    @Test
    @Config(qualifiers = "en-rUS-w900dp-h1200dp-xhdpi")
    fun theTranslucentBarOfAWideWindowLeavesWithoutMovingThePage() =
        checkPage("use_translucent_bars=on")

    private fun checkPage(settings: String) {
        val app = SyntheticApp(compose.activity)
        app.applySettings(QaStart(TopLevelDestination.Me), settings)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container) }
        compose.settleUntil(SETTLE_STEPS, "Me, loaded") {
            compose.shows(string(R.string.today_vitals_rhr)) && !compose.showsLoading()
        }
        QaScroller(compose, compose::settle).scrollTo(QaScroll.End)
        val before = checkNotNull(place())
        assertNotNull("the end of the page is not shown", before.lastText)
        val bar = tabs()
        assertTrue("no tabs", bar.isNotEmpty())

        openSettings(before)
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        assertReturns("back", before, bar)

        openSettings(before)
        val back = compose.activity.onBackPressedDispatcher
        compose.runOnUiThread { back.dispatchOnBackStarted(event(progress = 0f)) }
        for (step in 1..GESTURE_STEPS) {
            compose.runOnUiThread { back.dispatchOnBackProgressed(event(step * 0.1f)) }
            frame()
            place()?.let { assertEquals("gesture, step $step", before, it) }
        }
        assertEquals("under the gesture", before, place())
        compose.runOnUiThread { back.onBackPressed() }
        assertReturns("the gesture", before, bar)
    }

    /** Opens Settings; the page keeps its [place] until it is gone, and then the bar is, too. */
    private fun openSettings(place: Place) {
        compose.onNode(hasContentDescription(string(R.string.settings_title)) and hasClickAction())
            .performClick()
        var frames = 0
        repeat(FRAMES) {
            frame()
            place()?.let {
                assertEquals("opening, frame $frames", place, it)
                frames++
            }
        }
        assertTrue("the page was never seen leaving", frames > 1)
        assertEquals("the page is still there", null, place())
        assertEquals("the bar is still there", emptyList<Rect>(), tabs())
    }

    /** From the first frame [how] shows the page again it is where it was, and so is the [bar]. */
    private fun assertReturns(how: String, place: Place, bar: List<Rect>) {
        repeat(FRAMES) { number ->
            frame()
            place()?.let { assertEquals("$how, frame $number", place, it) }
        }
        assertEquals(how, place, place())
        assertEquals("$how: the bar", bar, tabs())
    }

    /** Where the page's list and its last text stand, down the window (px). */
    private data class Place(
        val top: Float,
        val height: Int,
        val scrolled: Float,
        val scrollEnd: Float,
        val lastText: Float?,
    )

    /** The [Place] of the page of Me; null while it is not composed. */
    private fun place(): Place? {
        val list = compose.onAllNodes(ME_LIST, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .singleOrNull() ?: return null
        val range = list.config[SemanticsProperties.VerticalScrollAxisRange]
        val footer = hasText(string(R.string.today_disclaimer))
        val last = compose.onAllNodes(footer, useUnmergedTree = true).fetchSemanticsNodes()
        return Place(
            top = list.positionInRoot.y,
            height = list.size.height,
            scrolled = range.value(),
            scrollEnd = range.maxValue(),
            lastText = last.singleOrNull()?.positionInRoot?.y,
        )
    }

    private fun tabs(): List<Rect> = compose.onAllNodes(TabLabelChecks.IS_TAB)
        .fetchSemanticsNodes().map(SemanticsNode::wholeBounds)

    /** One frame of the app. */
    private fun frame() {
        ShadowLooper.idleMainLooper(FRAME_MILLIS, TimeUnit.MILLISECONDS)
        compose.mainClock.advanceTimeBy(FRAME_MILLIS)
        compose.waitForIdle()
    }

    private fun event(progress: Float) =
        BackEventCompat(touchX = 0f, touchY = 400f, progress, BackEventCompat.EDGE_LEFT)

    private fun string(id: Int): String = compose.activity.getString(id)

    private companion object {
        const val SETTLE_STEPS = 40
        const val FRAME_MILLIS = 16L

        /** Longer than the slowest spring of a screen change. */
        const val FRAMES = 120
        const val GESTURE_STEPS = 6

        /** The list of Me, by the key of its last item; also when that is not composed. */
        val ME_LIST = SemanticsMatcher("the list of Me") { node ->
            val indexOf = node.config.getOrNull(SemanticsProperties.IndexForKey)
            indexOf != null && indexOf("all-metrics") >= 0
        }
    }
}
