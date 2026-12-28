// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Offset
import io.github.saltboard.core.ui.theme.contrastRatio
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertTrue
import org.junit.Test

/** The night of every sport in every setting (docs/ux-art.md 7.7), as it is under the moon. */
class NightSceneTest {
    private class Case(val motif: SportMotif, val setting: SceneSetting) {
        val all = sportArtScene(motif, setting)
        val night = all.under(SceneLight.Moon)
        val outdoor = all.parts.any { it.kind == ScenePartKind.Sun }

        fun layers(kind: ScenePartKind) =
            night.parts.filter { it.kind == kind }.flatMap { it.layers }.map(night.layers::get)

        override fun toString() = "$motif $setting"
    }

    private val cases = SportMotif.entries.flatMap { motif ->
        SceneSetting.entries.map { Case(motif, it) }
    }

    private fun check(rule: (Case) -> String?) {
        val failures = cases.mapNotNull { case -> rule(case)?.let { "$case: $it" } }
        assertTrue(failures.take(20).joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun theSunShinesByDayAndTheMoonAtNight() = check { case ->
        fun kinds(light: SceneLight) = case.all.under(light).parts.map { it.kind }.toSet()
        val day = kinds(SceneLight.Sun)
        val night = kinds(SceneLight.Moon)
        when {
            ScenePartKind.Sun in night -> "a sun at night"
            ScenePartKind.Moon in day || ScenePartKind.Lamp in day -> "the night by day"
            case.outdoor != (ScenePartKind.Moon in night) -> "outdoor ${case.outdoor}, $night"
            else -> null
        }
    }

    @Test
    fun theMoonStandsWhereTheSunLightsTheSceneAndLiesOnTheWaterUnderIt() = check { case ->
        if (!case.outdoor) return@check null
        val sun = case.all.parts.single { it.kind == ScenePartKind.Sun }.box
        val moon = case.night.parts.single { it.kind == ScenePartKind.Moon }
        val glade = moon.layers.drop(MOON_LAYERS).map { case.night.layers[it].bounds() }
        when {
            abs(sun.centerX - moon.box.centerX) > 0.2f -> "the light comes from two sides"

            moon.box.bottom >= HORIZON - 20f -> "the moon is as low as a sun"

            glade.any { abs(it.centerX - moon.box.centerX) > 2f || it.top < HORIZON } ->
                "the reflection is not under the moon: $glade"

            else -> null
        }
    }

    @Test
    fun theStarsAreInTheSkyBehindEverythingElse() = check { case ->
        if (!case.outdoor) return@check null
        val stars = case.night.layers.drop(1).take(STAR_LAYERS)
        val points = stars.flatMap { it.rings().flatten() }
        when {
            stars.any { it.light != null } -> "stars by day"

            stars.any { layer -> layer.rings().size < 20 } -> "no field of stars"

            points.any { it.y > HORIZON - 6f } -> "a star at the horizon"

            // The top row of the scene is stretched behind the text.
            points.any { it.y in -0.5f..1f } -> "a star in the top row"

            else -> null
        }
    }

    @Test
    fun theFigureAndItsGearStandOutFromTheNight() = check { case ->
        val layers = case.night.layers
        val core = sportCore(case.motif, case.setting)
        val shapes = layers.map { layer -> layer.rings() to layer.bounds() }
        val moving = case.night.parts.filter { it.kind !in LAMPS }.flatMap { it.layers }
        val pieces = layers.indices.filter { i ->
            val colour = (layers[i].dark as? ArtPaint.Solid)?.argb
            i !in moving && colour in PIECES &&
                core.boxes.any { it.grown(1f).holds(shapes[i].second) }
        }
        val behind = layers.indices.filter { i ->
            i !in moving && i !in pieces && i < (pieces.lastOrNull() ?: 0)
        }
        fun ground(at: Offset): Int = behind.fold(0xFF000000.toInt()) { under, i ->
            val (rings, box) = shapes[i]
            val inside = at.x in box.left..box.right && at.y in box.top..box.bottom &&
                rings.count { it.holds(at) } % 2 == 1
            if (inside) checkNotNull(layers[i].dark).over(under, at) else under
        }
        // A mitten may be in the beam of the headlamp, so each colour is taken as a whole.
        pieces.groupBy { (layers[it].dark as ArtPaint.Solid).argb }.map { (colour, same) ->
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
                whole >= SHORT && clear < whole * (if (colour == INK) MOST_OF_INK else MOST_OF_GEAR)
            }
        }.firstOrNull { it != null }
    }

    private fun ArtLayer.bounds(): SceneBox {
        val points = rings().flatten()
        return SceneBox(
            points.minOf { it.x },
            points.minOf { it.y },
            points.maxOf { it.x },
            points.maxOf { it.y },
        )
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
        const val HORIZON = 124f

        /** The light in the air, the disc and its lit part; the reflection comes after them. */
        const val MOON_LAYERS = 3
        const val STAR_LAYERS = 2

        /** The parts whose light falls on what is behind the figure. */
        val LAMPS = setOf(ScenePartKind.Lamp, ScenePartKind.Headlamp)

        /** The colours of a person and of the gear (design/sport-art/art.py `PAL`). */
        const val INK = 0xFFCFE6F2
        val PIECES = setOf(INK, 0xFFFF8F52, 0xFFFFC24B, 0xFFFF8A90, 0xFFEEF6F8)

        /** The share of a person's outline: the rest crosses court lines, snow tracks, foam or gear. */
        const val MOST_OF_INK = 0.8

        /** The same for gear, more of which lies before other gear, the own spray or a beam. */
        const val MOST_OF_GEAR = 0.6

        /** Viewport units: a colour with a shorter outline only decorates a larger piece. */
        const val SHORT = 25.0
    }
}
