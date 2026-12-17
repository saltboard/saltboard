// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.translucent

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.motion.softOvershoot
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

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
 * Geometry of the selection lens of the floating tab bar (docs/translucent-bars.md 2).
 *
 * The lens is the only selection visual. On a tab change its two edges move on two springs of
 * the M3 Expressive motion scheme: the leading edge (in the direction of travel) on
 * `fastSpatialSpec`, the trailing edge on `defaultSpatialSpec`, so the pill stretches while it
 * travels, overshoots the target and settles. [shaped] keeps that within bounds: the overshoot
 * goes through a soft limit ([overshootCap]: the room before the neighbouring tab's label, or the
 * bar's inner padding at its ends), the stretch stays within [maxStretch] (more on a jump to the
 * next tab than on a longer one, where the springs' lag would always reach the limit), and the
 * pill never narrows below [MIN_WIDTH_FRACTION]. A drag's release keeps at least
 * [ReleaseMinSpeed] ([releaseVelocity]), so its settle always reads as a spring. Icons and labels
 * switch to their selected look on the tab under the lens's centre ([highlightedTab]), so exactly
 * one tab looks selected at any moment.
 *
 * Everything here works in start/end terms; [toStartAxis] and [toPhysical] mirror between them
 * and the screen's left/right in RTL.
 */
object SelectionLens {
    /**
     * Most the lens is drawn past the first or last tab: the bar's inner padding, so it never
     * runs into the bar's rounded end.
     */
    val EndOvershootCap = 4.dp

    /** Largest stretch on a jump to the next tab, as a fraction of the resting width (+24 %). */
    const val SHORT_STRETCH_FRACTION = 0.24f

    /** Largest stretch on a jump to the next tab, whatever the resting width. */
    val ShortStretchCap = 24.dp

    /** Largest stretch on a longer jump, as a fraction of the resting width (+16 %). */
    const val LONG_STRETCH_FRACTION = 0.16f

    /** Largest stretch on a longer jump, whatever the resting width. */
    val LongStretchCap = 16.dp

    /**
     * Least speed (per second) a drag's release gives the lens towards its tab: with the fast
     * spatial spring it overshoots about 5 dp, a visible bounce even when the finger stopped.
     */
    val ReleaseMinSpeed = 400.dp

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
     * How many tabs a move from [from] to [to] jumps (by their centres), for [itemWidth] px tabs.
     */
    fun jumpTabs(from: LensSpan, to: LensSpan, itemWidth: Float): Int =
        if (itemWidth <= 0f) 0 else (abs(to.center - from.center) / itemWidth).roundToInt()

    /**
     * Most the lens may be drawn past tab [index] of [count] when it travels there in
     * [direction]: [endCap] px past the first or last tab (the bar's inner padding,
     * [EndOvershootCap]), otherwise [labelInset] px, the least room between a tab's end and its
     * label, so the lens never reaches the neighbouring tab's label.
     */
    fun overshootCap(
        index: Int,
        count: Int,
        direction: Int,
        labelInset: Float,
        endCap: Float,
    ): Float {
        val pastStart = direction <= 0 && index == 0
        val pastEnd = direction >= 0 && index == count - 1
        return if (pastStart || pastEnd) endCap else maxOf(labelInset, endCap)
    }

    /**
     * Most the lens may stretch (px) while it jumps [tabs] tabs with a resting width of
     * [restingWidth] px: [SHORT_STRETCH_FRACTION] of it, at most [shortCap] px, for one tab;
     * [LONG_STRETCH_FRACTION], at most [longCap] px, for more.
     */
    fun maxStretch(restingWidth: Float, tabs: Int, shortCap: Float, longCap: Float): Float =
        if (tabs <= 1) {
            min(restingWidth * SHORT_STRETCH_FRACTION, shortCap)
        } else {
            min(restingWidth * LONG_STRETCH_FRACTION, longCap)
        }

    /**
     * The start velocity (px/s along the start axis) a drag's release at [velocity] gives the
     * lens travelling to its target in [direction]: towards the target at the finger's speed but
     * at least [minSpeed], so the settle overshoots visibly; a finger still moving away from the
     * target adds no swing past it (the soft limit only bounds the side beyond the target, so a
     * velocity pointing back would swing the lens, unbounded, over the neighbouring tab). On the
     * target already (direction 0), the finger's direction decides, and a still finger adds
     * nothing.
     */
    fun releaseVelocity(velocity: Float, direction: Int, minSpeed: Float): Float {
        val heading = if (direction != 0) direction.toFloat() else sign(velocity)
        if (heading == 0f) return 0f
        val toward = if (velocity * heading > 0f) abs(velocity) else 0f
        return heading * maxOf(toward, minSpeed)
    }

    /**
     * The lens as drawn while it travels to [target] in [direction] with its edges at [raw]: each
     * edge's overshoot softened by [softOvershoot] with [overshootCap] px, then the width kept
     * between [MIN_WIDTH_FRACTION] of the resting width and the resting width plus [maxStretch] px
     * around the lens's centre. Narrowing or widening around the centre never moves an edge
     * further past the target than [overshootCap].
     */
    fun shaped(
        raw: LensSpan,
        target: LensSpan,
        direction: Int,
        overshootCap: Float,
        maxStretch: Float,
    ): LensSpan {
        val start = softOvershoot(raw.start, target.start, direction, overshootCap)
        val end = softOvershoot(raw.end, target.end, direction, overshootCap)
        val resting = target.width
        val maxWidth = resting + maxStretch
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
