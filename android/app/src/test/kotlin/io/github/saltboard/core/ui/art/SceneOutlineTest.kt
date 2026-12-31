// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Offset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The curves between the points of a scene's outlines: nobody sees a corner in a full-size image.
 */
class SceneOutlineTest {
    private val scenes = SportMotif.entries.flatMap { motif ->
        sceneSettings(motif).map { Triple(motif, it, sportArtScene(motif, it)) }
    }

    @Test
    fun theSunAndTheMoonAreRound() {
        listOf(ScenePartKind.Sun to 0, ScenePartKind.Moon to 1).forEach { (kind, disc) ->
            val discs = scenes.mapNotNull { (_, _, scene) ->
                scene.parts.firstOrNull { it.kind == kind }?.let {
                    scene.layers[it.layers[disc]].d to it.box
                }
            }.distinct()
            assertTrue("$kind", discs.isNotEmpty())
            discs.forEach { (d, box) ->
                val points = outlineRings(d).single()
                val top = box.top
                val x = box.centerX
                // The sun has gone down behind the horizon a little.
                val y = if (kind == ScenePartKind.Sun) SUN_Y else (top + box.bottom) / 2
                val round = curve(points).filter { kind == ScenePartKind.Moon || it.y < HORIZON }
                val off = round.maxOf { abs(hypot(it.x - x, it.y - y) - (y - top)) }
                assertTrue("$kind at $x is $off off a circle", off < ROUND)
            }
        }
    }

    @Test
    fun theCrescentHasTwoSmoothEdgesAndSharpTips() {
        val crescents = scenes.mapNotNull { (_, _, scene) ->
            scene.parts.firstOrNull { it.kind == ScenePartKind.Moon }?.let {
                val middle = Offset(it.box.centerX, (it.box.top + it.box.bottom) / 2)
                middle to outlineRings(scene.layers[it.layers[2]].d).single()
            }
        }.distinct()
        assertTrue(crescents.isNotEmpty())
        crescents.forEach { (middle, points) ->
            // The tips are the ends of a diameter; between them half a circle and half an ellipse.
            val (a, b) = points.flatMap { p -> points.map { p to it } }
                .maxBy { (p, q) -> hypot(p.x - q.x, p.y - q.y) }
            val radius = hypot(a.x - b.x, a.y - b.y) / 2
            listOf(a, b).forEach {
                assertEquals("a tip", MOON_R, hypot(it.x - middle.x, it.y - middle.y), 0.02f)
            }
            val along = (a - b) / (2 * radius)
            val across = Offset(along.y, -along.x)
            val lit = if (points.map { (it - middle).dot(across) }.maxBy(::abs) > 0) 1f else -1f
            fun edge(width: Float) = (-90..90).map { t ->
                val angle = t * PI.toFloat() / 180
                middle + across * (lit * width * cos(angle)) + along * (MOON_R * sin(angle))
            }
            val whole = edge(MOON_R) + edge(MOON_R * INNER)
            val drawn = curve(points)
            fun List<Offset>.far(from: List<Offset>) = maxOf { p ->
                from.minOf { hypot(p.x - it.x, p.y - it.y) }
            }
            // The points of either curve lie up to 0.16 apart.
            assertTrue("off by ${drawn.far(whole)}", drawn.far(whole) < CRESCENT)
            assertTrue("misses ${whole.far(drawn)}", whole.far(drawn) < 2 * CRESCENT)
            val steps = outlineSteps(points)
            val angles = points.indices.filter { points[it] != a && points[it] != b }.map { i ->
                val last = steps[(i + steps.size - 1) % steps.size]
                angle(points[i] - last.into, steps[i].out - points[i])
            }
            assertTrue("$angles", angles.all { it < VISIBLE })
        }
    }

    private fun Offset.dot(other: Offset) = x * other.x + y * other.y

    @Test
    fun theWavesOfTheSeaHaveNoVisibleAngle() {
        val angles = scenes.filter { (motif, setting) ->
            motif.isWater && setting in setOf(SceneSetting.Tropical, SceneSetting.Coast)
        }.flatMap { (motif, setting, scene) ->
            scene.layers.flatMap { outlineRings(it.d) }
                .filter { ring -> ring.maxOf { it.x } - ring.minOf { it.x } >= WIDE }
                .flatMap { ring ->
                    val steps = outlineSteps(ring)
                    steps.indices.filter { i ->
                        val from = ring[i]
                        val last = (i + ring.size - 1) % ring.size
                        // What is meant to be a corner turns more from edge to edge.
                        angle(from - ring[last], steps[i].to - from) <= REAL_CORNER &&
                            angle(from - steps[last].into, steps[i].out - from) >= VISIBLE
                    }.map { "$motif $setting ${ring[it]}" }
                }
        }
        assertEquals(emptyList<String>(), angles)
    }

    @Test
    fun aCircleOfFewPointsStaysACircleAndASquareASquare() {
        val circle = List(12) {
            val a = it * PI.toFloat() / 6
            Offset(20f + 5f * cos(a), 30f + 5f * sin(a))
        }
        curve(circle).forEach { assertEquals(5f, hypot(it.x - 20f, it.y - 30f), 0.005f) }
        val square = listOf(Offset(0f, 0f), Offset(9f, 0f), Offset(9f, 9f), Offset(0f, 9f))
        curve(square).forEach { at ->
            val edge = minOf(abs(at.x), abs(at.y), abs(at.x - 9f), abs(at.y - 9f))
            assertEquals(0f, edge, 0.001f)
        }
    }

    @Test
    fun aLongStraightEdgeBesideACurveStaysStraight() {
        // An arm: a slight bend at the elbow between two long edges.
        val arm =
            listOf(
                Offset(0f, 0f),
                Offset(15f, 0f),
                Offset(29f, 5f),
                Offset(28f, 8f),
                Offset(0f, 3f),
            )
        curve(arm).filter {
            it.x in 1f..14f && it.y < 1f
        }.forEach { assertEquals(0f, it.y, 0.001f) }
    }

    @Test
    fun theStepsOfTheDataAddUpInWholeTenths() {
        assertEquals(
            listOf(
                listOf(Offset(-0.5f, 2f), Offset(0.2f, 2f), Offset(0.2f, 1.1f)),
                listOf(Offset(1.2f, 1f), Offset(4.2f, 1f), Offset(4.2f, 3.5f)),
            ),
            outlineRings("M-0.5,2l0.7,0 0,-0.9m1,-0.1l3,0 0,2.5"),
        )
    }

    /** Points along the closed curve through [points]. */
    private fun curve(points: List<Offset>): List<Offset> =
        outlineSteps(points).flatMapIndexed { i, (out, into, to) ->
            (0..8).map { it / 8f }.map { t ->
                val s = 1 - t
                points[i] * (s * s * s) + out * (3 * s * s * t) + into * (3 * s * t * t) +
                    to * (t * t * t)
            }
        }

    /** The angle between two directions, in degrees. */
    private fun angle(a: Offset, b: Offset): Float =
        abs(atan2(a.x * b.y - a.y * b.x, a.x * b.x + a.y * b.y)) * 180f / PI.toFloat()

    private companion object {
        const val HORIZON = 123.9f

        /** The middle of the sun, just below the horizon (design/sport-art). */
        const val SUN_Y = 126f

        /** Viewport units: about a third of a pixel at the largest scale of a share image. */
        const val ROUND = 0.08f

        /**
         * The radius of the moon and the half width of its inner edge (design/sport-art/sky.py).
         */
        const val MOON_R = 9f
        const val INNER = 0.28f

        /** Viewport units: half a pixel at the largest scale, with the gaps between the points. */
        const val CRESCENT = 0.1f

        /** A wave or the edge of its foam runs across most of a post. */
        const val WIDE = 150f

        /** Degrees: what an eye finds, and what is meant to be a corner. */
        const val VISIBLE = 3f
        const val REAL_CORNER = 25f
    }
}
