// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardLook
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A page of 100 dp rows in a window of 800 dp with a bar of 80 dp over its end, in both looks:
 * [ClearOfBars] moves a row with the keyboard's focus out from under it, and nothing else moves.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class ClearOfBarsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val list = LazyListState()
    private var taps = 0
    private lateinit var inputMode: InputModeManager

    private fun show(look: SaltboardLook) {
        compose.setContent {
            inputMode = LocalInputModeManager.current
            SaltboardTheme(dynamicColor = false, look = look) {
                CompositionLocalProvider(LocalTabBarInsets provides WindowInsets(bottom = BAR)) {
                    val padding = PaddingValues(top = TOP.dp, bottom = BAR.dp)
                    SaltboardScreenContent(padding) { Rows() }
                }
            }
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Rows() = LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(0.dp).withTranslucentChrome(),
    ) {
        item {
            SidewaysScroll {
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    repeat(CHIPS) {
                        Box(Modifier.testTag("chip$it").clickable {}.size(150.dp, 100.dp))
                    }
                }
            }
        }
        items(ROWS) {
            Box(
                Modifier.testTag("row$it").clickable { taps++ }.fillMaxWidth().height(100.dp),
            )
        }
    }

    private fun focus(tag: String) {
        compose.runOnIdle { inputMode.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.RequestFocus)
        compose.waitForIdle()
    }

    /** Top and bottom of [tag] in the window. */
    private fun place(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().run {
        positionInRoot.y to positionInRoot.y + size.height
    }

    private fun assertFocusClears(look: SaltboardLook) {
        show(look)
        focus(HALF_UNDER)
        assertEquals(HEIGHT - BAR, place(HALF_UNDER).second, SLACK)
        compose.runOnIdle { list.dispatchRawDelta(SCROLL) }
        compose.waitForIdle()
        // The top bar covers the first 10 dp of this one now.
        focus("row1")
        assertEquals(TOP, place("row1").first, SLACK)
    }

    @Test
    fun aFocusedRowIsClearOfTheStandardBar() = assertFocusClears(SaltboardLook.Expressive)

    @Test
    fun aFocusedRowIsClearOfTheTranslucentBars() = assertFocusClears(SaltboardLook.TranslucentBars)

    /** The visible part of a row under the bar can be tapped, and the page stays where it is. */
    @Test
    fun aTapDoesNotMoveThePage() {
        show(SaltboardLook.TranslucentBars)
        val before = place(HALF_UNDER)
        compose.onRoot().performTouchInput {
            down(Offset(center.x, before.first + 5f))
            up()
        }
        compose.waitForIdle()
        assertEquals(1, taps)
        assertEquals(before, place(HALF_UNDER))
    }

    /** The third chip starts in the window and ends outside it: it stops at the window's edge. */
    @Test
    fun aRowOfChipsKeepsThePlatformsRule() {
        show(SaltboardLook.Expressive)
        focus("chip2")
        val chip = compose.onNodeWithTag("chip2").fetchSemanticsNode()
        assertEquals(WIDTH, chip.positionInRoot.x + chip.size.width, SLACK)
    }

    private companion object {
        const val WIDTH = 400f
        const val HEIGHT = 800f
        const val TOP = 50f
        const val BAR = 80
        const val ROWS = 40
        const val CHIPS = 6
        const val SCROLL = 180f
        const val SLACK = 1f

        /** From 650 to 750 dp, below a top bar of 50 dp and 100 dp of chips; the bar is at 720. */
        const val HALF_UNDER = "row5"
    }
}
