// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import io.github.saltboard.core.ui.theme.PartLines
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/*
 * The tracks of joined sessions on the map: each part has a muted pair of layers, which shows while
 * another part is selected, under its own coloured pair, and its number on top.
 */

private const val SOURCE_PART = "saltboard-part-"
private const val SOURCE_NUMBER = "saltboard-part-start-"
private const val LAYER_MUTED_CASING = "saltboard-part-muted-casing-"
private const val LAYER_MUTED_LINE = "saltboard-part-muted-line-"
private const val LAYER_CASING = "saltboard-part-casing-"
private const val LAYER_LINE = "saltboard-part-line-"
private const val LAYER_NUMBER = "saltboard-part-number-"
private const val IMAGE_NUMBER = "saltboard-part-number-image-"

/** Diameter (dp) of a part's number with the gap to the next one ([numberMarkerBitmap]). */
internal const val PART_NUMBER_STEP_DP = 26f

/** Adds the sources and layers of the parts of [s] to [style], for a map [width] × [height] px. */
internal fun addParts(context: Context, style: Style, s: TrackSpec, width: Int, height: Int) {
    val drawn = s.parts.filter { it.hasLine }
    drawn.forEach { part ->
        val line = LineString.fromLngLats(
            part.points.map { (lat, lon) ->
                Point.fromLngLat(lon, lat)
            },
        )
        style.addSource(GeoJsonSource("$SOURCE_PART${part.index}", line))
    }
    drawn.forEach { part ->
        val casing = TrackWidths.CONTEXT_CASING
        style.addLayer(partLine(LAYER_MUTED_CASING, part, s.casingArgb, casing, dashed = false))
        val line = TrackWidths.CONTEXT_LINE
        style.addLayer(partLine(LAYER_MUTED_LINE, part, s.transitArgb, line, dashed = true))
    }
    drawn.forEach { part ->
        val argb = part.color.toArgb()
        style.addLayer(
            partLine(LAYER_CASING, part, s.casingArgb, TrackWidths.CASING, dashed = false),
        )
        style.addLayer(partLine(LAYER_LINE, part, argb, TrackWidths.LINE, dashed = true))
    }
    val offsets = numberOffsets(drawn, s, width, height, context.resources.displayMetrics.density)
    drawn.forEachIndexed { i, part ->
        val id = part.index
        val (lat, lon) = part.points.first()
        style.addImage("$IMAGE_NUMBER$id", numberMarkerBitmap(context, id + 1, part.color.toArgb()))
        style.addSource(GeoJsonSource("$SOURCE_NUMBER$id", Point.fromLngLat(lon, lat)))
        style.addLayer(
            SymbolLayer("$LAYER_NUMBER$id", "$SOURCE_NUMBER$id").withProperties(
                PropertyFactory.iconImage("$IMAGE_NUMBER$id"),
                PropertyFactory.iconOffset(arrayOf(offsets[i].x, offsets[i].y)),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
    }
}

private fun partLine(
    layer: String,
    part: TrackPart,
    argb: Int,
    width: Float,
    dashed: Boolean,
): LineLayer {
    val line = LineLayer("$layer${part.index}", "$SOURCE_PART${part.index}").withProperties(
        PropertyFactory.lineColor(argb),
        PropertyFactory.lineWidth(width),
        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
    )
    PartLines.dashes(part.index)?.takeIf { dashed }?.let {
        line.setProperties(PropertyFactory.lineDasharray(it.toTypedArray()))
    }
    return line
}

/**
 * How far (dp) each number stands from its track's start, so numbers of parts that start at the
 * same spot do not cover each other: placed for the framing the map opens with.
 */
private fun numberOffsets(
    drawn: List<TrackPart>,
    s: TrackSpec,
    width: Int,
    height: Int,
    density: Float,
): List<Offset> {
    val mapWidth = (if (width > 0) width else FALLBACK_SIDE_PX).toFloat()
    val mapHeight = (if (height > 0) height else FALLBACK_SIDE_PX).toFloat()
    val inset = StandInInset(
        s.paddingPx[0].toFloat(),
        s.paddingPx[1].toFloat(),
        s.paddingPx[2].toFloat(),
        s.paddingPx[3].toFloat(),
    )
    val starts = drawn.map { it.points.first() }
    val at = standInPoints(starts, s.geometry.bounds, mapWidth, mapHeight, inset)
    val spread = spreadNumbers(at, mapWidth, PART_NUMBER_STEP_DP * density)
    return spread.zip(at) { to, from -> (to - from) / density }
}

/** A map's side (px) before it is laid out: about a phone's width. */
private const val FALLBACK_SIDE_PX = 1_080

/** Mutes all [parts] but the one at [selected]; null shows every part in its colour. */
internal fun showParts(style: Style, parts: List<TrackPart>, selected: Int?) {
    parts.filter { it.hasLine }.forEach { part ->
        val muted = selected != null && selected != part.index
        fun show(layer: String, visible: Boolean) {
            val value = if (visible) Property.VISIBLE else Property.NONE
            style.getLayer("$layer${part.index}")
                ?.setProperties(PropertyFactory.visibility(value))
        }
        show(LAYER_MUTED_CASING, muted)
        show(LAYER_MUTED_LINE, muted)
        show(LAYER_CASING, !muted)
        show(LAYER_LINE, !muted)
        show(LAYER_NUMBER, !muted)
    }
}
