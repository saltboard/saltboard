// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Offset
import io.github.saltboard.core.ui.theme.contrastRatio
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The people and their gear stand out in every sport and setting under the high sun and the moon
 * (docs/ux-art.md 7.7).
 */
class SceneReadableTest {
    private class Case(val motif: SportMotif, val setting: SceneSetting, val light: SceneLight) {
        val scene = sportArtScene(motif, setting).under(light)

        override fun toString() = "$motif $setting $light"
    }

    private val cases = SportMotif.entries.flatMap { motif ->
        sceneSettings(motif).flatMap { setting -> PIECES.keys.map { Case(motif, setting, it) } }
    }

    private fun check(rule: (Case) -> String?) {
        val failures = cases.mapNotNull { case -> rule(case)?.let { "$case: $it" } }
        assertTrue(failures.take(20).joinToString("\n"), failures.isEmpty())
    }

    /** The colour that meets what is behind the layer [i] of [case]: its contour, or its own. */
    private fun edge(case: Case, i: Int): Long? =
        when (val paint = case.scene.layers[i].paint(case.light)) {
            is ArtPaint.Solid -> paint.argb
            is ArtPaint.Outlined -> sceneFigureInk(dark = false)
            else -> null
        }

    @Test
    fun whatHasAContourStandsOutFromItAndHasOneByDayOnly() {
        val layers = cases.flatMap { it.scene.layers }
        val outlined = layers.mapNotNull { it.day as? ArtPaint.Outlined }.map { it.argb }.toSet()
        assertTrue("$outlined", outlined.size >= 4)
        outlined.forEach {
            val contrast = contrastRatio(it.toInt(), sceneFigureInk(dark = false).toInt())
            assertTrue("%08X has %.1f:1".format(it, contrast), contrast >= 3.0)
        }
        assertTrue(layers.none { it.light is ArtPaint.Outlined || it.dark is ArtPaint.Outlined })
    }

    @Test
    fun theFigureAndItsGearStandOut() = check { case ->
        val layers = case.scene.layers
        val core = sportCore(case.motif, case.setting)
        val shapes = layers.map { layer -> layer.rings() to layer.bounds() }
        val colours = PIECES.getValue(case.light)
        val ink = colours.first()
        val moving = case.scene.parts.filter { it.kind !in LAMPS }.flatMap { it.layers }
        val pieces = layers.indices.filter { i ->
            val colour = edge(case, i)
            i !in moving && colour in colours &&
                core.boxes.any { it.grown(1f).holds(shapes[i].second) }
        }
        val behind = layers.indices.filter { i ->
            i !in moving && i !in pieces && i < (pieces.lastOrNull() ?: 0)
        }
        fun ground(at: Offset): Int = behind.fold(0xFF000000.toInt()) { under, i ->
            val (rings, box) = shapes[i]
            val inside = at.x in box.left..box.right && at.y in box.top..box.bottom &&
                rings.count { it.holds(at) } % 2 == 1
            if (inside) checkNotNull(layers[i].paint(case.light)).over(under, at) else under
        }
        // A mitten may be in the beam of the headlamp, so each colour is taken as a whole.
        pieces.groupBy { checkNotNull(edge(case, it)) }.map { (colour, same) ->
            val around = same.flatMap { i -> shapes[i].first.flatMap { it.around() } }
                .filter { (at, _) ->
                    pieces.none { p -> shapes[p].first.any { ring -> ring.holds(at) } }
                }
            fun length(edges: List<Pair<Offset, Float>>) = edges.sumOf { it.second.toDouble() }
            val whole = length(around)
            val clear = length(
                around.filter { (at, _) -> contrastRatio(colour.toInt(), ground(at)) >= 3.0 },
            )
            "%08X stands out along %.0f of %.0f units".format(colour, clear, whole).takeIf {
                whole >= SHORT && clear < whole * (if (colour == ink) MOST_OF_INK else MOST_OF_GEAR)
            }
        }.firstOrNull { it != null }
    }

    /** Points a little outside this ring, one beside each edge, with the length of the edge. */
    private fun List<Offset>.around(): List<Pair<Offset, Float>> = indices.mapNotNull { i ->
        val a = this[i]
        val b = this[(i + 1) % size]
        val length = hypot(b.x - a.x, b.y - a.y)
        if (length < 0.4f) return@mapNotNull null
        val middle = (a + b) / 2f
        val side = Offset(b.y - a.y, a.x - b.x) / length * 0.8f
        listOf(middle + side, middle - side).firstOrNull { !holds(it) }?.let { it to length }
    }

    private fun List<Offset>.holds(at: Offset): Boolean {
        var inside = false
        for (i in indices) {
            val a = this[i]
            val b = this[(i + 1) % size]
            if (a.y > at.y != b.y > at.y && at.x < (b.x - a.x) * (at.y - a.y) / (b.y - a.y) + a.x) {
                inside = !inside
            }
        }
        return inside
    }

    /** The opaque colour of this paint at [at] over the colour [under]. */
    private fun ArtPaint.over(under: Int, at: Offset): Int {
        val argb = when (this) {
            is ArtPaint.Solid -> argb.toInt()

            is ArtPaint.Outlined -> argb.toInt()

            is ArtPaint.Linear -> {
                val dx = x1 - x0
                val dy = y1 - y0
                stops.at(((at.x - x0) * dx + (at.y - y0) * dy) / (dx * dx + dy * dy))
            }

            is ArtPaint.Radial -> {
                val angle = Math.toRadians(turn.toDouble())
                val c = cos(angle).toFloat()
                val s = sin(angle).toFloat()
                val dx = at.x - x
                val dy = at.y - y
                stops.at(hypot((dx * c + dy * s) / rx, (dy * c - dx * s) / ry))
            }
        }
        return blendArgb(under, argb, (argb ushr 24) / 255f)
    }

    private fun List<Pair<Float, Long>>.at(t: Float): Int {
        val next = indexOfFirst { it.first >= t }
        if (next == 0) return first().second.toInt()
        if (next < 0) return last().second.toInt()
        val (a, from) = this[next - 1]
        val (b, to) = this[next]
        val share = (t - a) / (b - a)
        val alpha = (from.toInt() ushr 24) * (1 - share) + (to.toInt() ushr 24) * share
        return blendArgb(from.toInt(), to.toInt(), share) and 0xFFFFFF or (alpha.toInt() shl 24)
    }

    private companion object {
        /** The parts whose light falls on what is behind the figure. */
        val LAMPS = setOf(ScenePartKind.Lamp, ScenePartKind.Headlamp)

        /** The colours of a person, first, and of the gear (design/sport-art/art.py `PAL`). */
        val PIECES = mapOf(
            SceneLight.HighSun to
                setOf(0xFF0B3550, 0xFFFF7A3D, 0xFFFFC24B, 0xFFE8505B, 0xFFFFFFFF),
            SceneLight.Moon to setOf(0xFFCFE6F2, 0xFFFF8F52, 0xFFFFC24B, 0xFFFF8A90, 0xFFEEF6F8),
        )

        /**
         * The share of a person's outline: the rest crosses court lines, snow tracks, foam or gear.
         */
        const val MOST_OF_INK = 0.8

        /** The same for gear, more of which lies before other gear, the own spray or a beam. */
        const val MOST_OF_GEAR = 0.6

        /** Viewport units: a colour with a shorter outline only decorates a larger piece. */
        const val SHORT = 25.0
    }
}
