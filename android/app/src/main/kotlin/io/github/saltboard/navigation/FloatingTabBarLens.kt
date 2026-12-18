// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.translucent.LensSpan
import io.github.saltboard.core.ui.translucent.SelectionLens
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// The floating tab bar's selection lens: its motion between tabs and with the bar's size, and how
// it is drawn (docs/translucent-bars.md 2).

/**
 * Limits of the lens's motion in px: the bar's [count] tabs of [itemPx], the least room between a
 * tab's end and its label ([labelInset]), [SelectionLens.EndOvershootCap],
 * [SelectionLens.ShortStretchCap], [SelectionLens.LongStretchCap] and
 * [SelectionLens.ReleaseMinSpeed] (px/s).
 */
@Immutable
internal data class LensLimits(
    val itemPx: Float,
    val count: Int,
    val labelInset: Float,
    val endOvershootCap: Float,
    val shortStretchCap: Float,
    val longStretchCap: Float,
    val releaseMinSpeed: Float,
)

/** What the lens's width follows: the bar minimised or not, and the tab width in px. */
internal data class LensLayout(val minimized: Boolean, val itemPx: Float)

/** How the lens gets to a new target. */
internal enum class LensMove {
    /** Reduced motion: it jumps. */
    Snap,

    /**
     * The bar minimises, expands or resizes: both edges on [LensSpecs.resize], the bar's size motion
     * ([FloatingTabBarDefaults.resizeSpec]), and drawn as they are, so the lens stays on its tab.
     */
    Resize,

    /** A tab change: the leading edge springs ahead, drawn through [SelectionLens.shaped]. */
    Travel,
}

/**
 * The lens's motion specs: [lead] and [trail], the springs of a [LensMove.Travel] (the motion
 * scheme's fast and default spatial springs, which overshoot), and [resize], both edges of a
 * [LensMove.Resize] ([FloatingTabBarDefaults.resizeSpec], no overshoot).
 */
@Immutable
internal data class LensSpecs(
    val lead: FiniteAnimationSpec<Float>,
    val trail: FiniteAnimationSpec<Float>,
    val resize: FiniteAnimationSpec<Float>,
) {
    /** The spec of one edge in [move]: [lead] for the edge that [leads] a travel. */
    fun edge(move: LensMove, leads: Boolean): FiniteAnimationSpec<Float> = when {
        move == LensMove.Resize -> resize
        leads -> lead
        else -> trail
    }
}

/**
 * The selection lens's motion: one [Animatable] per edge, in px along the bar's start axis.
 *
 * A [LensMove.Travel] puts the leading edge (in the direction of travel) on the fast spatial
 * spring and the trailing edge on the default one; the difference in stiffness makes the trailing
 * edge lag, with no delay, so a new target mid-flight continues from the current position and
 * velocity. [drawn] gives the lens as drawn, with the overshoot and stretch limits of
 * [SelectionLens.shaped] while travelling.
 */
@Stable
internal class LensMotion(initial: LensSpan, private var layout: LensLayout) {
    private val start = Animatable(initial.start)
    private val end = Animatable(initial.end)
    private var target by mutableStateOf(initial)
    private var direction by mutableIntStateOf(0)
    private var shaping by mutableStateOf(false)
    private var overshootCap by mutableFloatStateOf(0f)
    private var maxStretch by mutableFloatStateOf(0f)
    private var releaseVelocity = Float.NaN

    /** The lens as drawn now, in start/end px. */
    fun drawn(): LensSpan {
        val raw = LensSpan(start.value, end.value)
        if (!shaping) return raw
        return SelectionLens.shaped(raw, target, direction, overshootCap, maxStretch)
    }

    /** Records [next]; true when it differs from the last one (the next move is a resize). */
    fun relayout(next: LensLayout): Boolean {
        val changed = next != layout
        layout = next
        return changed
    }

    /** Finger velocity at the end of a drag (px/s along the start axis) for the next move. */
    fun release(velocity: Float) {
        releaseVelocity = velocity
    }

    /** Moves to [to] as [move] says, on [specs]. */
    suspend fun moveTo(to: LensSpan, move: LensMove, limits: LensLimits, specs: LensSpecs) {
        val from = drawn()
        val travel = SelectionLens.travelDirection(from, to)
        val fling = releaseVelocity
        releaseVelocity = Float.NaN
        val released = SelectionLens.releaseVelocity(fling, travel, limits.releaseMinSpeed)
        val startVelocity = if (fling.isNaN()) start.velocity else released
        val endVelocity = if (fling.isNaN()) end.velocity else released
        // Continue from what is drawn, so a new target or a new kind of move never jumps.
        start.snapTo(if (move == LensMove.Snap) to.start else from.start)
        end.snapTo(if (move == LensMove.Snap) to.end else from.end)
        target = to
        direction = travel
        overshootCap = SelectionLens.overshootCap(
            SelectionLens.nearestTab(to.center, limits.itemPx, limits.count),
            limits.count,
            travel,
            limits.labelInset,
            limits.endOvershootCap,
        )
        maxStretch = SelectionLens.maxStretch(
            to.width,
            SelectionLens.jumpTabs(from, to, limits.itemPx),
            limits.shortStretchCap,
            limits.longStretchCap,
        )
        shaping = move == LensMove.Travel
        if (move == LensMove.Snap) return
        val endLeads = direction >= 0
        val startSpec = specs.edge(move, leads = !endLeads)
        val endSpec = specs.edge(move, leads = endLeads)
        coroutineScope {
            launch { start.animateTo(to.start, startSpec, startVelocity) }
            launch { end.animateTo(to.end, endSpec, endVelocity) }
        }
    }

    /** Jumps to [span] under the finger (a drag moves the lens 1:1, drawn as it is). */
    suspend fun follow(span: LensSpan) {
        shaping = false
        start.snapTo(span.start)
        end.snapTo(span.end)
    }
}

/**
 * The flat selection lens: a tonal [fill] capsule [start] px from the left, [width] px wide, with
 * the app's [corners].
 */
internal fun DrawScope.drawLensCapsule(
    start: Float,
    width: Float,
    fill: Color,
    corners: SaltboardCorners,
) {
    if (width <= 0f) return
    val lensSize = Size(width, size.height)
    val radius = minOf(lensSize.width, lensSize.height) / 2
    corners.fillRoundRect(this, fill, Offset(start, 0f), lensSize, radius)
}
