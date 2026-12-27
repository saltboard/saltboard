// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import io.github.saltboard.data.model.GeoPoint
import kotlin.math.max

/** Bounding box of a track in degrees. */
data class TrackBounds(val north: Double, val east: Double, val south: Double, val west: Double)

/** Valid track coordinates (lat, lon) plus their bounds. Pure Kotlin: unit-tested on the JVM. */
data class TrackGeometry(val points: List<Pair<Double, Double>>, val bounds: TrackBounds?) {
    val hasLine: Boolean get() = points.size >= 2
    val start: Pair<Double, Double>? get() = points.firstOrNull()
    val end: Pair<Double, Double>? get() = points.lastOrNull()

    companion object {
        /** Smallest span (degrees, about 50 m) the camera is fitted to, so a near-stationary track is not zoomed in absurdly. */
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

        /** Bounds of [points], widened symmetrically to at least [minSpan] degrees in each direction. Null when empty. */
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
 * One active segment ("run", e.g. a wave ridden while wakesurfing) drawn on top of the muted session track.
 * [number] is shown in its start marker; [highlight] = the longest run, drawn in the accent color.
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

/** Camera padding of a map, one value per side (px). */
internal data class FitPadding(val left: Int, val top: Int, val right: Int, val bottom: Int)

/**
 * The camera padding on a map [width] × [height] px: [paddingPx] (left, top, right, bottom px),
 * each side at most a third of the width, the top at most half and the bottom at most a quarter of
 * the height, so the padding never eats the whole view (small maps, landscape).
 */
internal fun fitPadding(paddingPx: IntArray, width: Int, height: Int): FitPadding = FitPadding(
    left = paddingPx[0].coerceAtMost(width / 3),
    top = paddingPx[1].coerceAtMost(height / 2),
    right = paddingPx[2].coerceAtMost(width / 3),
    bottom = paddingPx[3].coerceAtMost(height / 4),
)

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
    val paddingPx: IntArray,
    val parts: List<TrackPart> = emptyList(),
) {
    override fun equals(other: Any?): Boolean = other is TrackSpec &&
        geometry == other.geometry && runs == other.runs && runsAreLaps == other.runsAreLaps &&
        runArgb == other.runArgb && accentArgb == other.accentArgb &&
        transitArgb == other.transitArgb && dark == other.dark && lineArgb == other.lineArgb &&
        casingArgb == other.casingArgb && fallbackArgb == other.fallbackArgb &&
        parts == other.parts && paddingPx.contentEquals(other.paddingPx)

    override fun hashCode(): Int =
        listOf(geometry, runs, runsAreLaps, runArgb, accentArgb, transitArgb, dark, lineArgb, casingArgb, fallbackArgb, paddingPx.contentHashCode(), parts).hashCode()
}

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
