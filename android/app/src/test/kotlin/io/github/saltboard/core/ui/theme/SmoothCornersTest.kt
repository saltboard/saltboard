// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.theme

import kotlin.math.hypot
import kotlin.math.sqrt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The smooth-corner geometry (#42, android/docs/design.md §2.3 "Smooth corners"): radius and
 * smoothing as specified, capsules and circles kept, and outlines cached by size.
 */
class SmoothCornersTest {
    @Before
    @After
    fun emptyCache() = SmoothCorners.clearCache()

    @Test
    fun theOutlineIsClosedAndInsideItsRectangle() {
        val outline = SmoothCorners.outline(W, H, RectRadii(R))
        assertTrue(outline.isNotEmpty())
        assertEquals(0, outline.size % SmoothCorners.FLOATS_PER_CUBIC)
        val first = outline[0] to outline[1]
        val last = outline[outline.size - 2] to outline[outline.size - 1]
        assertEquals(first.first, last.first, TOLERANCE)
        assertEquals(first.second, last.second, TOLERANCE)
        points(outline).forEach { (x, y) ->
            assertTrue("($x, $y) outside", x in -TOLERANCE..W + TOLERANCE)
            assertTrue("($x, $y) outside", y in -TOLERANCE..H + TOLERANCE)
        }
    }

    @Test
    fun theCornerStartsOnePlusSmoothingRadiiFromTheVertex() {
        val smooth = SmoothCorners.outline(W, H, RectRadii(R))
        // Past (1 + smoothing) · r the side is straight; before it the corner already bends.
        val cut = R * (1 + SmoothCorners.SMOOTHING)
        assertEquals(0f, topEdgeAt(smooth, cut + 1f), TOLERANCE)
        assertTrue(topEdgeAt(smooth, R) > 0.02f * R)
        // Inside the corner it runs clearly inside the circular arc (about 3 % of r at 3/4 r).
        val x = 0.75f * R
        val arc = R - sqrt(R * R - (R - x) * (R - x))
        assertTrue(topEdgeAt(smooth, x) - arc > 0.02f * R)
        // A circular corner of the same radius is straight from r on.
        val circular = SmoothCorners.outline(W, H, RectRadii(R), smoothing = 0f)
        assertEquals(0f, topEdgeAt(circular, R + 0.5f), TOLERANCE)
    }

    @Test
    fun withoutSmoothingTheCornerIsACircularArcOfTheRadius() {
        val circular = SmoothCorners.outline(W, H, RectRadii(R), smoothing = 0f)
        points(circular).filter { (x, y) -> x < R && y < R }.forEach { (x, y) ->
            assertEquals(R, hypot(R - x, R - y), ARC_TOLERANCE)
        }
    }

    @Test
    fun theSmoothCornerKeepsTheRadiusAtItsMiddle() {
        // The arc in the middle of the corner has the same centre and radius: on the diagonal the
        // two styles meet.
        val smooth = SmoothCorners.outline(W, H, RectRadii(R))
        val onDiagonal = points(smooth).zipWithNext().firstNotNullOf { (a, b) ->
            val da = a.first - a.second
            val db = b.first - b.second
            if (da * db <= 0f && a.first < R && da != db) {
                a.first + (b.first - a.first) * da / (da - db)
            } else {
                null
            }
        }
        val expected = R - R / sqrt(2f)
        assertEquals(expected, onDiagonal, DIAGONAL_TOLERANCE)
    }

    @Test
    fun aSquareWithHalfSizeCornersStaysACircle() {
        val circle = SmoothCorners.outline(SIDE, SIDE, RectRadii(SIDE / 2))
        points(circle).forEach { (x, y) ->
            assertEquals(SIDE / 2, hypot(x - SIDE / 2, y - SIDE / 2), ARC_TOLERANCE)
        }
    }

    @Test
    fun aCapsuleKeepsRoundEnds() {
        // At the centre line the end reaches the edge; near it the end is a circular arc.
        val r = H / 2
        assertEquals(0f, SmoothCorners.capsuleDepth(W, H, 0f, smooth = true), TOLERANCE)
        val d = r / 3
        val circular = r - sqrt(r * r - d * d)
        assertEquals(circular, SmoothCorners.capsuleDepth(W, H, d, smooth = false), TOLERANCE)
        assertEquals(circular, SmoothCorners.capsuleDepth(W, H, d, smooth = true), 0.005f * r)
        // Right at the top the smooth end has eased into the long side further than a circle.
        val top = r * 0.995f
        assertTrue(
            SmoothCorners.capsuleDepth(W, H, top, smooth = true) >
                SmoothCorners.capsuleDepth(W, H, top, smooth = false),
        )
        assertEquals(r, SmoothCorners.capsuleDepth(W, H, r, smooth = true), TOLERANCE)
    }

    @Test
    fun radiiThatDoNotFitAreScaledInPairs() {
        // 240 + 240 on a 300 px side: both scaled to 150, as CornerBasedShape does.
        val outline = SmoothCorners.outline(W, H, RectRadii(240f))
        assertSame(outline, SmoothCorners.outline(W, H, RectRadii(H / 2)))
    }

    @Test
    fun squareCornersStaySquare() {
        val outline = SmoothCorners.outline(W, H, RectRadii(0f, R, R, R))
        assertTrue(points(outline).any { (x, y) -> x < TOLERANCE && y < TOLERANCE })
    }

    @Test
    fun outlinesAreCachedBySizeAndRadii() {
        val first = SmoothCorners.outline(W, H, RectRadii(R))
        assertSame(first, SmoothCorners.outline(W, H, RectRadii(R)))
        assertNotSame(first, SmoothCorners.outline(W + 1f, H, RectRadii(R)))
        assertNotSame(first, SmoothCorners.outline(W, H, RectRadii(R + 1f)))
        assertEquals(3, SmoothCorners.cachedOutlines)
    }

    @Test
    fun theCacheIsBounded() {
        repeat(SmoothCorners.CACHE_SIZE + 10) { SmoothCorners.outline(W + it, H, RectRadii(R)) }
        assertEquals(SmoothCorners.CACHE_SIZE, SmoothCorners.cachedOutlines)
    }

    @Test
    fun anEmptySizeHasNoOutline() {
        assertEquals(0, SmoothCorners.outline(0f, H, RectRadii(R)).size)
    }

    /** The y of the top edge at [x] from the left (px): 0 where the side is straight. */
    private fun topEdgeAt(outline: FloatArray, x: Float): Float =
        points(outline).zipWithNext().mapNotNull { (a, b) ->
            val crosses = (a.first - x) * (b.first - x) <= 0f && a.first != b.first
            if (crosses && a.second < H / 2 && b.second < H / 2) {
                a.second + (b.second - a.second) * (x - a.first) / (b.first - a.first)
            } else {
                null
            }
        }.max()

    private companion object {
        const val W = 600f
        const val H = 300f
        const val R = 100f
        const val SIDE = 120f
        const val TOLERANCE = 0.05f

        /** Cubic arcs and their sampling stay within this of the true circle (px). */
        const val ARC_TOLERANCE = 0.15f
        const val DIAGONAL_TOLERANCE = 0.5f
        const val SAMPLES = 64

        /** Points along every cubic of [outline]. */
        fun points(outline: FloatArray): List<Pair<Float, Float>> = buildList {
            var o = 0
            while (o + SmoothCorners.FLOATS_PER_CUBIC <= outline.size) {
                for (s in 0..SAMPLES) {
                    val t = s / SAMPLES.toFloat()
                    val u = 1 - t
                    val a = u * u * u
                    val b = 3 * u * u * t
                    val c = 3 * u * t * t
                    val d = t * t * t
                    add(
                        a * outline[o] + b * outline[o + 2] + c * outline[o + 4] +
                            d * outline[o + 6] to
                            a * outline[o + 1] + b * outline[o + 3] + c * outline[o + 5] +
                            d * outline[o + 7],
                    )
                }
                o += SmoothCorners.FLOATS_PER_CUBIC
            }
        }
    }
}
