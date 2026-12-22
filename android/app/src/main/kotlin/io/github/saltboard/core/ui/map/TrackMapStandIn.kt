// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.data.model.GeoPoint
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/** Test tag of [TrackMapStandIn]. */
const val TRACK_MAP_STAND_IN_TAG = "track-map-stand-in"

/**
 * The map's stand-in where MapLibre cannot run ([MapEngine.StandIn]): a [backgroundColor] tonal
 * surface the size [modifier] gives (so the screen lays out exactly as with the real map), with
 * the track drawn on it in plain Compose as [TrackMap] draws it (cased [lineColor] line, green
 * start dot), fitted inside [cameraPadding]. With [laps] it draws the [lapMapLook] of
 * [selectedLap] and fits [cameraBounds], as the map does: the track muted ([transitColor]) under
 * the lap, or alone for a lap without GPS. No basemap, no tiles, no network: the image carries
 * no map data. [TrackMap] still draws its map credit over it, so a render shows the credit where
 * and how large the phone shows it. Decorative, like the map: the screen labels it.
 */
@Composable
fun TrackMapStandIn(
    track: List<GeoPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    cameraPadding: PaddingValues = TrackMapDefaults.cameraPadding(),
    backgroundColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    laps: List<TrackRun> = emptyList(),
    selectedLap: Int? = null,
    transitColor: Color = MaterialTheme.colorScheme.outline,
) {
    val geometry = remember(track) { TrackGeometry.of(track) }
    val look = lapMapLook(geometry, laps, selectedLap)
    val bounds = cameraBounds(geometry, laps, selectedLap)
    val layoutDirection = LocalLayoutDirection.current
    val casingColor = if (isSystemInDarkTheme()) Color(0xFF0F1514) else Color.White
    Canvas(modifier.background(backgroundColor).testTag(TRACK_MAP_STAND_IN_TAG)) {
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
        }
        val trackPath = path(project(geometry.points))
        if (look.trackDimmed) {
            trackPath?.let {
                drawPath(it, casingColor, style = line(5.dp.toPx()))
                drawPath(
                    it,
                    transitColor,
                    alpha = LAP_CONTEXT_OPACITY,
                    style = line(3.dp.toPx()),
                )
            }
        } else {
            trackPath?.let {
                drawPath(it, casingColor, style = line(7.dp.toPx()))
                drawPath(it, lineColor, style = line(5.dp.toPx()))
            }
        }
        look.lap?.let { lap ->
            path(project(lap.points))?.let {
                drawPath(it, casingColor, style = line(7.dp.toPx()))
                drawPath(it, lineColor, style = line(5.dp.toPx()))
            }
        }
        look.ends?.let { (first, _) -> project(listOf(first)).firstOrNull() }?.let { first ->
            drawCircle(Color.White, radius = 9.dp.toPx(), center = first)
            drawCircle(Color(START_GREEN), radius = 7.dp.toPx(), center = first)
        }
    }
}

/** A polyline through [points]; null below two points. */
private fun path(points: List<Offset>): Path? = points.takeIf { it.size >= 2 }?.let {
    Path().apply {
        moveTo(it[0].x, it[0].y)
        for (i in 1 until it.size) lineTo(it[i].x, it[i].y)
    }
}

private fun line(width: Float) = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)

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
