// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.saltboard.testing.InventedTown
import io.github.saltboard.testing.PlanPolygon
import kotlin.math.cos
import kotlin.math.sin

/**
 * The invented town ([InventedTown]) as a map under a track, in a look near the app's two map
 * styles ([TownLook]), without names. The plan lies flat on the map, so three of its points give
 * the camera for all others, and widths follow the zoom as on a map.
 */
object TownMap : StandInBasemap {
    private const val UNIT = 1_000.0
    private val town get() = InventedTown.instance

    private fun Path.add(line: List<Int>, close: Boolean) {
        InventedTown.points(line).forEachIndexed { i, (x, y) ->
            if (i == 0) moveTo(x.toFloat(), y.toFloat()) else lineTo(x.toFloat(), y.toFloat())
        }
        if (close) close()
    }

    private fun shapes(polygons: List<PlanPolygon>): List<Path> = polygons.map { rings ->
        Path().apply {
            fillType = PathFillType.EvenOdd
            rings.forEach { add(it, close = true) }
        }
    }

    private fun lines(roads: Map<String, List<List<Int>>>): Map<String, Path> =
        roads.mapValues { (_, lines) -> Path().apply { lines.forEach { add(it, close = false) } } }

    /** The layers with a fill, in drawing order. */
    private val areas: List<Pair<String, List<Path>>> by lazy {
        listOf(
            "park" to shapes(town.park),
            "residential" to shapes(town.residential),
            "wood" to shapes(town.wood),
            "grass" to shapes(town.grass),
            "pitch" to shapes(town.pitch),
            WATER to shapes(town.water),
            "sand" to shapes(town.sand),
            "pier" to shapes(town.pier),
            "square" to shapes(town.square),
        )
    }
    private val roads by lazy { lines(town.roads) }
    private val bridges by lazy { lines(town.bridges) }
    private val buildings: Path by lazy {
        Path().apply {
            town.buildings.forEach { rings -> rings.forEach { add(it, close = true) } }
            var x = 0
            var y = 0
            town.boxes.chunked(BOX_NUMBERS) { box ->
                x += box[0]
                y += box[1]
                addBox(Offset(x.toFloat(), y.toFloat()), box[2] / 2f, box[3] / 2f, box[4])
            }
        }
    }

    private fun Path.addBox(center: Offset, w: Float, d: Float, steps: Int) {
        val angle = Math.toRadians(steps * BOX_DEGREES)
        val (cos, sin) = cos(angle).toFloat() to sin(angle).toFloat()
        listOf(-w to -d, w to -d, w to d, -w to d).forEachIndexed { i, (u, v) ->
            val corner = center + Offset(u * cos - v * sin, u * sin + v * cos)
            if (i == 0) moveTo(corner.x, corner.y) else lineTo(corner.x, corner.y)
        }
        close()
    }

    override fun DrawScope.drawUnder(
        dark: Boolean,
        project: (List<Pair<Double, Double>>) -> List<Offset>,
    ) {
        val look = if (dark) TownLook.Dark else TownLook.Light
        drawRect(look.land)
        val plan = listOf(0.0 to 0.0, UNIT to 0.0, 0.0 to UNIT).map { (x, y) -> town.latLon(x, y) }
        // Without a camera (no track or no space) there is nothing to place.
        val (origin, east, north) = project(plan).ifEmpty { return }
        val x = (east - origin) / UNIT.toFloat()
        val y = (north - origin) / UNIT.toFloat()
        val toPixels = Matrix().apply {
            values[Matrix.ScaleX] = x.x
            values[Matrix.SkewY] = x.y
            values[Matrix.SkewX] = y.x
            values[Matrix.ScaleY] = y.y
            values[Matrix.TranslateX] = origin.x
            values[Matrix.TranslateY] = origin.y
        }
        val dpMetres = density / x.getDistance()
        withTransform({ transform(toPixels) }) {
            drawPlan(look, town.zoom(1.0 / dpMetres), dpMetres)
        }
    }

    /** Draws in metres of the plan; a logical pixel is [dp] metres long. */
    private fun DrawScope.drawPlan(look: TownLook, zoom: Double, dp: Float) {
        areas.forEach { (name, shapes) ->
            val color = if (name == WATER) look.water else look.areas[name]
            if (color != null) shapes.forEach { drawPath(it, color) }
        }
        val pathWidth = look.path.width.at(zoom) * dp
        val (dash, gap) = look.pathDashes
        val dashes = PathEffect.dashPathEffect(floatArrayOf(dash * pathWidth, gap * pathWidth))
        listOf("path", PROMENADE).mapNotNull(roads::get).forEach {
            drawPath(it, look.path.line, style = Stroke(pathWidth, pathEffect = dashes))
        }
        drawRoads(roads, look, zoom, dp, StrokeCap.Round)
        roads[FOOTBRIDGE]?.let { drawRoad(it, look.footbridge, zoom, dp, StrokeCap.Butt) }
        drawRoads(bridges, look, zoom, dp, StrokeCap.Butt)
        if (zoom >= look.buildingsFrom) {
            drawPath(buildings, look.building)
            drawPath(buildings, look.buildingEdge, style = Stroke(BUILDING_EDGE_DP * dp))
        }
    }

    /** All edges first, so that crossings are open. */
    private fun DrawScope.drawRoads(
        lines: Map<String, Path>,
        look: TownLook,
        zoom: Double,
        dp: Float,
        cap: StrokeCap,
    ) {
        val drawn = look.roads.mapNotNull { (name, road) -> lines[name]?.let { it to road } }
        drawn.forEach { (line, road) -> drawEdge(line, road, zoom, dp, cap) }
        drawn.forEach { (line, road) -> stroke(line, road.line, road.width.at(zoom) * dp, cap) }
    }

    private fun DrawScope.drawRoad(
        line: Path,
        road: RoadLook,
        zoom: Double,
        dp: Float,
        cap: StrokeCap,
    ) {
        drawEdge(line, road, zoom, dp, cap)
        stroke(line, road.line, road.width.at(zoom) * dp, cap)
    }

    private fun DrawScope.drawEdge(
        line: Path,
        road: RoadLook,
        zoom: Double,
        dp: Float,
        cap: StrokeCap,
    ) {
        val width = road.edgeWidth ?: return
        road.edge?.let { stroke(line, it, width.at(zoom) * dp, cap) }
    }

    /** Nothing at width 0, which would be a hairline. */
    private fun DrawScope.stroke(line: Path, color: Color, width: Float, cap: StrokeCap) {
        if (width == 0f) return
        drawPath(line, color, style = Stroke(width, cap = cap, join = StrokeJoin.Round))
    }

    /** The map alone as an image, for the share card and the tests of the drawing. */
    fun image(
        size: Size,
        density: Float,
        dark: Boolean,
        project: (Pair<Double, Double>) -> Offset,
    ): ImageBitmap {
        val image = ImageBitmap(size.width.toInt(), size.height.toInt())
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(image), size) {
            drawUnder(dark) { it.map(project) }
        }
        return image
    }

    /** The class of the paths along both banks of the marina, which the run follows. */
    const val PROMENADE = "promenade"

    /** The class of the bridge for walkers. */
    const val FOOTBRIDGE = "footbridge"
    private const val WATER = "water"
    private const val BOX_NUMBERS = 5
    private const val BOX_DEGREES = 3.0
    private const val BUILDING_EDGE_DP = 0.5f
}
