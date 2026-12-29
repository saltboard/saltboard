// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadow.api.Shadow

/** More frames than this without a new picture are seen as a stutter. */
private const val MAX_HELD_FRAMES = 2

/**
 * What the window shows in each of the next [count] frames after [change], read with [read]; the
 * test's clock stands still but for these frames (`mainClock.autoAdvance` is off).
 *
 * A frame that a pre-draw listener refuses is not shown, on a phone and so here. On a phone a
 * refusal costs the window that frame and it asks again in the next one. Robolectric asks again at
 * once, on the same frame of the test's clock, so refusals are counted and each one takes a frame.
 * The test class has [RefusedDraws] in its `@Config(shadows = …)`.
 */
fun <T> AndroidComposeTestRule<*, ComponentActivity>.shownFrames(
    count: Int,
    change: () -> Unit,
    read: () -> T,
): List<T> {
    val refusedBefore = RefusedDraws.count
    runOnUiThread(change)
    val shown = mutableListOf<T>()
    var held = 0
    repeat(count) {
        mainClock.advanceTimeByFrame()
        runOnUiThread { activity.window.decorView.invalidate() }
        waitForIdle()
        if (held < RefusedDraws.count - refusedBefore) held++ else shown += read()
    }
    assertTrue("$held frames held back", held <= MAX_HELD_FRAMES)
    return shown
}

/**
 * Counts how often a window was refused to draw: only the caller of `dispatchOnPreDraw` learns it,
 * and Robolectric's windows have no surface, so they never report a drawing.
 */
@Implements(ViewTreeObserver::class)
class RefusedDraws {
    @RealObject
    private lateinit var real: ViewTreeObserver

    @Implementation
    fun dispatchOnPreDraw(): Boolean {
        val refused: Boolean =
            Shadow.directlyOn(real, ViewTreeObserver::class.java, "dispatchOnPreDraw")
        if (refused) count++
        return refused
    }

    companion object {
        var count = 0
            private set
    }
}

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
