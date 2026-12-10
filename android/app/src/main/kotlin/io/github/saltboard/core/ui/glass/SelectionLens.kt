// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.glass

import androidx.compose.runtime.Immutable
import kotlin.math.floor

/**
 * Horizontal extent of the tab bar's selection lens, in px from the start of the first tab.
 *
 * @property start left edge (px).
 * @property end right edge (px), never less than [start].
 */
@Immutable
data class LensSpan(val start: Float, val end: Float) {
    /** Width in px. */
    val width: Float get() = end - start

    /** Centre in px. */
    val center: Float get() = (start + end) / 2
}

/**
 * Geometry of the selection lens of the floating tab bar (docs/floating-bar.md 2).
 *
 * The lens is the only selection visual. It keeps a constant width (one tab) and slides from tab to
 * tab on one calm, non-bouncy spring ([STIFFNESS], [DAMPING_RATIO]: settles in about 300 ms); a
 * drag moves it with the finger. Icons and labels switch to their selected look on the tab under
 * the lens's centre ([highlightedTab]), so exactly one tab looks selected at any moment.
 */
object SelectionLens {
    /** Spring stiffness of the slide (Compose units): with [DAMPING_RATIO], ~300 ms to settle. */
    const val STIFFNESS = 500f

    /** Critically damped: the lens arrives without overshoot. */
    const val DAMPING_RATIO = 1f

    /** The lens resting on tab [index] (0-based) of [itemWidth] px. */
    fun resting(index: Int, itemWidth: Float): LensSpan =
        LensSpan(index * itemWidth, (index + 1) * itemWidth)

    /**
     * The tab under [x] px (from the start of the first tab), clamped to the [count] tabs of
     * [itemWidth] px each, so a drag past either end picks the end tab.
     */
    fun nearestTab(x: Float, itemWidth: Float, count: Int): Int {
        if (count <= 0) return 0
        if (itemWidth <= 0f || x.isNaN()) return 0
        return floor(x / itemWidth).toInt().coerceIn(0, count - 1)
    }

    /**
     * The tab that looks selected while the lens starts at [lensStart] px: the one under the lens's
     * centre. It changes exactly when the lens is halfway between two tabs, so there is never a
     * moment with two (or no) highlighted tabs.
     */
    fun highlightedTab(lensStart: Float, itemWidth: Float, count: Int): Int =
        nearestTab(lensStart + itemWidth / 2, itemWidth, count)

    /**
     * The lens following a finger at [x] px: one tab wide, centred on the finger, kept inside the
     * bar of [count] tabs.
     */
    fun dragging(x: Float, itemWidth: Float, count: Int): LensSpan {
        val barWidth = itemWidth * count
        val start = (x - itemWidth / 2).coerceIn(0f, (barWidth - itemWidth).coerceAtLeast(0f))
        return LensSpan(start, start + itemWidth)
    }
}
