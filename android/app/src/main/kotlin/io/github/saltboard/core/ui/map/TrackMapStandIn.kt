// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.theme.PartLines
import io.github.saltboard.core.ui.theme.discInk
import io.github.saltboard.data.model.GeoPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/** Test tag of [TrackMapStandIn]. */
const val TRACK_MAP_STAND_IN_TAG = "track-map-stand-in"

/**
 * The map's stand-in where MapLibre cannot run ([MapEngine.StandIn]): a [backgroundColor] tonal
 * surface the size [modifier] gives (so the screen lays out exactly as with the real map), with
 * the track drawn on it in plain Compose as [TrackMap] draws it (cased [lineColor] line, green
 * start dot), fitted inside [cameraPadding]. With [runs] it draws their [runMapLook], or with
 * [runsAreLaps] their [lapMapLook], for [selectedRun] and fits [cameraBounds], as the map does: the
 * way between waves muted ([transitColor]), the waves with the map's own number markers, the
 * longest in [accentColor], or a chosen wave alone with its start dot and end flag; the track muted
 * under a lap, or alone for a lap without GPS; with [parts] the tracks of joined sessions and their
 * numbers, all but [selectedPart] muted. No tiles, no network: the image carries no map data, and
 * no basemap unless a test provides a drawn one ([LocalStandInBasemap]). [TrackMap] still draws its map credit over it, so a render shows the credit where
 * and how large the phone shows it. With [turn] (the full-screen map) two fingers turn it as they turn
 * the map, and it is drawn at that bearing with upright numbers; it neither moves nor zooms. Decorative, like the map: the screen labels it.
 */
@Composable
fun TrackMapStandIn(
    track: List<GeoPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    cameraPadding: PaddingValues = TrackMapDefaults.cameraPadding(),
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    runs: List<TrackRun> = emptyList(),
    selectedRun: Int? = null,
    accentColor: Color = lineColor,
    transitColor: Color = MaterialTheme.colorScheme.outline,
    runsAreLaps: Boolean = false,
    parts: List<TrackPart> = emptyList(),
    selectedPart: Int? = null,
    turn: MapTurn? = null,
) {
    val geometry = remember(track, parts) { geometryOf(track, parts) }
    val measurer = rememberTextMeasurer()
    val numberStyle = MaterialTheme.typography.labelMedium
    val context = LocalContext.current
    val waves = if (runsAreLaps) null else runMapLook(runs, selectedRun)
    val look = lapMapLook(geometry, runs, selectedRun.takeIf { runsAreLaps })
    val bounds = cameraBounds(geometry, runs, selectedRun)
    val layoutDirection = LocalLayoutDirection.current
    val dark = isSystemInDarkTheme()
    val basemap = LocalStandInBasemap.current
    val casingColor = trackCasing(dark)
    val colors = StandInColors(lineColor, accentColor, transitColor, casingColor)
    val turning = if (turn == null) {
        Modifier
    } else {
        Modifier.pointerInput(turn) {
            detectTransformGestures { _, _, _, degrees ->
                turn.bearing = (turn.bearing - degrees).mod(360f)
            }
        }
    }
    Canvas(
        modifier.background(backgroundColor).then(turning).testTag(TRACK_MAP_STAND_IN_TAG),
    ) {
        val start = cameraPadding.calculateStartPadding(layoutDirection).toPx()
        val end = cameraPadding.calculateEndPadding(layoutDirection).toPx()
        val ltr = layoutDirection == LayoutDirection.Ltr
        val inset = StandInInset(
            left = if (ltr) start else end,
            top = cameraPadding.calculateTopPadding().toPx(),
            right = if (ltr) end else start,
            bottom = cameraPadding.calculateBottomPadding().toPx(),
        )
        val project = { points: List<Pair<Double, Double>> ->
            standInPoints(points, bounds, size.width, size.height, inset)
                .turned(turn?.bearing ?: 0f, center)
        }
        basemap?.run { clipRect { drawUnder(dark, project) } }
        if (waves == null) {
            drawTrack(geometry, look, colors, project)
        } else {
            drawWaves(geometry, waves, colors, context, project)
        }
        val drawn = parts.filter { it.hasLine }.map { it to project(it.points) }
        drawParts(drawn, selectedPart, casingColor, transitColor) { number, ink ->
            measurer.measure(Format.integer(number), numberStyle.copy(color = ink))
        }
    }
}

/** The colours of the track's lines; [casing] lies under each of them. */
private class StandInColors(
    val line: Color,
    val accent: Color,
    val transit: Color,
    val casing: Color,
)

/** The plain track, or with a selected lap the [look] of it. */
private fun DrawScope.drawTrack(
    geometry: TrackGeometry,
    look: LapMapLook,
    colors: StandInColors,
    project: (List<Pair<Double, Double>>) -> List<Offset>,
) {
    val color = if (look.trackDimmed) colors.transit else colors.line
    drawCased(project(geometry.points), color, colors.casing, look.trackDimmed)
    look.lap?.let { drawCased(project(it.points), colors.line, colors.casing) }
    look.ends?.let { (start, _) -> drawStart(project(listOf(start))) }
}

/**
 * The waves of [look] over the way between them. Their numbers and the end flag of a chosen one are
 * the map's own images, so they do not grow with the font size.
 */
private fun DrawScope.drawWaves(
    geometry: TrackGeometry,
    look: RunMapLook,
    colors: StandInColors,
    context: Context,
    project: (List<Pair<Double, Double>>) -> List<Offset>,
) {
    fun colorOf(wave: TrackRun) = if (look.accents(wave)) colors.accent else colors.line
    fun drawMarker(marker: Bitmap, at: Pair<Double, Double>) {
        val center = project(listOf(at)).firstOrNull() ?: return
        val half = Offset(marker.width / 2f, marker.height / 2f)
        drawImage(marker.asImageBitmap(), dstOffset = (center - half).round())
    }
    if (look.session) {
        drawCased(project(geometry.points), colors.transit, colors.casing, dimmed = true)
    }
    look.waves.forEach { drawCased(project(it.points), colorOf(it), colors.casing) }
    if (look.session) {
        look.waves.forEach {
            val marker = numberMarkerBitmap(context, it.number, colorOf(it).toArgb())
            drawMarker(marker, it.points.first())
        }
    }
    look.ends?.let { (start, end) ->
        drawMarker(finishFlagBitmap(context), end)
        drawStart(project(listOf(start)))
    }
}

/** The green start dot on the only point of [at]. */
private fun DrawScope.drawStart(at: List<Offset>) = at.forEach {
    drawCircle(Color.White, radius = 9.dp.toPx(), center = it)
    drawCircle(Color(START_GREEN), radius = 7.dp.toPx(), center = it)
}

/** The line through [points] over its [casing]; [dimmed] = thinner, as context. */
private fun DrawScope.drawCased(
    points: List<Offset>,
    color: Color,
    casing: Color,
    dimmed: Boolean = false,
) {
    val path = path(points) ?: return
    val under = if (dimmed) TrackWidths.CONTEXT_CASING else TrackWidths.CASING
    val over = if (dimmed) TrackWidths.CONTEXT_LINE else TrackWidths.LINE
    drawPath(path, casing, style = line(under.dp.toPx()))
    drawPath(path, color, style = line(over.dp.toPx()))
}

/**
 * The parts in [drawn], with their tracks in pixels, as the map draws them: muted ones first, then
 * the coloured ones and their numbers, which [number] lays out in an ink.
 */
private fun DrawScope.drawParts(
    drawn: List<Pair<TrackPart, List<Offset>>>,
    selected: Int?,
    casing: Color,
    transit: Color,
    number: (Int, Color) -> TextLayoutResult,
) {
    val (muted, shown) = drawn.partition { (part, _) -> selected != null && selected != part.index }
    fun draw(part: TrackPart, points: List<Offset>, color: Color, under: Float, over: Float) {
        val path = path(points) ?: return
        drawPath(path, casing, style = line(under.dp.toPx()))
        val width = over.dp.toPx()
        drawPath(path, color, style = line(width, PartLines.intervals(part.index, width)))
    }
    muted.forEach { (part, points) ->
        draw(part, points, transit, TrackWidths.CONTEXT_CASING, TrackWidths.CONTEXT_LINE)
    }
    shown.forEach { (part, points) ->
        draw(part, points, part.color, TrackWidths.CASING, TrackWidths.LINE)
    }
    val starts = shown.map { (_, points) -> points.first() }
    val centers = spreadNumbers(starts, size.width, PART_NUMBER_STEP_DP.dp.toPx())
    centers.forEachIndexed { i, center ->
        val part = shown[i].first
        drawCircle(Color.White, radius = 11.dp.toPx(), center = center)
        drawCircle(part.color, radius = 9.dp.toPx(), center = center)
        val text = number(part.index + 1, discInk(part.color))
        val half = Offset(text.size.width / 2f, text.size.height / 2f)
        drawText(text, topLeft = center - half)
    }
}

/** A polyline through [points]; null below two points. */
private fun path(points: List<Offset>): Path? = points.takeIf { it.size >= 2 }?.let {
    Path().apply {
        moveTo(it[0].x, it[0].y)
        for (i in 1 until it.size) lineTo(it[i].x, it[i].y)
    }
}

private fun line(width: Float, dashes: FloatArray? = null) = Stroke(
    width,
    cap = StrokeCap.Round,
    join = StrokeJoin.Round,
    pathEffect = dashes?.let { PathEffect.dashPathEffect(it) },
)

/** These points of a north-up map around [center] as they lie with [bearing] degrees at its top. */
private fun List<Offset>.turned(bearing: Float, center: Offset): List<Offset> {
    if (bearing == 0f) return this
    val angle = -bearing * PI.toFloat() / 180f
    return map {
        val (x, y) = it - center
        center + Offset(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle))
    }
}

/** Pixels the stand-in keeps free on each side of the track, like the map's camera padding. */
data class StandInInset(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * The track of [geometry] in pixels of a [width] x [height] box: Web Mercator, as the map, north
 * up and west on the left in every layout direction, scaled to fit inside [inset] and centred. As
 * the map's camera, the inset takes at most a third of the width on each side, half the height on
 * top and a quarter of it at the bottom. Empty without points or space.
 */
fun standInPoints(
    geometry: TrackGeometry,
    width: Float,
    height: Float,
    inset: StandInInset,
): List<Offset> = standInPoints(geometry.points, geometry.bounds, width, height, inset)

/** [points] in pixels with the camera fitted to [bounds], as [standInPoints] of a track does. */
fun standInPoints(
    points: List<Pair<Double, Double>>,
    bounds: TrackBounds?,
    width: Float,
    height: Float,
    inset: StandInInset,
): List<Offset> {
    if (bounds == null || points.isEmpty()) return emptyList()
    if (width <= 0f || height <= 0f) return emptyList()
    val left = min(inset.left, width / 3)
    val right = min(inset.right, width / 3)
    val top = min(inset.top, height / 2)
    val bottom = min(inset.bottom, height / 4)
    val boxW = max(width - left - right, 1f)
    val boxH = max(height - top - bottom, 1f)
    val west = mercatorX(bounds.west)
    val east = mercatorX(bounds.east)
    // Mercator y grows southwards, like screen y.
    val north = mercatorY(bounds.north)
    val south = mercatorY(bounds.south)
    val scale = min(boxW / max(east - west, MIN_SPAN), boxH / max(south - north, MIN_SPAN))
    val centerX = (west + east) / 2
    val centerY = (north + south) / 2
    return points.map { (lat, lon) ->
        Offset(
            (left + boxW / 2 + (mercatorX(lon) - centerX) * scale).toFloat(),
            (top + boxH / 2 + (mercatorY(lat) - centerY) * scale).toFloat(),
        )
    }
}

/** Smallest span in world units, so a single point still gets a finite scale. */
private const val MIN_SPAN = 1e-9

private fun mercatorX(lon: Double): Double = (lon + 180.0) / 360.0

private fun mercatorY(lat: Double): Double {
    val phi = Math.toRadians(lat.coerceIn(-85.0, 85.0))
    return (1.0 - ln(tan(phi) + 1.0 / cos(phi)) / PI) / 2.0
}
