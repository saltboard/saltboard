// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/** The width (dp) of a line at some zooms; between them it grows as in a map style, by powers of [base]. */
internal class ZoomWidth(private val base: Double, private vararg val stops: Pair<Double, Double>) {
    fun at(zoom: Double): Float {
        val next = stops.indexOfFirst { zoom <= it.first }
        val width = when (next) {
            0 -> stops.first().second

            -1 -> stops.last().second

            else -> {
                val (from, thin) = stops[next - 1]
                val (to, thick) = stops[next]
                val share = (base.pow(zoom - from) - 1) / (base.pow(to - from) - 1)
                thin + (thick - thin) * share
            }
        }
        return width.toFloat()
    }
}

/** A road or path: its line and, where the look has one, the edge under it. */
internal class RoadLook(
    val line: Color,
    val width: ZoomWidth,
    val edge: Color? = null,
    val edgeWidth: ZoomWidth? = null,
)

/**
 * The colours and widths of [TownMap]. Those of [BasemapColors] are the app's two map styles; all
 * others (marked "by eye") are chosen to look like them.
 *
 * @property areas the fills by the names of the plan's layers; a layer without one is not drawn.
 * @property roads by the class of the road, in drawing order.
 */
internal data class TownLook(
    val land: Color,
    val water: Color,
    val areas: Map<String, Color>,
    val building: Color,
    val buildingEdge: Color,
    val buildingsFrom: Double,
    val roads: Map<String, RoadLook>,
    val path: RoadLook,
    val pathDashes: Pair<Float, Float>,
    val footbridge: RoadLook,
) {
    companion object {
        private fun opaque(rgb: Int) = Color(rgb or (0xFF shl 24))

        private fun Map<String, Int>.color(name: String) = opaque(getValue(name))

        private val PATH = ZoomWidth(1.2, 14.0 to 1.0, 20.0 to 10.0)
        private val FOOTBRIDGE = ZoomWidth(1.2, 14.0 to 1.6, 20.0 to 10.6)
        private val FOOTBRIDGE_EDGE = ZoomWidth(1.2, 14.0 to 3.2, 20.0 to 12.2)

        val Light: TownLook = with(BasemapColors.LIGHT) {
            // The edges and every width are by eye.
            val edge = opaque(0xE9AC77)
            val main = RoadLook(
                color("main road"),
                ZoomWidth(1.2, 6.5 to 0.0, 8.0 to 0.5, 20.0 to 13.0),
                edge,
                ZoomWidth(1.2, 8.0 to 1.5, 20.0 to 17.0),
            )
            val wide = ZoomWidth(1.2, 5.0 to 0.0, 7.0 to 1.0, 20.0 to 18.0)
            val wideEdge = ZoomWidth(1.2, 6.0 to 0.7, 7.0 to 1.75, 20.0 to 22.0)
            val minorEdge = opaque(0xCFCDCA)
            TownLook(
                land = color("land"),
                water = opaque(BasemapColors.LIGHT_WATER),
                areas = mapOf(
                    "park" to color("park, over land"),
                    // By eye: homes, woods, lawns, pitches, sand and the square.
                    "residential" to opaque(0xF2E3CF).copy(alpha = 0.49f),
                    "wood" to opaque(0xADE28C).copy(alpha = 0.28f),
                    "grass" to opaque(0xB0D59A).copy(alpha = 0.3f),
                    "pitch" to opaque(0xDEE3CD),
                    "sand" to opaque(0xF7EFC3),
                    "pier" to color("land"),
                    "square" to Color.White.copy(alpha = 0.8f),
                ),
                building = color("building"),
                buildingEdge = opaque(0xCDCAC5),
                buildingsFrom = 13.0,
                roads = linkedMapOf(
                    "minor" to RoadLook(
                        color("minor road"),
                        ZoomWidth(1.2, 12.5 to 0.0, 14.0 to 2.5, 20.0 to 18.0),
                        minorEdge,
                        ZoomWidth(1.2, 12.0 to 0.5, 13.0 to 1.0, 14.0 to 4.0, 20.0 to 20.0),
                    ),
                    "tertiary" to main,
                    "secondary" to main,
                    "primary" to RoadLook(color("main road"), wide, edge, wideEdge),
                    "link" to RoadLook(
                        color("motorway"),
                        ZoomWidth(1.2, 12.5 to 0.0, 13.0 to 1.5, 14.0 to 2.5, 20.0 to 11.5),
                        edge,
                        ZoomWidth(1.2, 12.0 to 1.0, 13.0 to 3.0, 14.0 to 4.0, 20.0 to 15.0),
                    ),
                    "motorway" to RoadLook(color("motorway"), wide, edge, wideEdge),
                ),
                path = RoadLook(Color.White.copy(alpha = 0.9f), PATH),
                pathDashes = 1f to 0.7f,
                footbridge = RoadLook(Color.White, FOOTBRIDGE, minorEdge, FOOTBRIDGE_EDGE),
            )
        }

        val Dark: TownLook = with(BasemapColors.DARK) {
            // Every width is by eye. No sand, as a beach is land there.
            val main =
                RoadLook(color("main road"), ZoomWidth(1.3, 10.0 to 2.0, 20.0 to 20.0))
            val green = color("park")
            TownLook(
                land = color("land"),
                water = color("water"),
                areas = mapOf(
                    "park" to green,
                    "wood" to green.copy(alpha = 0.8f),
                    "grass" to green.copy(alpha = 0.55f),
                    "pier" to color("land"),
                ),
                building = color("building"),
                buildingEdge = color("water"),
                buildingsFrom = 12.0,
                roads = linkedMapOf(
                    "minor" to RoadLook(
                        color("minor road"),
                        ZoomWidth(1.3, 13.0 to 1.8, 20.0 to 20.0),
                    ),
                    "tertiary" to main,
                    "secondary" to main,
                    "primary" to main,
                    "link" to RoadLook(
                        color("main road"),
                        ZoomWidth(1.3, 10.0 to 1.0, 20.0 to 13.0),
                    ),
                    "motorway" to RoadLook(
                        color("main road"),
                        ZoomWidth(1.3, 6.0 to 1.3, 20.0 to 30.0),
                    ),
                ),
                path = RoadLook(color("water").copy(alpha = 0.9f), PATH),
                pathDashes = 1.5f to 1.5f,
                footbridge = RoadLook(
                    color("land"),
                    FOOTBRIDGE,
                    color("main road"),
                    FOOTBRIDGE_EDGE,
                ),
            )
        }
    }
}
