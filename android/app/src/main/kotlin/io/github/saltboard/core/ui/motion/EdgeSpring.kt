// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import io.github.saltboard.core.ui.art.rememberAnimatorDurationScale
import io.github.saltboard.core.ui.haptics.ScrollHaptics
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sign
import kotlin.math.tanh
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The pure rules of the edge stretch of horizontal scrolling surfaces ([EdgeSpring]): how far a
 * pull past an end stretches the surface, in px along its width.
 *
 * A pull of `p` px on a surface `w` px wide stretches it by
 * `w × MAX_FRACTION × tanh(p × RESISTANCE / (w × MAX_FRACTION))`: about [RESISTANCE] of the pull
 * at first, as the platform's stretch, and never more than [MAX_FRACTION] of the width.
 */
object EdgeStretch {
    /** Stretch per px of pull at the start of a pull. */
    const val RESISTANCE = 0.2f

    /** Most a surface stretches, as a fraction of its width (6 %). */
    const val MAX_FRACTION = 0.06f

    /** Unconsumed drag (px) below this is float rounding, not a pull at an end. */
    const val PULL_SLOP_PX = 0.5f

    /**
     * The stretch (px, signed as the pull: positive when the finger moved right) for a pull of
     * [pull] px on a surface [width] px wide; none when the width is unknown.
     */
    fun stretchFor(pull: Float, width: Float): Float {
        if (width <= 0f) return 0f
        val limit = width * MAX_FRACTION
        return limit * tanh(pull * RESISTANCE / limit)
    }

    /**
     * The pull (px) that gives [stretch] on a surface [width] px wide: the inverse of [stretchFor],
     * so a new drag continues from the stretch a spring-back left.
     */
    fun pullFor(stretch: Float, width: Float): Float {
        if (width <= 0f || stretch == 0f) return 0f
        val limit = width * MAX_FRACTION
        // Within float range of the limit, tanh's inverse grows without bound.
        val ratio = (stretch / limit).coerceIn(-MAX_RATIO, MAX_RATIO)
        val atanh = 0.5f * ln((1f + ratio) / (1f - ratio))
        return atanh * limit / RESISTANCE
    }

    /**
     * The horizontal scale that draws [stretch] px on a surface [width] px wide, about
     * [pivotFor]; 1 at rest.
     */
    fun scaleFor(stretch: Float, width: Float): Float =
        if (width <= 0f) 1f else 1f + abs(stretch) / width

    /**
     * The point the stretch grows from, as a fraction of the width from the left: the end the
     * content ran out at, so the content follows the finger (left for a pull to the right). The
     * stretch is physical, so this holds in RTL too.
     */
    fun pivotFor(stretch: Float): Float = if (stretch > 0f) 0f else 1f

    /** Largest |stretch / limit| that [pullFor] inverts. */
    private const val MAX_RATIO = 0.999f
}

/**
 * The edge stretch of a horizontal pager or scrolling row (android/docs/design.md §2.4): a user
 * drag past either end stretches the surface ([EdgeStretch]) and on release it springs back on the
 * motion scheme's `fastSpatialSpec`, at once (without waiting for the pager's settle) and stopping
 * when it reaches rest (the surface never shrinks below its size). Dragging back first takes back
 * the stretch, then scrolls; a fling back from a stretch only relaxes it, as the platform's
 * stretch does. With "Remove animations" there is no stretch.
 *
 * It is a [NestedScrollConnection] outside the scrollable ([edgeSpring]), so it also stretches a
 * row whose content fits, which foundation's overscroll leaves still. It is not an
 * `OverscrollEffect`: foundation starts a drag at the touch down while an overscroll effect is in
 * progress, which takes the vertical swipes of a pager's lists (#147); a nested scroll connection
 * never does. Only user drags stretch (a `DragInteraction` from the scrollable's interaction
 * source), never flings, programmatic or accessibility scrolling or a mouse wheel.
 */
@Stable
class EdgeSpring internal constructor(
    private val scope: CoroutineScope,
    private val spec: FiniteAnimationSpec<Float>,
    private val reduceMotion: Boolean,
) : NestedScrollConnection {
    /** The stretch drawn now (px, positive when pulled to the right); 0 at rest. */
    var stretch by mutableFloatStateOf(0f)
        private set

    /** Width of the surface (px), from its layout. */
    internal var width = 0f

    private var dragging = false
    private var release: Job? = null
    private val spring = Animatable(0f)

    /** A user drag starts. */
    internal fun onDragStart() {
        dragging = true
    }

    /** The user drag ends: the stretch springs back. */
    internal fun onDragEnd() {
        dragging = false
        springBack(velocity = 0f)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val delta = available.x
        val current = stretch
        if (source != NestedScrollSource.UserInput || current == 0f || delta == 0f) {
            return Offset.Zero
        }
        if (sign(delta) == sign(current)) return Offset.Zero
        // Dragging back: the stretch goes first, the scrollable gets the rest.
        stopSpringBack()
        val pull = EdgeStretch.pullFor(current, width)
        val next = pull + delta
        return if (next == 0f || sign(next) != sign(pull)) {
            stretch = 0f
            Offset(-pull, 0f)
        } else {
            stretch = EdgeStretch.stretchFor(next, width)
            Offset(delta, 0f)
        }
    }

    override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
    ): Offset {
        val delta = available.x
        val pulling = source == NestedScrollSource.UserInput && dragging && !reduceMotion
        if (!pulling || width <= 0f || abs(delta) <= EdgeStretch.PULL_SLOP_PX) return Offset.Zero
        stopSpringBack()
        stretch = EdgeStretch.stretchFor(EdgeStretch.pullFor(stretch, width) + delta, width)
        return Offset(delta, 0f)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        val current = stretch
        if (current == 0f) return Velocity.Zero
        // A fling back into the content relaxes the stretch and moves nothing else.
        val back = if (available.x != 0f && sign(available.x) != sign(current)) available.x else 0f
        springBack(velocity = back * EdgeStretch.RESISTANCE)
        return Velocity(back, 0f)
    }

    /** Springs the stretch back to rest from [velocity] (px/s), unless it already does. */
    private fun springBack(velocity: Float) {
        val from = stretch
        if (from == 0f || release?.isActive == true) return
        release = scope.launch {
            // The rest is a bound: the spring stops there and never stretches the other way.
            spring.updateBounds(
                lowerBound = if (from > 0f) 0f else null,
                upperBound = if (from < 0f) 0f else null,
            )
            spring.snapTo(from)
            spring.animateTo(0f, spec, velocity) { stretch = value }
            stretch = 0f
        }
    }

    private fun stopSpringBack() {
        release?.cancel()
        release = null
    }
}

/**
 * Draws [spring]'s stretch on this surface and feeds it the surface's unconsumed drags, with the
 * surface's edge [haptics] inside it, so they see a pull past an end before the stretch takes it.
 * Put it on the scrollable's modifier, before the scrollable. The stretch is drawn only
 * (`graphicsLayer`): the layout never moves.
 */
fun Modifier.edgeSpring(spring: EdgeSpring, haptics: ScrollHaptics): Modifier = this
    .onSizeChanged { spring.width = it.width.toFloat() }
    .graphicsLayer {
        val stretch = spring.stretch
        scaleX = EdgeStretch.scaleFor(stretch, size.width)
        transformOrigin = TransformOrigin(EdgeStretch.pivotFor(stretch), 0.5f)
    }
    .nestedScroll(spring)
    .nestedScroll(haptics)

/**
 * The [EdgeSpring] of the scrollable whose drags show in [interactionSource] (its state's
 * `interactionSource`), on the motion scheme's `fastSpatialSpec`, without a stretch when
 * "Remove animations" is on.
 */
@Composable
fun rememberEdgeSpring(interactionSource: InteractionSource): EdgeSpring {
    val scope = rememberCoroutineScope()
    val spec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val reduceMotion = rememberAnimatorDurationScale() == 0f
    val spring = remember(scope, spec, reduceMotion) { EdgeSpring(scope, spec, reduceMotion) }
    LaunchedEffect(spring, interactionSource) {
        interactionSource.interactions.collect {
            when (it) {
                is DragInteraction.Start -> spring.onDragStart()
                is DragInteraction.Stop, is DragInteraction.Cancel -> spring.onDragEnd()
            }
        }
    }
    return spring
}
