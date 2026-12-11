// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.glass

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.tanh

/**
 * Horizontal extent of the tab bar's selection lens, in px along the bar's start axis: from the
 * start of the first tab (the left in LTR, the right in RTL).
 *
 * @property start start edge (px).
 * @property end end edge (px), never less than [start].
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
 * The lens is the only selection visual. On a tab change its two edges move on two springs of
 * the M3 Expressive motion scheme: the leading edge (in the direction of travel) on
 * `fastSpatialSpec`, the trailing edge on `defaultSpatialSpec`, so the pill stretches while it
 * travels, overshoots the target and settles. [shaped] keeps that within bounds: the overshoot
 * goes through a soft limit of [OvershootCap] (so it never reaches the neighbouring label), the
 * stretch stays within [MAX_STRETCH_FRACTION] and [StretchCap], and the pill never narrows below
 * [MIN_WIDTH_FRACTION]. Icons and labels switch to their selected look on the tab under the
 * lens's centre ([highlightedTab]), so exactly one tab looks selected at any moment.
 *
 * Everything here works in start/end terms; [toStartAxis] and [toPhysical] mirror between them
 * and the screen's left/right in RTL.
 */
object SelectionLens {
    /** Most the lens is drawn past its target: equal to the bar's inner padding. */
    val OvershootCap = 4.dp

    /** Largest stretch while travelling, as a fraction of the resting width (+12 %). */
    const val MAX_STRETCH_FRACTION = 0.12f

    /** Largest stretch while travelling, whatever the resting width. */
    val StretchCap = 12.dp

    /**
     * Narrowest the lens is drawn, as a fraction of the resting width (when an edge springs back or
     * the direction reverses).
     */
    const val MIN_WIDTH_FRACTION = 0.9f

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
     * The tab that looks selected while the lens is drawn at [lens]: the one under its centre. It
     * changes exactly when the centre crosses a tab boundary, so there is never a moment with two
     * (or no) highlighted tabs.
     */
    fun highlightedTab(lens: LensSpan, itemWidth: Float, count: Int): Int =
        nearestTab(lens.center, itemWidth, count)

    /**
     * The lens following a finger at [x] px: one tab wide, centred on the finger, kept inside the
     * bar of [count] tabs.
     */
    fun dragging(x: Float, itemWidth: Float, count: Int): LensSpan {
        val barWidth = itemWidth * count
        val start = (x - itemWidth / 2).coerceIn(0f, (barWidth - itemWidth).coerceAtLeast(0f))
        return LensSpan(start, start + itemWidth)
    }

    /**
     * Direction of travel from [from] to [to]: 1 towards the end, -1 towards the start, 0 when the
     * centres match.
     */
    fun travelDirection(from: LensSpan, to: LensSpan): Int = sign(to.center - from.center).toInt()

    /**
     * The part of a drag's release [velocity] (px/s along the start axis) that carries the lens
     * towards its target in [direction]: none when the finger still moves away from it. The soft
     * limit ([softOvershoot]) only bounds the side beyond the target, so a release velocity
     * pointing back would swing the lens, unbounded, over the neighbouring tab and flip the
     * highlight.
     */
    fun towardTarget(velocity: Float, direction: Int): Float =
        if (velocity * direction < 0f) 0f else velocity

    /**
     * An edge at [value] px drawn with a soft limit past [target] px: anything beyond the target in
     * the [direction] of travel (both sides when 0) becomes `target + cap * tanh(excess / cap)`, so
     * it follows the spring near the target and never goes more than [cap] px past it.
     */
    fun softOvershoot(value: Float, target: Float, direction: Int, cap: Float): Float {
        val excess = value - target
        val past = when {
            direction > 0 -> excess > 0f
            direction < 0 -> excess < 0f
            else -> excess != 0f
        }
        return when {
            !past -> value
            cap <= 0f -> target
            else -> target + cap * tanh(excess / cap)
        }
    }

    /**
     * The lens as drawn while it travels to [target] in [direction] with its edges at [raw]: each
     * edge's overshoot softened by [softOvershoot] with [overshootCap] px, then the width kept
     * between [MIN_WIDTH_FRACTION] and `1 + `[MAX_STRETCH_FRACTION] of the resting width (the
     * stretch at most [stretchCap] px) around the lens's centre. Narrowing or widening around the
     * centre never moves an edge further past the target than [overshootCap].
     */
    fun shaped(
        raw: LensSpan,
        target: LensSpan,
        direction: Int,
        overshootCap: Float,
        stretchCap: Float,
    ): LensSpan {
        val start = softOvershoot(raw.start, target.start, direction, overshootCap)
        val end = softOvershoot(raw.end, target.end, direction, overshootCap)
        val resting = target.width
        val maxWidth = resting + min(resting * MAX_STRETCH_FRACTION, stretchCap)
        val minWidth = resting * MIN_WIDTH_FRACTION
        val width = end - start
        val drawnWidth = width.coerceIn(minWidth, maxWidth)
        if (drawnWidth == width) return LensSpan(start, end)
        val center = (start + end) / 2
        return LensSpan(center - drawnWidth / 2, center + drawnWidth / 2)
    }

    /**
     * [x] px from the bar's left edge, measured from its start instead: mirrored across [width] px
     * in RTL. The mapping is its own inverse.
     */
    fun toStartAxis(x: Float, width: Float, rtl: Boolean): Float = if (rtl) width - x else x

    /**
     * [span] (start/end terms) on screen as left/right px within [width] px: mirrored in RTL, where
     * the first tab is on the right.
     */
    fun toPhysical(span: LensSpan, width: Float, rtl: Boolean): LensSpan =
        if (rtl) LensSpan(width - span.end, width - span.start) else span
}
