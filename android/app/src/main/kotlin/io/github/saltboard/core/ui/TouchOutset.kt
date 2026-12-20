// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.offset

/**
 * Lets the modifiers after this one reach [outset] past the element on every side, while the
 * element keeps its size and place in its parent: the rest of the chain is measured [outset]
 * larger on each side and centred on the element (the same in RTL). Put the touch and semantics
 * modifiers right after it and `padding(outset)` after them: the touch target and its accessibility
 * bounds grow, the drawn content stays exactly where it was. Used where a control sits inside a
 * padded container that the user sees as the control (the minimised tab bar's capsule, #246).
 * Nothing clips the larger area except an ancestor's clip. A zero [outset] changes nothing.
 */
fun Modifier.touchOutset(outset: Dp): Modifier = layout { measurable, constraints ->
    val px = outset.roundToPx().coerceAtLeast(0)
    val placeable = measurable.measure(constraints.offset(px * 2, px * 2))
    layout(
        constraints.constrainWidth(placeable.width - px * 2),
        constraints.constrainHeight(placeable.height - px * 2),
    ) {
        placeable.place(-px, -px)
    }
}
