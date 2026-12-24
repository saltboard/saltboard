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
import io.github.saltboard.core.ui.theme.SaltboardTheme

/*
 * Shapes of the M3E controls whose defaults are not in the theme's shape scale (material3 1.5
 * hard-codes their fully rounded shape as `CircleShape`), passed through the corner source
 * (`SaltboardCorners.follow`) so they follow "Smooth corners" like everything else
 * (android/docs/design.md §2.3). With circular corners they are exactly the M3E defaults, and
 * the press and check morphs are kept in both styles.
 */

/** `ButtonDefaults.shapes()` in the app's corner style: every `Button`, `TextButton`, … uses it. */
@Composable
fun saltboardButtonShapes(): ButtonShapes {
    val base = ButtonDefaults.shapes()
    val corners = SaltboardTheme.corners
    return remember(base, corners) {
        if (corners.isSmooth) {
            ButtonShapes(corners.follow(base.shape), corners.follow(base.pressedShape))
        } else {
            base
        }
    }
}

/** `IconButtonDefaults.shapes()` in the app's corner style: every icon button uses it. */
@Composable
fun saltboardIconButtonShapes(): IconButtonShapes {
    val base = IconButtonDefaults.shapes()
    val corners = SaltboardTheme.corners
    return remember(base, corners) {
        if (corners.isSmooth) {
            IconButtonShapes(corners.follow(base.shape), corners.follow(base.pressedShape))
        } else {
            base
        }
    }
}

/**
 * The default shapes of a standalone toggle button (`ToggleButtonDefaults.shapesFor` its default
 * size) in the app's corner style.
 */
@Composable
fun saltboardToggleButtonShapes(): ToggleButtonShapes =
    ToggleButtonDefaults.shapesFor(ToggleButtonDefaults.size).following()

/**
 * The shapes of button [index] of a connected button group of [count] (single-select toggle rows):
 * the leading, middle or trailing `ButtonGroupDefaults` shapes in the app's corner style. A button
 * alone in its row is a standalone one.
 */
@Composable
fun saltboardConnectedButtonShapes(index: Int, count: Int): ToggleButtonShapes {
    if (count == 1) return saltboardToggleButtonShapes()
    val base = when (index) {
        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
        count - 1 -> ButtonGroupDefaults.connectedTrailingButtonShapes()
        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
    }
    return base.following()
}

/** These toggle shapes in the app's corner style. */
@Composable
private fun ToggleButtonShapes.following(): ToggleButtonShapes {
    val corners = SaltboardTheme.corners
    return remember(this, corners) {
        if (corners.isSmooth) {
            ToggleButtonShapes(
                shape = corners.follow(shape),
                pressedShape = corners.follow(pressedShape),
                checkedShape = corners.follow(checkedShape),
            )
        } else {
            this
        }
    }
}
