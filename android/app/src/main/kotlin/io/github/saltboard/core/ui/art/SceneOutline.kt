// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * The outlines of the sport scenes. The data holds the points of each shape; between them the outline
 * is a curve, so a sun is round and a wave smooth in an image 1080 px wide without more points.
 * `curved` in design/sport-art/out.py draws the same curves for the previews.
 */

/** An outline that turns more than this (radians) at a point has a corner there. */
private const val CORNER = 40f / 180f * PI.toFloat()

/** An edge that a curve would leave by more than this (viewport units) is a straight one. */
private const val BULGE = 0.4f

/** From one point of an outline to the next one, [to]: a curve with the handles [out] and [into]. */
internal data class OutlineStep(val out: Offset, val into: Offset, val to: Offset)

/**
 * The rings of the outline [d] of a generated layer. It is `Mx,y`, then for each ring `l` with the steps
 * from point to point, and `m` with the step to the next ring (design/sport-art/out.py `shape`). The
 * numbers are whole tenths, which are added up as such.
 */
internal fun outlineRings(d: String): List<List<Offset>> {
    var x = 0
    var y = 0
    fun move(pair: String): Offset {
        val comma = pair.indexOf(',')
        x += tenths(pair, 0, comma)
        y += tenths(pair, comma + 1, pair.length)
        return Offset(x / 10f, y / 10f)
    }
    val first = d.indexOf('l')
    move(d.substring(1, first))
    return d.substring(first).split('m').mapIndexed { i, ring ->
        val (step, steps) = ring.split('l')
        if (i > 0) move(step)
        listOf(Offset(x / 10f, y / 10f)) + steps.split(' ').map(::move)
    }
}

/** The number in [text] from [start] to [end], which has at most one decimal, in tenths. */
private fun tenths(text: String, start: Int, end: Int): Int {
    val point = text.indexOf('.', start).takeIf { it in start until end }
    val whole = text.substring(start, point ?: end)
    val value = abs(whole.ifEmpty { "0" }.toIntOrNull() ?: 0) * 10 +
        (point?.let { text[it + 1].digitToInt() } ?: 0)
    return if (whole.startsWith('-')) -value else value
}

/**
 * The closed curve through [points]. At each of them it has the direction of the circle through the point
 * and its two neighbours, so a circle stays one; a corner and a long straight edge stay as they are.
 */
internal fun outlineSteps(points: List<Offset>): List<OutlineStep> {
    val n = points.size
    val edges = List(n) { points[(it + 1) % n] - points[it] }
    val length = FloatArray(n) { hypot(edges[it].x, edges[it].y) }
    val way = FloatArray(n) { atan2(edges[it].y, edges[it].x) }
    val start = way.copyOf()
    val end = way.copyOf()
    for (i in 0 until n) {
        val last = (i + n - 1) % n
        val turn = halfTurn(way[i] - way[last])
        if (length[last] == 0f || length[i] == 0f || abs(turn) > CORNER) continue
        fun curves(angle: Float, edge: Int) = abs(angle) * length[edge] / 4 <= BULGE
        val off = turn * length[last] / (length[last] + length[i])
        val before = curves(off, last)
        val after = curves(turn - off, i)
        when {
            before && after -> {
                end[last] = way[last] + off
                start[i] = way[last] + off
            }

            // Beside a straight edge the curve sets out in its direction.
            before && curves(turn, last) -> end[last] = way[i]

            after && curves(turn, i) -> start[i] = way[last]
        }
    }
    return List(n) { i ->
        fun handle(angle: Float): Offset {
            val half = cos((angle - way[i]) / 2)
            val reach = length[i] / (3 * half * half)
            return Offset(cos(angle) * reach, sin(angle) * reach)
        }
        val to = points[(i + 1) % n]
        OutlineStep(points[i] + handle(start[i]), to - handle(end[i]), to)
    }
}

/** The angle [a] between -PI and PI. */
private fun halfTurn(a: Float): Float {
    val whole = 2 * PI.toFloat()
    return (a + PI.toFloat()).mod(whole) - PI.toFloat()
}

/** The path of the outline [d]. */
internal fun sceneOutline(d: String): Path = Path().apply {
    outlineRings(d).forEach { points ->
        moveTo(points[0].x, points[0].y)
        outlineSteps(points).forEach { (out, into, to) ->
            cubicTo(out.x, out.y, into.x, into.y, to.x, to.y)
        }
        close()
    }
}
