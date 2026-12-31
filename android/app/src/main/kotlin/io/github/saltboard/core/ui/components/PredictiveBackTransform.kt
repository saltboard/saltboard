// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign

/*
 * Material 3 predictive back for full-screen surfaces (design.md §2.4 "Predictive back"), as pure
 * math so it can be unit-tested. The composables in `navigation/PredictiveBackFrame.kt` feed it the
 * gesture and draw the result with `graphicsLayer`.
 *
 * While the back gesture is dragged the outgoing screen becomes a card: it scales down to 90 %,
 * moves away from the edge the swipe started at (keeping an 8 dp margin), follows the finger up or
 * down by at most 24 dp and rounds its corners to the extra-large shape. The screen beneath is
 * dimmed and slides in from a small parallax offset. After the gesture commits the card keeps going
 * and fades out; after a cancel the gesture progress springs back to 0. The numbers are the ones
 * Material 3 uses for the search bar's predictive back (`SearchBar.kt` in material3).
 */

/**
 * Edge the back swipe started at, as reported by the system. [None] for 3-button or keyboard back.
 */
enum class SwipeEdge { Left, Right, None }

/** The look of the outgoing (or beneath) screen for one frame of a predictive-back gesture. */
data class PredictiveBackFrame(
    /**
     * Uniform scale around the centre, 0.9..1 (slightly above 1 during the cancel spring's
     * overshoot).
     */
    val scale: Float = 1f,
    /** Horizontal move in px, positive = to the right. Physical, not mirrored in RTL. */
    val translationX: Float = 0f,
    /** Vertical move in px, positive = down. */
    val translationY: Float = 0f,
    /** Corner radius in px (0 = the full-screen square corners). */
    val cornerRadius: Float = 0f,
    /** Opacity of the screen, 0..1. */
    val alpha: Float = 1f,
    /** Opacity of the scrim over the screen (only the screen beneath uses it), 0..1. */
    val scrimAlpha: Float = 0f,
)

/** Constants and transforms of the predictive-back card. */
object PredictiveBackTransform {
    /** Smallest scale of the outgoing card (Material: 90 %). */
    const val MIN_SCALE = 0.9f

    /** Horizontal travel of the card as a fraction of the width, before the margin is taken off. */
    const val MAX_OFFSET_X_FRACTION = 1f / 20f

    /** Extra shrink of the card while it leaves after a commit (so it ends at 90 % × 95 %). */
    const val COMMIT_EXTRA_SHRINK = 0.05f

    /**
     * Extra horizontal travel of the card while it leaves after a commit, as a fraction of the
     * width.
     */
    const val COMMIT_TRAVEL_FRACTION = 0.1f

    /**
     * Parallax of the screen beneath: it starts this fraction of the width toward the swipe edge.
     */
    const val BENEATH_PARALLAX_FRACTION = 0.04f

    /** Strongest dimming of the screen beneath while the card is held (Material scrim at 20 %). */
    const val BENEATH_SCRIM_ALPHA = 0.2f

    /** Material's predictive-back progress curve (`PredictiveBack.transform` in material3). */
    private val Easing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)

    /**
     * Eased gesture progress. [progress] is the system's 0..1 back progress; values below 0 (the
     * overshoot of the cancel spring) pass through linearly so the card can bounce slightly past
     * full size.
     */
    fun ease(progress: Float): Float = if (progress <=
        0f
    ) {
        progress
    } else {
        Easing.transform(min(progress, 1f))
    }

    /**
     * The outgoing screen.
     *
     * @param progress gesture progress, 0..1 (may dip below 0 while springing back after a cancel).
     * @param commit how far the post-commit exit has run, 0..1 (spatial spring, may overshoot 1 a
     *   little).
     * @param fade how far the post-commit fade has run, 0..1.
     * @param edge the edge the swipe started at; the card moves away from it.
     * @param width screen width in px.
     * @param height screen height in px.
     * @param touchDeltaY finger movement since the gesture started, px, positive = down.
     * @param minMargin the margin the card keeps from the screen edge, px (Material: 8 dp).
     * @param maxOffsetY the largest vertical follow, px (Material: 24 dp).
     * @param maxCorner the corner radius at full progress, px (the extra-large shape).
     */
    fun outgoing(
        progress: Float,
        commit: Float,
        fade: Float,
        edge: SwipeEdge,
        width: Float,
        height: Float,
        touchDeltaY: Float,
        minMargin: Float,
        maxOffsetY: Float,
        maxCorner: Float,
    ): PredictiveBackFrame {
        val eased = ease(progress)
        val direction = edge.direction()
        val gestureScale = 1f - (1f - MIN_SCALE) * eased
        val scale = gestureScale * (1f - COMMIT_EXTRA_SHRINK * commit)
        val maxOffsetX = max(0f, width * MAX_OFFSET_X_FRACTION - minMargin)
        val translationX =
            direction * (maxOffsetX * eased + width * COMMIT_TRAVEL_FRACTION * commit)
        val translationY = offsetY(gestureScale, height, touchDeltaY, minMargin, maxOffsetY)
        return PredictiveBackFrame(
            scale = scale,
            translationX = translationX,
            translationY = translationY,
            cornerRadius = maxCorner * eased.coerceIn(0f, 1f),
            alpha = (1f - fade).coerceIn(0f, 1f),
        )
    }

    /**
     * The screen beneath: it slides from a small parallax offset toward its place and is dimmed
     * while the card is held; both settle as the commit runs.
     *
     * @param progress gesture progress, 0..1.
     * @param commit how far the post-commit settle has run, 0..1.
     * @param edge the edge the swipe started at.
     * @param width screen width in px.
     */
    fun beneath(
        progress: Float,
        commit: Float,
        edge: SwipeEdge,
        width: Float,
    ): PredictiveBackFrame {
        val eased = ease(progress).coerceIn(0f, 1f)
        val remaining = (1f - commit).coerceIn(0f, 1f)
        return PredictiveBackFrame(
            translationX =
                -edge.direction() * width * BENEATH_PARALLAX_FRACTION * (1f - eased) * remaining,
            scrimAlpha = BENEATH_SCRIM_ALPHA * remaining,
        )
    }

    /**
     * Vertical follow (Material's search-bar rule): the card moves with the finger by the share of
     * the screen height the finger travelled, at most [maxOffsetY] and never closer than
     * [minMargin] to the top or bottom edge of the scaled card's free space.
     */
    private fun offsetY(
        scale: Float,
        height: Float,
        touchDeltaY: Float,
        minMargin: Float,
        maxOffsetY: Float,
    ): Float {
        if (height <= 0f || touchDeltaY == 0f) return 0f
        val freeSpace = max(0f, height * (1f - scale) / 2f - minMargin)
        val limit = min(freeSpace, maxOffsetY)
        val yProgress = min(1f, abs(touchDeltaY) / height)
        return sign(touchDeltaY) * limit * yProgress
    }

    /**
     * +1 when the card moves right (swipe from the left edge), -1 for the right edge, 0 without an
     * edge.
     */
    private fun SwipeEdge.direction(): Float = when (this) {
        SwipeEdge.Left -> 1f
        SwipeEdge.Right -> -1f
        SwipeEdge.None -> 0f
    }
}
