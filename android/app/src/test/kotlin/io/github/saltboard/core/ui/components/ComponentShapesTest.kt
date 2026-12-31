// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.CornerStyle
import io.github.saltboard.core.ui.theme.SaltboardTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Buttons and toggles are fully rounded, so "Smooth corners" changes none of their pixels
 * (android/docs/design.md §2.3): not at rest, pressed or selected, and not in the middle of the
 * morph between them, left to right and right to left. The theme's smooth steps would make Material
 * jump there, as it morphs only between shapes of one kind.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w411dp-h914dp-xxhdpi",
    application = android.app.Application::class,
)
class ComponentShapesTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val presses = MutableInteractionSource()
    private var selected by mutableIntStateOf(0)

    @Test
    fun everyStepIsACircularShapeOfTheSameSizeInBothStyles() {
        val steps = mutableMapOf<CornerStyle, List<Shape>>()
        compose.setContent {
            for (style in CornerStyle.entries) {
                SaltboardTheme(darkTheme = false, dynamicColor = false, corners = style) {
                    steps[style] = shapes()
                }
            }
        }
        compose.waitForIdle()
        val smooth = steps.getValue(CornerStyle.Smooth)
        smooth.forEach { assertTrue("$it", it is RoundedCornerShape) }
        assertEquals(steps.getValue(CornerStyle.Circular), smooth)
    }

    @Test
    fun theSettingChangesNoPixelOfAPressOrAChoice() = assertSameMotion(LayoutDirection.Ltr)

    @Test
    fun theSettingChangesNoPixelRightToLeft() = assertSameMotion(LayoutDirection.Rtl)

    /** The outer end of a connected option is a half circle, its inner corners are small. */
    @Test
    fun theHalfCircleOfAConnectedOptionIsAtTheOuterEnd() {
        show(LayoutDirection.Rtl)
        val image = compose.onNodeWithTag(LEADING + CornerStyle.Smooth).captureToImage()
            .asAndroidBitmap()
        val inset = with(compose.density) { 3.dp.roundToPx() }
        // Unselected, so with its small corners towards the next option, on the left.
        assertFalse(image.getPixel(inset, inset) == WHITE)
        assertTrue(image.getPixel(image.width - 1 - inset, inset) == WHITE)
    }

    /** Every shape of the buttons and toggles. */
    @Composable
    private fun shapes(): List<Shape> {
        val button = saltboardButtonShapes()
        val icon = saltboardIconButtonShapes()
        val toggles = listOf(saltboardToggleButtonShapes()) +
            List(OPTIONS) { saltboardConnectedButtonShapes(it, OPTIONS) }
        return listOf(button.shape, button.pressedShape, icon.shape, icon.pressedShape) +
            toggles.flatMap { listOf(it.shape, it.pressedShape, it.checkedShape) }
    }

    private fun assertSameMotion(direction: LayoutDirection) {
        show(direction)
        val rest = sameInBothStyles("at rest")
        val press = PressInteraction.Press(Offset.Zero)
        presses.tryEmit(press)
        compose.mainClock.advanceTimeBy(MID_MORPH)
        val pressing = sameInBothStyles("while the press morphs")
        compose.mainClock.advanceTimeBy(SETTLED)
        val pressed = sameInBothStyles("pressed")
        assertTrue("no morph", differing(rest, pressed) > 0)
        assertTrue("jumped", differing(pressing, rest) > 0 && differing(pressing, pressed) > 0)
        presses.tryEmit(PressInteraction.Release(press))
        selected = 1
        compose.mainClock.advanceTimeBy(MID_MORPH)
        sameInBothStyles("while the choice morphs")
        compose.mainClock.advanceTimeBy(SETTLED)
        sameInBothStyles("chosen")
    }

    /** The controls in both styles, under each other, with the clock stopped after they stand. */
    private fun show(direction: LayoutDirection) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                Column { for (style in CornerStyle.entries) Controls(style) }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLED)
    }

    /** Without ripples, so that a press changes only shapes. */
    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Controls(style: CornerStyle) {
        SaltboardTheme(darkTheme = false, dynamicColor = false, corners = style) {
            CompositionLocalProvider(LocalRippleConfiguration provides null) {
                Column(Modifier.background(Color.White).testTag(style.name)) {
                    Button({}, saltboardButtonShapes(), SIZE, interactionSource = presses) {}
                    Row {
                        repeat(OPTIONS) { i ->
                            ToggleButton(
                                checked = i == selected,
                                onCheckedChange = {},
                                shapes = saltboardConnectedButtonShapes(i, OPTIONS),
                                modifier = SIZE,
                                interactionSource = presses,
                            ) {}
                        }
                    }
                    ToggleButton(
                        checked = selected == 1,
                        onCheckedChange = {},
                        shapes = saltboardToggleButtonShapes(),
                        modifier = SIZE,
                        interactionSource = presses,
                    ) {}
                }
                Box(Modifier.background(Color.White).testTag(LEADING + style)) {
                    ToggleButton(
                        checked = false,
                        onCheckedChange = {},
                        shapes = saltboardConnectedButtonShapes(0, OPTIONS),
                        modifier = SIZE,
                    ) {}
                }
            }
        }
    }

    /** The pixels of the controls, the same in both styles [moment]. */
    private fun sameInBothStyles(moment: String): IntArray {
        val (circular, smooth) = CornerStyle.entries.map { pixels(it.name) }
        assertEquals(circular.size, smooth.size)
        assertEquals("pixels changed by smooth corners $moment", 0, differing(circular, smooth))
        return smooth
    }

    /** How many pixels differ by more than [CHANNEL_TOLERANCE] in any colour channel. */
    private fun differing(a: IntArray, b: IntArray): Int = a.indices.count { i ->
        listOf(16, 8, 0).any { shift ->
            abs((a[i] shr shift and 0xFF) - (b[i] shr shift and 0xFF)) > CHANNEL_TOLERANCE
        }
    }

    private fun pixels(tag: String): IntArray {
        val bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        val out = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(out, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return out
    }

    private companion object {
        const val OPTIONS = 3
        const val LEADING = "leading"
        const val WHITE = 0xFFFFFFFF.toInt()

        /** The same edge is blended a little differently at another place of the window. */
        const val CHANNEL_TOLERANCE = 24

        /** A few frames into the spring of a press, in ms. */
        const val MID_MORPH = 48L
        const val SETTLED = 2_000L

        /** 48 dp high, the touch target, so that it adds no room of its own. */
        val SIZE = Modifier.size(100.dp, 48.dp)
    }
}
