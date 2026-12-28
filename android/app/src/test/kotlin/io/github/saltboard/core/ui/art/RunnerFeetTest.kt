// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The road runner and the trail runner are at toe-off in every scene setting, read from the generated
 * geometry: only the toe of the back foot is on the ground, inside the road, path or promenade
 * (#271), and the front foot is clear of it (#412). The generator holds the same rules for the shapes
 * it writes (design/sport-art/land_figures.py `check_stride`, art.py `check_feet`).
 */
class RunnerFeetTest {
    private data class Vertex(val x: Float, val y: Float)

    private class Runner(val layers: List<ArtLayer>, val at: Int, points: List<Vertex>) {
        private val middle = (points.minOf { it.x } + points.maxOf { it.x }) / 2f
        val height = points.maxOf { it.y } - points.minOf { it.y }

        /** The lowest points behind and ahead of the middle: the runner faces right. */
        val back = points.filter { it.x < middle }.maxBy { it.y }
        val front = points.filter { it.x >= middle }.maxBy { it.y }
    }

    private fun check(rule: (Runner) -> String?) {
        val failures = listOf(SportMotif.Run, SportMotif.Trail).flatMap { motif ->
            SceneSetting.entries.mapNotNull { setting ->
                rule(runner(motif, setting))?.let { "$motif $setting: $it" }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theFrontFootIsClearOfTheGroundInEverySetting() = check { runner ->
        val lift = (runner.back.y - runner.front.y) / runner.height
        "the front foot is $lift of the height up".takeIf { lift < 0.08f }
    }

    @Test
    fun theBackToeIsInsideTheRoadOrPathInEverySetting() = check { runner ->
        val toe = runner.back
        // The road or path is the topmost layer under the runner that holds the toe and is no
        // higher than a path is wide: a hill or the ground reaches down to the bottom.
        val edges = runner.layers.take(runner.at).map { crossings(rings(it.d), toe.x) }
        val surface = edges.lastOrNull {
            it.isNotEmpty() && toe.y in it.min()..it.max() && it.max() - it.min() in PATH_HEIGHT
        }
        when {
            surface == null -> "the toe at $toe is on no road or path"
            toe.y in surface.min() + MARGIN..surface.max() - MARGIN -> null
            else -> "the toe at $toe is at the edge of ${surface.min()}..${surface.max()}"
        }
    }

    private fun runner(motif: SportMotif, setting: SceneSetting): Runner {
        val layers = sportArtScene(motif, setting).layers
        val ink = ArtPaint.Solid(sceneFigureInk(dark = false))
        val figures = layers.indices.filter { layers[it].light == ink }
        assertEquals("$motif $setting: one figure", 1, figures.size)
        val at = figures.single()
        return Runner(layers, at, rings(layers[at].d).flatten())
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
        /** How far a road or path reaches down the picture at the runner: more than his shadow. */
        val PATH_HEIGHT = 6f..40f

        /**
         * Least distance (scene units) of the toe from the edges: past the kerb and the snow bank.
         * A little less than the generator's 2, for the rounding of the written paths.
         */
        const val MARGIN = 1.8f
    }
}
