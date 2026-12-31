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
 * The outlines of the sport scenes. The data holds the points of each shape; between them the
 * outline is a curve, so a sun is round and a wave smooth in an image 1080 px wide without more
 * points. `curved` in design/sport-art/out.py draws the same curves for the previews.
 */

/** An outline that turns more than this (radians) at a point has a corner there. */
private const val CORNER = 40f / 180f * PI.toFloat()

/**
 * An edge that a curve would leave by more than this (viewport units) is a straight one, as on an
 * arm.
 */
private const val BULGE = 0.2f

/** The same for the landscape, outlines at least [LARGE] wide, whose points are farther apart. */
private const val LARGE_BULGE = 0.6f
private const val LARGE = 150f

/**
 * From one point of an outline to the next one, [to]: a curve with the handles [out] and [into], or
 * a [straight] line, on which the handles lie.
 */
internal data class OutlineStep(
    val out: Offset,
    val into: Offset,
    val to: Offset,
    val straight: Boolean,
)

/**
 * The rings of the outline [d] of a generated layer. It is `Mx,y`, then for each ring `l` with the
 * steps from point to point, and `m` with the step to the next ring (design/sport-art/out.py
 * `shape`). The numbers are whole tenths, which are added up as such.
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

/** The edges of a closed outline through [points] and the directions (radians) of its curve. */
private class Curve(private val points: List<Offset>) {
    private val edges = points.indices.map { points[(it + 1) % points.size] - points[it] }
    private val length = edges.map { hypot(it.x, it.y) }
    private val way = edges.map { atan2(it.y, it.x) }
    private val bulge =
        if (points.maxOf { it.x } - points.minOf { it.x } >= LARGE) LARGE_BULGE else BULGE

    /** The directions in which the curve leaves and reaches each edge, null at a corner. */
    private val start = arrayOfNulls<Float>(points.size)
    private val end = arrayOfNulls<Float>(points.size)

    init {
        points.indices.forEach(::turnAt)
    }

    /** At a point the curve has the direction of the circle through it and its two neighbours. */
    private fun turnAt(i: Int) {
        val last = (i + points.size - 1) % points.size
        val turn = halfTurn(way[i] - way[last])
        if (length[last] == 0f || length[i] == 0f || abs(turn) > CORNER) return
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

    private fun curves(angle: Float, edge: Int) = abs(angle) * length[edge] / 4 <= bulge

    fun step(i: Int): OutlineStep {
        // Up to a corner the curve runs on as an arc.
        val from = start[i] ?: end[i]?.let { 2 * way[i] - it } ?: way[i]
        val into = end[i] ?: (2 * way[i] - from)
        val to = points[(i + 1) % points.size]
        val straight = start[i] == null && end[i] == null
        return OutlineStep(points[i] + handle(from, i), to - handle(into, i), to, straight)
    }

    private fun handle(angle: Float, edge: Int): Offset {
        val half = cos((angle - way[edge]) / 2)
        val reach = length[edge] / (3 * half * half)
        return Offset(cos(angle) * reach, sin(angle) * reach)
    }
}

/**
 * The closed curve through [points]: a circle stays one, and a corner and a long straight edge stay
 * as they are.
 */
internal fun outlineSteps(points: List<Offset>): List<OutlineStep> {
    val curve = Curve(points)
    return points.indices.map(curve::step)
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
        outlineSteps(points).forEach { draw(it) }
        close()
    }
}

/** About half of the edges are straight, and a line is cheaper to draw than a curve. */
private fun Path.draw(step: OutlineStep) {
    val (out, into, to) = step
    if (step.straight) {
        lineTo(to.x, to.y)
    } else {
        cubicTo(out.x, out.y, into.x, into.y, to.x, to.y)
    }
}
