// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The M3 predictive-back card math ([PredictiveBackTransform]): progress → scale, move, corners,
 * fade.
 */
class PredictiveBackTransformTest {
    private val width = 1080f
    private val height = 2400f
    private val margin = 21f // 8 dp at 2.625x
    private val maxOffsetY = 63f // 24 dp
    private val corner = 73.5f // 28 dp

    private fun outgoing(
        progress: Float,
        edge: SwipeEdge = SwipeEdge.Left,
        commit: Float = 0f,
        fade: Float = 0f,
        touchDeltaY: Float = 0f,
    ) = PredictiveBackTransform.outgoing(
        progress = progress,
        commit = commit,
        fade = fade,
        edge = edge,
        width = width,
        height = height,
        touchDeltaY = touchDeltaY,
        minMargin = margin,
        maxOffsetY = maxOffsetY,
        maxCorner = corner,
    )

    @Test
    fun atRestTheScreenIsUntouched() {
        assertEquals(PredictiveBackFrame(), outgoing(0f))
    }

    @Test
    fun fullProgressShrinksToNinetyPercentWithExtraLargeCorners() {
        val frame = outgoing(1f)
        assertEquals(0.9f, frame.scale, 1e-4f)
        assertEquals(corner, frame.cornerRadius, 1e-3f)
        assertEquals(1f, frame.alpha, 0f)
        // width / 20 - 8 dp margin, away from the left edge (to the right).
        assertEquals(width / 20f - margin, frame.translationX, 1e-3f)
    }

    @Test
    fun theCardMovesAwayFromTheEdgeTheSwipeStartedAt() {
        assertTrue(outgoing(0.5f, SwipeEdge.Left).translationX > 0f)
        assertTrue(outgoing(0.5f, SwipeEdge.Right).translationX < 0f)
        assertEquals(0f, outgoing(0.5f, SwipeEdge.None).translationX, 0f)
        assertEquals(
            -outgoing(0.5f, SwipeEdge.Left).translationX,
            outgoing(0.5f, SwipeEdge.Right).translationX,
            1e-4f,
        )
    }

    @Test
    fun progressIsEasedFrontLoaded() {
        // Material's (0.1, 0.1, 0, 1) curve: most of the shrink happens early in the drag.
        val eased = PredictiveBackTransform.ease(0.3f)
        assertTrue("eased $eased", eased > 0.3f && eased < 1f)
        assertEquals(0f, PredictiveBackTransform.ease(0f), 0f)
        assertEquals(1f, PredictiveBackTransform.ease(1f), 1e-4f)
        assertEquals(1f, PredictiveBackTransform.ease(1.5f), 1e-4f)
        val frames = listOf(0.1f, 0.3f, 0.6f, 0.9f).map { outgoing(it).scale }
        assertEquals(frames.sortedDescending(), frames)
    }

    @Test
    fun cancelOvershootBouncesPastFullSizeWithoutNegativeCorners() {
        val frame = outgoing(-0.05f)
        assertTrue("scale ${frame.scale}", frame.scale > 1f)
        assertEquals(0f, frame.cornerRadius, 0f)
    }

    @Test
    fun verticalFollowIsCappedAt24dpAndKeepsItsDirection() {
        val down = outgoing(1f, touchDeltaY = height)
        val up = outgoing(1f, touchDeltaY = -height)
        assertEquals(maxOffsetY, down.translationY, 1e-3f)
        assertEquals(-maxOffsetY, up.translationY, 1e-3f)
        val small = outgoing(1f, touchDeltaY = height / 10f)
        assertEquals(maxOffsetY / 10f, small.translationY, 1e-3f)
        // No room yet at the start of the gesture: the card is still full size.
        assertEquals(0f, outgoing(0f, touchDeltaY = height).translationY, 0f)
    }

    @Test
    fun commitKeepsTheCardMovingAndFadesItOut() {
        val held = outgoing(0.5f)
        val leaving = outgoing(0.5f, commit = 1f, fade = 1f)
        assertTrue(leaving.scale < held.scale)
        assertTrue(leaving.translationX > held.translationX)
        assertEquals(0f, leaving.alpha, 0f)
        // A spring overshooting the fade never gives a negative alpha.
        assertEquals(0f, outgoing(0.5f, commit = 1.05f, fade = 1.05f).alpha, 0f)
    }

    @Test
    fun theScreenBeneathIsDimmedAndSlidesFromAParallaxOffset() {
        val start = PredictiveBackTransform.beneath(0f, 0f, SwipeEdge.Left, width)
        assertEquals(
            -width * PredictiveBackTransform.BENEATH_PARALLAX_FRACTION,
            start.translationX,
            1e-3f,
        )
        assertEquals(PredictiveBackTransform.BENEATH_SCRIM_ALPHA, start.scrimAlpha, 0f)
        val end = PredictiveBackTransform.beneath(1f, 0f, SwipeEdge.Left, width)
        assertEquals(0f, end.translationX, 1e-3f)
        val right = PredictiveBackTransform.beneath(0f, 0f, SwipeEdge.Right, width)
        assertEquals(-start.translationX, right.translationX, 1e-3f)
    }

    @Test
    fun commitSettlesTheScreenBeneath() {
        val settled = PredictiveBackTransform.beneath(0.3f, 1f, SwipeEdge.Left, width)
        assertEquals(0f, settled.translationX, 1e-3f)
        assertEquals(0f, settled.scrimAlpha, 0f)
    }
}
