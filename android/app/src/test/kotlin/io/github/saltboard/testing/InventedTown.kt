// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import java.util.zip.GZIPInputStream
import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.sinh
import kotlin.math.tan
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A point of the town's plan, in metres east ([x]) and north ([y]) of its origin. */
data class PlanPoint(val x: Double, val y: Double)

/** A polygon: its outline and its holes, each as the plan's numbers ([InventedTown.points]). */
typealias PlanPolygon = List<List<Int>>

/**
 * The invented coastal town of the README's pictures with the run around its marina, as
 * `design/town/make.py` writes it. No map data is in it. A line or ring is a list of whole metres:
 * the first point, then the way from each point to the next.
 *
 * @property origin latitude and longitude of the plan's origin, in the open ocean.
 * @property extract the outline of what is drawn; outside of it there is nothing.
 * @property boxes the rectangular buildings: the way from the last centre, width, depth and
 *   the angle in steps of 3 degrees.
 * @property run the shared run, in decimetres.
 */
@Serializable
data class InventedTown(
    val origin: List<Double>,
    val extract: List<Int>,
    val park: List<PlanPolygon>,
    val residential: List<PlanPolygon>,
    val wood: List<PlanPolygon>,
    val grass: List<PlanPolygon>,
    val pitch: List<PlanPolygon>,
    val water: List<PlanPolygon>,
    val sand: List<PlanPolygon>,
    val pier: List<PlanPolygon>,
    val square: List<PlanPolygon>,
    val roads: Map<String, List<List<Int>>>,
    val bridges: Map<String, List<List<Int>>>,
    val boxes: List<Int>,
    val buildings: List<PlanPolygon>,
    private val run: List<Int>,
    val runSeconds: Int,
) {
    private val latitude = Math.toRadians(origin[0])
    private val metresPerRadian = EARTH_METRES * cos(latitude)

    /** The run as latitudes and longitudes. */
    val runTrack: List<Pair<Double, Double>> by lazy {
        points(run).map { (x, y) -> latLon(x / DECIMETRES, y / DECIMETRES) }
    }

    /** Latitude and longitude of a point: the plan is flat on a Mercator map, as the map's camera is. */
    fun latLon(x: Double, y: Double): Pair<Double, Double> {
        val north = asinh(tan(latitude)) + y / metresPerRadian
        return Math.toDegrees(atan(sinh(north))) to
            origin[1] + Math.toDegrees(x / metresPerRadian)
    }

    /** The point of the plan at [place] (latitude, longitude). */
    fun plan(place: Pair<Double, Double>): PlanPoint {
        val north = asinh(tan(Math.toRadians(place.first))) - asinh(tan(latitude))
        val east = Math.toRadians(place.second - origin[1])
        return PlanPoint(east * metresPerRadian, north * metresPerRadian)
    }

    /** The zoom of a map with 512 px tiles that draws a metre of the plan [pixelsPerMetre] logical pixels long. */
    fun zoom(pixelsPerMetre: Double): Double =
        log2(pixelsPerMetre * 2 * PI * metresPerRadian / TILE_PX)

    companion object {
        private const val EARTH_METRES = 6_378_137.0
        private const val DECIMETRES = 10
        private const val TILE_PX = 512

        /** The file `design/town/make.py` writes. */
        const val FIXTURE = "fixtures/invented_town.json.gz"

        val instance: InventedTown by lazy {
            val file = checkNotNull(InventedTown::class.java.classLoader?.getResource(FIXTURE))
            val text = GZIPInputStream(file.openStream()).use { it.readBytes().decodeToString() }
            Json.decodeFromString(serializer(), text)
        }

        /** The points of a line or ring of the plan. */
        fun points(numbers: List<Int>): List<PlanPoint> {
            var x = 0
            var y = 0
            return numbers.chunked(2) { (east, north) ->
                x += east
                y += north
                PlanPoint(x.toDouble(), y.toDouble())
            }
        }
    }
}
