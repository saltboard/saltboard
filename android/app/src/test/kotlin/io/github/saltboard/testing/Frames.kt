// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * What the window shows in each of the next [count] frames after [change], read with [read]; the
 * test's clock stands still but for these frames (`mainClock.autoAdvance` is off). A frame that a
 * listener holds back before it is drawn is left out, as on a phone: the window asks its pre-draw
 * listeners between the layout and the drawing.
 */
fun <T> AndroidComposeTestRule<*, ComponentActivity>.shownFrames(
    count: Int,
    change: () -> Unit,
    read: () -> T,
): List<T> {
    runOnUiThread(change)
    return List(count) {
        mainClock.advanceTimeByFrame()
        val held = runOnUiThread {
            activity.window.decorView.viewTreeObserver.dispatchOnPreDraw()
        }
        if (held) null else Frame(read())
    }.filterNotNull().map { it.value }
}

/** A frame that was drawn, also when what was read from it is null. */
private class Frame<T>(val value: T)

/** Every one of [frames] is [before] or [after] to the pixel, and [after] came and stayed. */
fun assertOneStep(change: String, before: IntArray, frames: List<IntArray>, after: IntArray) {
    assertTrue("$change changed nothing", !before.contentEquals(after))
    val steps = frames.map { frame ->
        when {
            frame.contentEquals(after) -> "new"
            frame.contentEquals(before) -> "old"
            else -> "${frame.indices.count { frame[it] != after[it] }} pixels not new"
        }
    }
    val old = steps.takeWhile { it == "old" }
    assertTrue("$change never arrived: $steps", old.size < steps.size)
    assertEquals(change, old + List(steps.size - old.size) { "new" }, steps)
}
