// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The minimised floating tab bar's touch target (#246): the one tab left is the whole capsule the
 * user sees, 68 × 52 dp (≥ 48 dp both ways, android/docs/design.md "Touch targets"), so a tap
 * anywhere on it, up to its edges, expands the bar; the tab's accessibility bounds are the same
 * capsule. The node's own bounds are asserted, not the touch slop the platform adds around small
 * targets, so the 48 dp hold without it. Expanded, the tabs keep their own size and select as
 * before. Minimised, the tab's click action is labelled "Show all tabs", since a tap expands the
 * bar rather than selecting a tab. Robolectric at mdpi: 1 px = 1 dp, a 400 dp window.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class FloatingTabBarMinimizedTouchTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var expands = 0
    private var selected = TopLevelDestination.Today

    /** The bar, minimised at first when [minimized]; expanding it stays expanded when [stays]. */
    private fun setBar(minimized: Boolean, stays: Boolean) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                var current by remember { mutableStateOf(selected) }
                var small by remember { mutableStateOf(minimized) }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                    FloatingTabBar(
                        current = current,
                        minimized = small,
                        onSelect = {
                            current = it
                            selected = it
                        },
                        onExpand = {
                            expands++
                            if (stays) small = false
                        },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun tabs() =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))

    @Test
    fun theMinimisedTabIsTheWholeCapsule() {
        setBar(minimized = true, stays = false)
        assertEquals(1, tabs().fetchSemanticsNodes().size)
        tabs()[0]
            .assertIsSelected()
            .assertWidthIsEqualTo(CAPSULE_WIDTH)
            .assertHeightIsEqualTo(FloatingTabBarDefaults.MinimizedHeight)
            .assertWidthIsAtLeast(MIN_TOUCH)
            .assertHeightIsAtLeast(MIN_TOUCH)
    }

    /** The click action's label: what TalkBack reads after "double tap to". */
    private fun clickLabel(index: Int): String? =
        tabs().fetchSemanticsNodes()[index].config.getOrNull(SemanticsActions.OnClick)?.label

    @Test
    fun theMinimisedTabSaysItShowsAllTabsAndExpandedTabsDoNot() {
        setBar(minimized = true, stays = true)
        assertEquals(compose.activity.getString(R.string.nav_show_tabs), clickLabel(0))
        tabs()[0].performClick()
        compose.waitForIdle()
        assertEquals(1, expands)
        TopLevelDestination.entries.indices.forEach { assertEquals(null, clickLabel(it)) }
    }

    @Test
    fun aTapAtEachEdgeOfTheCapsuleExpandsTheBar() {
        setBar(minimized = true, stays = false)
        val inside = 1f
        compose.onRoot().performTouchInput {
            val left = SIDE_DP
            val right = SIDE_DP + CAPSULE_WIDTH.value
            val bottom = height - FloatingTabBarDefaults.BottomGap.value
            val top = bottom - FloatingTabBarDefaults.MinimizedHeight.value
            val middleX = (left + right) / 2
            val middleY = (top + bottom) / 2
            click(Offset(left + inside, middleY))
            click(Offset(right - inside, middleY))
            click(Offset(middleX, top + inside))
            click(Offset(middleX, bottom - inside))
        }
        compose.waitForIdle()
        assertEquals(EDGES, expands)
    }

    @Test
    fun aTapExpandsTheBarAndTheTabsThenSelectAsBefore() {
        setBar(minimized = true, stays = true)
        tabs()[0].performClick()
        compose.waitForIdle()
        assertEquals(1, expands)
        val expanded = tabs()
        assertEquals(TopLevelDestination.entries.size, expanded.fetchSemanticsNodes().size)
        // Expanded, each tab keeps its own rectangle inside the bar's inner padding.
        val item = FloatingTabBarDefaults.itemWidth(
            (WIDTH_DP - 2 * SIDE_DP).dp,
            TopLevelDestination.entries.size,
        )
        val inner = FloatingTabBarDefaults.Height - FloatingTabBarDefaults.InnerPadding * 2
        TopLevelDestination.entries.indices.forEach {
            expanded[it].assertWidthIsEqualTo(item).assertHeightIsEqualTo(inner)
        }
        expanded[TopLevelDestination.entries.indexOf(TopLevelDestination.Week)].performClick()
        compose.waitForIdle()
        assertEquals(TopLevelDestination.Week, selected)
        assertEquals(1, expands)
    }

    private companion object {
        const val WIDTH_DP = 400f
        val SIDE_DP = CompactLayout.floatingTabBarSideInsetDp(WIDTH_DP)
        val CAPSULE_WIDTH =
            FloatingTabBarDefaults.MinimizedItemWidth + FloatingTabBarDefaults.InnerPadding * 2
        val MIN_TOUCH = 48.dp
        const val EDGES = 4
    }
}
