// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

/** Points sampled per cubic of an outline, plus its end point. */
private const val SAMPLES = 32

/**
 * Points along every cubic of [outline] ([SmoothCorners.outline]), [SAMPLES] + 1 per cubic, in
 * order, as x, y pairs: the outline as a polyline, for measuring it in tests.
 */
internal fun outlineSamples(outline: FloatArray): FloatArray {
    val cubics = outline.size / SmoothCorners.FLOATS_PER_CUBIC
    val out = FloatArray(cubics * (SAMPLES + 1) * 2)
    var k = 0
    for (c in 0 until cubics) {
        val o = c * SmoothCorners.FLOATS_PER_CUBIC
        for (s in 0..SAMPLES) {
            val t = s / SAMPLES.toFloat()
            val u = 1 - t
            val a = u * u * u
            val b = 3 * u * u * t
            val cc = 3 * u * t * t
            val d = t * t * t
            out[k++] = a * outline[o] + b * outline[o + 2] + cc * outline[o + 4] +
                d * outline[o + 6]
            out[k++] = a * outline[o + 1] + b * outline[o + 3] + cc * outline[o + 5] +
                d * outline[o + 7]
        }
    }
    return out
}
