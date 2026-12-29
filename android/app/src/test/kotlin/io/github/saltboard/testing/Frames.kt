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

/** More frames than this in a row without a new picture are seen as a stutter. */
private const val MAX_HELD_FRAMES = 2

/** [shownFrames] after one [change]. */
fun <T> AndroidComposeTestRule<*, ComponentActivity>.shownFrames(
    count: Int,
    change: () -> Unit,
    read: () -> T,
): List<T> = shownFrames(count, listOf(change), read)

/**
 * What the window shows in each of the next [count] frames, read with [read], while one of
 * [changes] after the other is made, each before a frame of its own; the test's clock stands still
 * but for these frames (`mainClock.autoAdvance` is off).
 *
 * A frame that a pre-draw listener refuses is not shown, on a phone and so here, and the window may
 * not be refused more than [MAX_HELD_FRAMES] in a row. The test class has [RefusedDraws] in its
 * `@Config(shadows = …)`.
 */
fun <T> AndroidComposeTestRule<*, ComponentActivity>.shownFrames(
    count: Int,
    changes: List<() -> Unit>,
    read: () -> T,
): List<T> {
    val shown = mutableListOf<T>()
    var heldInARow = 0
    repeat(count) { frame ->
        RefusedDraws.startFrame()
        changes.getOrNull(frame)?.let { runOnUiThread(it) }
        mainClock.advanceTimeByFrame()
        waitForIdle()
        runOnUiThread { activity.window.decorView.viewTreeObserver.dispatchOnPreDraw() }
        if (RefusedDraws.endFrame()) heldInARow++ else heldInARow = 0
        assertTrue("$heldInARow frames held in a row", heldInARow <= MAX_HELD_FRAMES)
        if (heldInARow == 0) shown += read()
    }
    return shown
}

/**
 * Tells whether a window was refused to draw in a frame: only the caller of `dispatchOnPreDraw`
 * learns it, and Robolectric's windows have no surface, so they never report a drawing.
 *
 * On a phone a window asks once in a frame, and a refused one again in the next. Robolectric's
 * windows ask at any time, a refused one at once, on the same frame of the test's clock. So
 * [shownFrames] asks once itself, and between [startFrame] and [endFrame] a refusal stands: the
 * listeners are not asked a second time.
 */
@Implements(ViewTreeObserver::class)
class RefusedDraws {
    @RealObject
    private lateinit var real: ViewTreeObserver

    @Implementation
    fun dispatchOnPreDraw(): Boolean {
        if (inFrame && refused) return false
        refused = Shadow.directlyOn(real, ViewTreeObserver::class.java, "dispatchOnPreDraw")
        return refused
    }

    companion object {
        private var inFrame = false
        private var refused = false

        fun startFrame() {
            inFrame = true
            refused = false
        }

        /** Whether the window was refused in this frame. */
        fun endFrame(): Boolean {
            inFrame = false
            return refused
        }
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
