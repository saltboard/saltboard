// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performTouchInput
import kotlin.math.cos
import kotlin.math.sin

/**
 * Turns the full-screen map's stand-in as two fingers do that go around its middle by [degrees]
 * clockwise. The map turns a few degrees less: the first ones only tell a turn from a tap.
 */
fun SemanticsNodeInteraction.turnMap(degrees: Int) = performTouchInput {
    val radius = minOf(width, height) / 4f
    fun finger(at: Int): Offset {
        val angle = Math.toRadians(at.toDouble())
        return Offset(radius * cos(angle).toFloat(), radius * sin(angle).toFloat())
    }
    down(0, center + finger(0))
    down(1, center - finger(0))
    for (at in STEP..degrees step STEP) {
        updatePointerTo(0, center + finger(at))
        updatePointerTo(1, center - finger(at))
        move()
    }
    up(0)
    up(1)
}

/** Degrees between two moves of the fingers. */
private const val STEP = 5
