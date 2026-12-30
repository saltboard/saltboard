// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.CompactLayout
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.testing.RecordingHaptics
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A drag along the floating tab bar (docs/translucent-bars.md 2, #115): one `VirtualKey` click for
 * each tab the finger crosses, however slowly it moves, and one `SegmentTick` when it lifts and
 * selects the tab under it. In Arabic the tabs, the drag and the pill are mirrored. Robolectric at
 * mdpi: 1 px = 1 dp, a 400 dp window.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [31],
    application = android.app.Application::class,
    qualifiers = "w400dp-h800dp-mdpi",
)
class FloatingTabBarDragTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val haptics = RecordingHaptics()
    private var selected = TopLevelDestination.Today
    private var primary = 0

    private fun setBar() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    var current by remember { mutableStateOf(selected) }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                        FloatingTabBar(
                            current = current,
                            layout = rememberFloatingTabBarLayout(),
                            onSelect = {
                                current = it
                                selected = it
                            },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** The centre of tab [index] in a root [rootHeight] px high (px). */
    private fun tabCenter(index: Int, rootHeight: Float): Offset {
        val side = CompactLayout.floatingTabBarSideInsetDp(WIDTH_DP)
        val bar = WIDTH_DP - 2 * side
        val item = FloatingTabBarDefaults.itemWidth(bar.dp, TopLevelDestination.entries.size).value
        val x = side + FloatingTabBarDefaults.InnerPadding.value + (index + 0.5f) * item
        val y = rootHeight - FloatingTabBarDefaults.BottomGap.value -
            FloatingTabBarDefaults.MinHeight.value / 2
        return Offset(x, y)
    }

    @Test
    fun aDragClicksOncePerTabCrossedAndTicksOnRelease() {
        setBar()
        compose.onRoot().performTouchInput {
            val from = tabCenter(0, height.toFloat())
            val to = tabCenter(2, height.toFloat())
            down(from)
            // Slowly, 3 px a frame, with pauses: still one click per tab.
            val steps = ((to.x - from.x) / STEP_PX).toInt()
            repeat(steps) {
                moveBy(Offset(STEP_PX, 0f))
                if (it % 10 == 0) moveBy(Offset.Zero)
            }
            up()
        }
        compose.waitForIdle()
        assertEquals(
            listOf(
                HapticFeedbackType.VirtualKey,
                HapticFeedbackType.VirtualKey,
                HapticFeedbackType.SegmentTick,
            ),
            haptics.played,
        )
        assertEquals(TopLevelDestination.entries[2], selected)
    }

    @Test
    fun aTapOnAnotherTabClicksOnceAndOnTheShownOneIsSilent() {
        setBar()
        repeat(2) {
            compose.onRoot().performTouchInput { click(tabCenter(1, height.toFloat())) }
            compose.waitForIdle()
        }
        assertEquals(TopLevelDestination.entries[1], selected)
        assertEquals(listOf(HapticFeedbackType.VirtualKey), haptics.played)
    }

    /** The first tab is on the right, and the pill goes with the finger to the left. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "ar-rAE-ldrtl-w400dp-h800dp-mdpi")
    fun inArabicTheDragAndThePillAreMirrored() {
        setBar()
        val tabs = TopLevelDestination.entries.indices.map { WIDTH_DP - tabCenter(it, 0f).x }
        assertEquals("at rest on the first tab", tabs[0], pillCenter(), PILL_SLACK)
        val steps = ((tabs[0] - tabs[1]) / STEP_PX).toInt()
        fun dragByOneTab() {
            compose.onRoot().performTouchInput {
                repeat(steps) { moveBy(Offset(-STEP_PX, 0f)) }
            }
            compose.waitForIdle()
        }
        compose.onRoot().performTouchInput {
            down(tabCenter(0, height.toFloat()).copy(x = tabs[0]))
        }
        dragByOneTab()
        assertEquals("under the finger", tabs[1], pillCenter(), STEP_PX + PILL_SLACK)
        dragByOneTab()
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(TopLevelDestination.entries[2], selected)
        assertEquals("at rest on the third tab", tabs[2], pillCenter(), PILL_SLACK)
        compose.onRoot().performTouchInput {
            click(tabCenter(3, height.toFloat()).copy(x = tabs[3]))
        }
        compose.waitForIdle()
        assertEquals(TopLevelDestination.entries[3], selected)
        assertEquals("at rest on the last tab", tabs[3], pillCenter(), PILL_SLACK)
    }

    /** The middle of the pill, the only thing in `primary`, px from the left. */
    private fun pillCenter(): Float {
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        val xs = (0 until pixels.width).filter { x ->
            (0 until pixels.height).any { y -> pixels[x, y].toArgb() == primary }
        }
        return (xs.first() + xs.last() + 1) / 2f
    }

    private companion object {
        const val WIDTH_DP = 400f
        const val STEP_PX = 3f

        /** Rounding to whole pixels. */
        const val PILL_SLACK = 1.5f
    }
}
