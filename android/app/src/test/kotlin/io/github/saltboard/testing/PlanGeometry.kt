// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import kotlin.math.hypot

/** The sides of a line of the plan, or of a closed ring. */
fun sides(points: List<PlanPoint>, closed: Boolean): List<Pair<PlanPoint, PlanPoint>> =
    points.zipWithNext() + if (closed) listOf(points.last() to points.first()) else emptyList()

/** The sides of the outlines and holes of these polygons. */
fun List<PlanPolygon>.edges(): List<Pair<PlanPoint, PlanPoint>> =
    flatten().flatMap { sides(InventedTown.points(it), closed = true) }

/**
 * Whether [p] lies in the polygon with these [sides] (holes included): an odd number of them is
 * east of it.
 */
fun isInside(p: PlanPoint, sides: List<Pair<PlanPoint, PlanPoint>>): Boolean =
    sides.count { (a, b) ->
        (a.y > p.y) != (b.y > p.y) && p.x < a.x + (p.y - a.y) / (b.y - a.y) * (b.x - a.x)
    } % 2 == 1

/** Metres from [p] to the nearest of [sides]. */
fun distance(p: PlanPoint, sides: List<Pair<PlanPoint, PlanPoint>>): Double =
    sides.minOf { (a, b) ->
        val (dx, dy) = b.x - a.x to b.y - a.y
        val length = dx * dx + dy * dy
        val share = if (length == 0.0) {
            0.0
        } else {
            (((p.x - a.x) * dx + (p.y - a.y) * dy) / length).coerceIn(0.0, 1.0)
        }
        hypot(a.x + share * dx - p.x, a.y + share * dy - p.y)
    }
