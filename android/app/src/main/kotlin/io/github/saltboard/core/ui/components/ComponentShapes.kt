// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonShapes
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Shape
import io.github.saltboard.core.ui.theme.SaltboardCorners

/*
 * Shapes of the M3E buttons and toggles: fully rounded, so with half circles at their ends whatever
 * "Smooth corners" says (android/docs/design.md §2.3). Material takes the pressed and checked
 * shapes of buttons from the theme's scale, whose corners can be smooth, and it morphs only between
 * shapes of one kind: a smooth one would make a pressed button jump. So these steps are circular,
 * too, with the scale's radii.
 */

/** `ButtonDefaults.shapes()` with circular corners: every `Button`, `TextButton`, … uses it. */
@Composable
fun saltboardButtonShapes(): ButtonShapes {
    val base = ButtonDefaults.shapes()
    return remember(base) { base.copy(pressedShape = circular(base.pressedShape)) }
}

/** `IconButtonDefaults.shapes()` with circular corners: every icon button uses it. */
@Composable
fun saltboardIconButtonShapes(): IconButtonShapes {
    val base = IconButtonDefaults.shapes()
    return remember(base) { base.copy(pressedShape = circular(base.pressedShape)) }
}

/**
 * The default shapes of a standalone toggle button (`ToggleButtonDefaults.shapesFor` its default
 * size) with circular corners.
 */
@Composable
fun saltboardToggleButtonShapes(): ToggleButtonShapes {
    val base = ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size)
    return remember(base) {
        base.copy(
            pressedShape = circular(base.pressedShape),
            checkedShape = circular(base.checkedShape),
        )
    }
}

/**
 * The shapes of button [index] of a connected button group of [count] (single-select toggle rows):
 * the leading, middle or trailing `ButtonGroupDefaults` shapes, which are circular whatever the
 * theme: half circles outside, small corners inside. A button alone in its row is a standalone one.
 */
@Composable
fun saltboardConnectedButtonShapes(index: Int, count: Int): ToggleButtonShapes = when {
    count == 1 -> saltboardToggleButtonShapes()
    index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
    index == count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
}

/** [shape] with circular corners of the same sizes. */
private fun circular(shape: Shape): Shape = SaltboardCorners.Circular.follow(shape)
