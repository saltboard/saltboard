// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

/**
 * A rectangle in a sport scene's viewport units (600 × 216) or in pixels of the share image:
 * [left]..[right] across, [top]..[bottom] down.
 */
data class SceneBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f

    fun union(other: SceneBox) = SceneBox(
        minOf(left, other.left),
        minOf(top, other.top),
        maxOf(right, other.right),
        maxOf(bottom, other.bottom),
    )

    /** This box with [margin] more on every side. */
    fun grown(margin: Float) =
        SceneBox(left - margin, top - margin, right + margin, bottom + margin)

    /** This box moved sideways by [dx]. */
    fun moved(dx: Float) = copy(left = left + dx, right = right + dx)

    fun overlaps(other: SceneBox): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    /** Whether [other] lies inside this box. */
    fun holds(other: SceneBox): Boolean = other.left >= left &&
        other.top >= top &&
        other.right <= right &&
        other.bottom <= bottom
}
