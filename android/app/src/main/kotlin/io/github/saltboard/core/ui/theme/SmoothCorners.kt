// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon

/**
 * Geometry of smooth (continuous-curvature, "superellipse") rounded rectangles: a rectangle whose
 * corners are [CornerRounding]s of `androidx.graphics.shapes` (the library `MaterialShapes` is
 * built on) with [SMOOTHING]. Pure Kotlin, so it is unit-tested on the JVM; [SaltboardCorners]
 * turns it into Compose shapes and paths (android/docs/design.md §2.3 "Smooth corners").
 *
 * A corner of radius r and smoothing s starts (1 + s) · r from the vertex instead of r: two
 * flanking curves ease from the straight side towards the circle of the same radius, so the
 * curvature grows gradually instead of jumping from 0 to 1/r. When a side is too short for
 * both corners, the library first gives up smoothing and only then radius.
 *
 * A corner of half the shorter side or more is a circular arc without smoothing: a pill has half
 * circles at its ends, and the round end of a bar with small inner corners is one, too. Over the
 * last tenth before that half the smoothing fades out, so an outline whose radius grows into a
 * half circle (the press morph of a settings row) never jumps.
 *
 * Building a polygon allocates, so outlines are cached by size and radii ([outline]): a shape is
 * built once per size it is drawn at, not once per frame.
 */
internal object SmoothCorners {
    /**
     * Corner smoothing, 0 (circular arc) … 1 (the library's maximum: no constant-radius arc left,
     * the curvature changes along the whole corner). 1, because at the same radius the library's
     * smoothing is subtle: at 0.6 the outline leaves the circular arc by under 1 % of the radius
     * (a third of a pixel on a 16 dp card), too little to judge on a phone, while at 1 the corner
     * starts 2 r from the vertex and runs up to about 3 % of r inside the arc, which shows on
     * cards, sheets and dialogs. The apex stays on the circular arc, so a corner never looks
     * sharper than its radius.
     */
    const val SMOOTHING = 1f

    /** Floats per cubic in an [outline]: anchor 0, control 0, control 1, anchor 1, each (x, y). */
    const val FLOATS_PER_CUBIC = 8

    /** Outlines kept; a screen draws far fewer distinct sizes, scrolling reuses them. */
    const val CACHE_SIZE = 256

    private val cache = object : LinkedHashMap<Key, FloatArray>(CACHE_SIZE, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, FloatArray>?) =
            size > CACHE_SIZE
    }

    /** Number of cached outlines (tests). */
    val cachedOutlines: Int get() = synchronized(cache) { cache.size }

    /** Empties the cache (tests). */
    fun clearCache() = synchronized(cache) { cache.clear() }

    /**
     * The closed outline of a [width] × [height] rectangle at the origin (px, y down) with smooth
     * [corners] (px, physical corners: the caller resolves start/end), as cubic
     * segments of [FLOATS_PER_CUBIC] floats each. Radii that do not fit are scaled down in pairs as
     * `CornerBasedShape` does, so a 50 % radius makes a capsule. The result is cached and shared:
     * never modify it.
     */
    fun outline(
        width: Float,
        height: Float,
        corners: RectRadii,
        smoothing: Float = SMOOTHING,
    ): FloatArray {
        val radii = with(corners) {
            fitted(width, height, floatArrayOf(topLeft, topRight, bottomRight, bottomLeft))
        }
        val key = Key(width, height, radii[0], radii[1], radii[2], radii[3], smoothing)
        synchronized(cache) { cache[key]?.let { return it } }
        val built = build(width, height, radii, smoothing)
        synchronized(cache) { cache[key] = built }
        return built
    }

    private fun fitted(width: Float, height: Float, radii: FloatArray): FloatArray {
        for (i in radii.indices) radii[i] = radii[i].coerceAtLeast(0f)
        // Sides clockwise from the top: (corner a, corner b, side length).
        val sides = arrayOf(
            Triple(0, 1, width),
            Triple(1, 2, height),
            Triple(2, 3, width),
            Triple(3, 0, height),
        )
        for ((a, b, length) in sides) {
            val sum = radii[a] + radii[b]
            if (sum > length && sum > 0f) {
                val scale = length / sum
                radii[a] *= scale
                radii[b] *= scale
            }
        }
        return radii
    }

    private fun build(
        width: Float,
        height: Float,
        radii: FloatArray,
        smoothing: Float,
    ): FloatArray {
        if (width <= 0f || height <= 0f) return FloatArray(0)
        val half = minOf(width, height) / 2
        val polygon = RoundedPolygon(
            vertices = floatArrayOf(0f, 0f, width, 0f, width, height, 0f, height),
            perVertexRounding = radii.map { r ->
                if (r <= 0f) {
                    CornerRounding.Unrounded
                } else {
                    val left = (half - FULL_TOLERANCE - r) / (half * FADE)
                    CornerRounding(r, smoothing * left.coerceIn(0f, 1f))
                }
            },
            centerX = width / 2,
            centerY = height / 2,
        )
        val cubics = polygon.cubics
        val out = FloatArray(cubics.size * FLOATS_PER_CUBIC)
        cubics.forEachIndexed { i, c ->
            val o = i * FLOATS_PER_CUBIC
            out[o] = c.anchor0X
            out[o + 1] = c.anchor0Y
            out[o + 2] = c.control0X
            out[o + 3] = c.control0Y
            out[o + 4] = c.control1X
            out[o + 5] = c.control1Y
            out[o + 6] = c.anchor1X
            out[o + 7] = c.anchor1Y
        }
        return out
    }

    /** A radius this close (px) to half the shorter side is that half, up to pixel rounding. */
    private const val FULL_TOLERANCE = 0.5f

    /** The share of half the shorter side over which the smoothing fades out before it. */
    private const val FADE = 0.1f

    private const val LOAD_FACTOR = 0.75f

    private data class Key(
        val width: Float,
        val height: Float,
        val topLeft: Float,
        val topRight: Float,
        val bottomRight: Float,
        val bottomLeft: Float,
        val smoothing: Float,
    )
}

/**
 * Corner radii of a rectangle in px, by physical corner (the caller maps start/end through the
 * layout direction).
 */
data class RectRadii(
    val topLeft: Float,
    val topRight: Float,
    val bottomRight: Float,
    val bottomLeft: Float,
) {
    /** All four corners [radius]. */
    constructor(radius: Float) : this(radius, radius, radius, radius)
}
