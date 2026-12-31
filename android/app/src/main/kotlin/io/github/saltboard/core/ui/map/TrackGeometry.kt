// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import io.github.saltboard.data.model.GeoPoint
import kotlin.math.max
import kotlin.math.min

/** Bounding box of a track in degrees. */
data class TrackBounds(val north: Double, val east: Double, val south: Double, val west: Double)

/** Valid track coordinates (lat, lon) plus their bounds. Pure Kotlin: unit-tested on the JVM. */
data class TrackGeometry(val points: List<Pair<Double, Double>>, val bounds: TrackBounds?) {
    val hasLine: Boolean get() = points.size >= 2
    val start: Pair<Double, Double>? get() = points.firstOrNull()
    val end: Pair<Double, Double>? get() = points.lastOrNull()

    companion object {
        /**
         * Smallest span (degrees, about 50 m) the camera is fitted to, so a near-stationary track
         * is not zoomed in absurdly.
         */
        const val MIN_SPAN_DEGREES = 0.0005

        fun of(track: List<GeoPoint>): TrackGeometry {
            val points = track.mapNotNull { p ->
                val lat = p.lat
                val lon = p.lon
                if (p.valid == false || lat == null || lon == null) return@mapNotNull null
                // NaN is in no range, so this drops it too.
                if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return@mapNotNull null
                // (0, 0) is what some devices write before the first fix.
                if (lat == 0.0 && lon == 0.0) return@mapNotNull null
                lat to lon
            }
            return TrackGeometry(points, boundsOf(points))
        }

        /**
         * The valid points of a run or lap given as parallel [lats] and [lons], by the rules of
         * [of]: a run's or lap's points count as GPS only where the track's would.
         */
        fun validPoints(lats: List<Double>, lons: List<Double>): List<Pair<Double, Double>> =
            of(lats.zip(lons) { lat, lon -> GeoPoint(lat = lat, lon = lon) }).points

        /**
         * Bounds of [points], widened symmetrically to at least [minSpan] degrees in each
         * direction. Null when empty.
         */
        fun boundsOf(
            points: List<Pair<Double, Double>>,
            minSpan: Double = MIN_SPAN_DEGREES,
        ): TrackBounds? {
            if (points.isEmpty()) return null
            var north = -90.0
            var south = 90.0
            var east = -180.0
            var west = 180.0
            for ((lat, lon) in points) {
                if (lat > north) north = lat
                if (lat < south) south = lat
                if (lon > east) east = lon
                if (lon < west) west = lon
            }
            val latPad = max(0.0, minSpan - (north - south)) / 2
            val lonPad = max(0.0, minSpan - (east - west)) / 2
            return TrackBounds(
                north = (north + latPad).coerceAtMost(90.0),
                east = (east + lonPad).coerceAtMost(180.0),
                south = (south - latPad).coerceAtLeast(-90.0),
                west = (west - lonPad).coerceAtLeast(-180.0),
            )
        }
    }
}

/**
 * One active segment ("run", e.g. a wave ridden while wakesurfing) drawn on top of the muted
 * session track. [number] is shown in its start marker; [highlight] = the longest run, drawn in the
 * accent color.
 */
data class TrackRun(
    val number: Int,
    val points: List<Pair<Double, Double>>,
    val highlight: Boolean = false,
) {
    val bounds: TrackBounds? get() = TrackGeometry.boundsOf(points)
}

/**
 * The track of one of several joined sessions: the part at [index] (from 0), which gives its
 * number and line style (`PartLines`), with its valid [points] and its [color]. A part without GPS
 * has no points.
 */
data class TrackPart(val index: Int, val points: List<Pair<Double, Double>>, val color: Color) {
    val hasLine: Boolean get() = points.size >= 2
}

/** What a map frames and draws: [track], or with [parts] only the bounds of them together. */
internal fun geometryOf(track: List<GeoPoint>, parts: List<TrackPart>): TrackGeometry =
    if (parts.isEmpty()) {
        TrackGeometry.of(track)
    } else {
        TrackGeometry(emptyList(), TrackGeometry.boundsOf(parts.flatMap { it.points }))
    }

/**
 * What the camera fits: the [selected] run or lap when it has GPS points, however few (a single
 * fix is widened to [TrackGeometry.MIN_SPAN_DEGREES]), otherwise the whole track ([geometry]), as
 * for the whole activity; null when there is nothing to fit.
 */
internal fun cameraBounds(
    geometry: TrackGeometry,
    runs: List<TrackRun>,
    selected: Int?,
): TrackBounds? = when (val selection = trackSelection(runs, selected)) {
    is TrackSelection.Segment -> selection.run.bounds
    else -> geometry.bounds
}

/** Pixels a map keeps free between each of its sides and what its camera fits. */
data class MapInset(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * The camera's inset on a map [width] × [height] px, one rule for MapLibre and the stand-in: the
 * [padding], each side at most a third of the width, the top at most half and the bottom at most a
 * quarter of the height, so it never eats a small map. The bottom is at least [creditRoom], what
 * the credit and a marker above it need, up to half the height. The top gives way to it, so a
 * quarter of the height is always left for the track.
 */
internal fun fitInset(padding: MapInset, creditRoom: Float, width: Float, height: Float): MapInset {
    val bottom = max(min(padding.bottom, height / 4), min(creditRoom, height / 2))
    return MapInset(
        left = min(padding.left, width / 3),
        top = minOf(padding.top, height / 2, height * 3 / 4 - bottom),
        right = min(padding.right, width / 3),
        bottom = bottom,
    )
}

/** A minimal style with only a background: used when the basemap cannot be loaded. */
internal fun fallbackStyleJson(argb: Int): String {
    val hex = "#%06X".format(argb and 0xFFFFFF)
    return """{"version":8,"name":"saltboard-fallback","sources":{},"layers":[""" +
        """{"id":"background","type":"background","paint":{"background-color":"$hex"}}]}"""
}

/** Everything the map draws; a new value restyles the map. */
internal data class TrackSpec(
    val geometry: TrackGeometry,
    val runs: List<TrackRun>,
    val runsAreLaps: Boolean,
    val runArgb: Int,
    val accentArgb: Int,
    val transitArgb: Int,
    val dark: Boolean,
    val lineArgb: Int,
    val casingArgb: Int,
    val fallbackArgb: Int,
    val inset: MapInset,
    val parts: List<TrackPart> = emptyList(),
)

/**
 * The centers of the parts' numbers for tracks that begin at [starts], on a map [width] px wide,
 * [step] px apart at least: a number that would cover an earlier one moves aside until it is free,
 * to the right or, at the map's edge, to the left. Friends start at the same dock.
 */
fun spreadNumbers(starts: List<Offset>, width: Float, step: Float): List<Offset> {
    val placed = mutableListOf<Offset>()
    starts.forEach { start ->
        fun free(at: Offset) = placed.none { (it - at).getDistance() < step }
        val right = generateSequence(start) { it + Offset(step / 2, 0f) }
            .takeWhile { it.x <= width - step / 2 }
        val left = generateSequence(start) { it - Offset(step / 2, 0f) }
            .takeWhile { it.x >= step / 2 }
        placed += (right + left).firstOrNull(::free) ?: start
    }
    return placed
}
