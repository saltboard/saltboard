// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The road runner and the trail runner stand with both feet on their road or path in every scene
 * setting (#271), read from the generated geometry. The generator holds the same rule for the
 * shapes it writes (design/sport-art/art.py `check_feet`).
 */
class RunnerFeetTest {
    private data class Vertex(val x: Float, val y: Float)

    @Test
    fun bothFeetStandInsideTheRoadOrPathInEverySetting() {
        val failures = listOf(SportMotif.Run, SportMotif.Trail).flatMap { motif ->
            SceneSetting.entries.flatMap { setting -> failuresOf(motif, setting) }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun failuresOf(motif: SportMotif, setting: SceneSetting): List<String> {
        val layers = sportArtScene(motif, setting).layers
        val ink = ArtPaint.Solid(sceneFigureInk(dark = false))
        val figures = layers.filter { it.light == ink }
        assertEquals("$motif $setting: one figure", 1, figures.size)
        val figure = rings(figures.single().d).flatten()
        val left = figure.minOf { it.x }
        val right = figure.maxOf { it.x }
        // The road or path is the first layer that leaves through the left edge of the scene, passes
        // under the figure and ends before the right edge: grounds and hills span the whole width.
        val surface = layers.map { rings(it.d) }.first { shape ->
            val points = shape.flatten()
            points.minOf { it.x } <= SCENE_LEFT && points.maxOf { it.x } in right..SCENE_RIGHT
        }
        // The runner is mid-stride: the lowest point on each side of the middle is a sole.
        val (back, front) = figure.partition { it.x < (left + right) / 2f }
        return listOf(back, front).mapNotNull { side ->
            val sole = side.maxBy { it.y }
            val edges = crossings(surface, sole.x)
            val top = edges.min() + MARGIN
            val bottom = edges.max() - MARGIN
            "$motif $setting: sole at (${sole.x}, ${sole.y}), surface $top..$bottom"
                .takeIf { sole.y !in top..bottom }
        }
    }

    /** The rings of generated path data: absolute `M`, `L` and `Z` only. */
    private fun rings(d: String): List<List<Vertex>> =
        d.split('Z').filter { it.isNotEmpty() }.map { ring ->
            ring.drop(1).split('L').map { point ->
                val (x, y) = point.split(',')
                Vertex(x.toFloat(), y.toFloat())
            }
        }

    /** The y values where the outline of [shape] crosses the vertical line at [x]. */
    private fun crossings(shape: List<List<Vertex>>, x: Float): List<Float> =
        shape.flatMap { ring ->
            ring.zip(ring.drop(1) + ring.first()).mapNotNull { (a, b) ->
                if ((a.x <= x) == (b.x <= x)) return@mapNotNull null
                a.y + (b.y - a.y) * (x - a.x) / (b.x - a.x)
            }
        }

    private companion object {
        /** The sides of the scene's shapes, a little inside: full-width layers reach both. */
        const val SCENE_LEFT = -400f
        const val SCENE_RIGHT = 1000f

        /**
         * Least distance (scene units) of a sole from the edges: past the kerb and the snow bank.
         * A little less than the generator's 2, for the rounding of the written paths.
         */
        const val MARGIN = 1.8f
    }
}
