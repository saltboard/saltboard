// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import android.view.View
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point

/**
 * Draws a [TrackSpec] on [mapView]: loads the style, adds the track's layers and fits the camera.
 * Falls back to a plain style if the basemap fails. Keeps [turn] in step with the map's bearing.
 */
internal class TrackMapController(
    private val context: Context,
    private val mapView: MapView,
    turn: MapTurn,
) {
    private var spec: TrackSpec? = null
    private var selected: Int? = null
    private var selectedPart: Int? = null
    private var usingFallback = false
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var styleReady = false
    private var released = false
    private var shownAttributionMargins: IntArray? = null

    /** Whether the camera glides to its new place; false jumps ("Remove animations"). */
    var animations = true

    private val failListener = MapView.OnDidFailLoadingMapListener { showFallback() }
    private val layoutListener = View.OnLayoutChangeListener {
            _,
            left,
            top,
            right,
            bottom,
            oldLeft,
            oldTop,
            oldRight,
            oldBottom,
        ->
        val oldWidth = oldRight - oldLeft
        val resized = (right - left) != oldWidth || (bottom - top) != (oldBottom - oldTop)
        // Re-fit on rotation/resize only; the first layout is handled by fitCamera(animate = false).
        if (resized && styleReady && oldWidth > 0) fitCamera(animate = true)
    }

    init {
        mapView.addOnDidFailLoadingMapListener(failListener)
        mapView.addOnLayoutChangeListener(layoutListener)
        turn.toNorth = ::turnToNorth
        mapView.getMapAsync { map ->
            fun follow() {
                turn.bearing = map.cameraPosition.bearing.toFloat()
            }
            map.addOnCameraMoveListener { follow() }
            map.addOnCameraIdleListener { follow() }
        }
    }

    private fun turnToNorth() {
        if (released) return
        map?.moveTo(CameraUpdateFactory.bearingTo(0.0), animate = true, ROTATION_EASE_MS)
    }

    private fun MapLibreMap.moveTo(update: CameraUpdate, animate: Boolean, durationMs: Int) =
        if (animate && animations) animateCamera(update, durationMs) else moveCamera(update)

    fun show(newSpec: TrackSpec) {
        if (released || newSpec == spec) return
        spec = newSpec
        usingFallback = false
        load(Style.Builder().fromUri(if (newSpec.dark) MapStyles.DARK else MapStyles.LIGHT))
    }

    /** Highlights run [number] (null = none) without reloading the style, and fits the camera to it. */
    fun select(number: Int?) {
        if (released || number == selected) return
        selected = number
        if (!styleReady) return
        style?.let { applySelection(it) }
        fitCamera(animate = true, durationMs = SCOPE_EASE_MS)
    }

    /** Mutes every part but the one at [index] (null = none is muted); the camera stays. */
    fun selectPart(index: Int?) {
        if (released || index == selectedPart) return
        selectedPart = index
        if (styleReady) style?.let { showParts(it, spec?.parts.orEmpty(), index) }
    }

    /** Moves the attribution button to [margins] (left, top, right, bottom px) when they change. */
    fun attributionMargins(margins: IntArray) {
        if (released || margins.contentEquals(shownAttributionMargins)) return
        shownAttributionMargins = margins
        mapView.getMapAsync { map ->
            if (!released) {
                map.uiSettings.setAttributionMargins(margins[0], margins[1], margins[2], margins[3])
            }
        }
    }

    fun release() {
        released = true
        mapView.removeOnDidFailLoadingMapListener(failListener)
        mapView.removeOnLayoutChangeListener(layoutListener)
    }

    private fun showFallback() {
        val s = spec ?: return
        if (released || usingFallback) return
        usingFallback = true
        load(Style.Builder().fromJson(fallbackStyleJson(s.fallbackArgb)))
    }

    private fun load(builder: Style.Builder) {
        val s = spec ?: return
        styleReady = false
        style = null
        mapView.getMapAsync { map ->
            if (released) return@getMapAsync
            this.map = map
            map.setMaxZoomPreference(TrackMapDefaults.MAX_ZOOM)
            map.setStyle(builder) { style ->
                if (released || spec != s) return@setStyle
                runCatching { addTrack(style, s) }
                this.style = style
                styleReady = true
                runCatching { applySelection(style) }
                showParts(style, s.parts, selectedPart)
                fitCamera(animate = false)
            }
        }
    }

    private fun addTrack(style: Style, s: TrackSpec) {
        val geometry = s.geometry
        if (s.parts.isNotEmpty()) {
            addParts(context, style, s, mapView.width, mapView.height)
            return
        }
        // Laps keep the normal track look until one is selected (applySelection).
        val hasRuns = s.runs.isNotEmpty() && !s.runsAreLaps
        if (geometry.hasLine) {
            val line = LineString.fromLngLats(
                geometry.points.map { (lat, lon) ->
                    Point.fromLngLat(lon, lat)
                },
            )
            style.addSource(GeoJsonSource(SOURCE_TRACK, line))
            style.addLayer(
                LineLayer(LAYER_CASING, SOURCE_TRACK).withProperties(
                    PropertyFactory.lineColor(s.casingArgb),
                    PropertyFactory.lineWidth(
                        if (hasRuns) TrackWidths.CONTEXT_CASING else TrackWidths.CASING,
                    ),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                ),
            )
            style.addLayer(
                LineLayer(LAYER_LINE, SOURCE_TRACK).withProperties(
                    // With runs, the session line is only the transit between them: thin and muted.
                    PropertyFactory.lineColor(if (hasRuns) s.transitArgb else s.lineArgb),
                    PropertyFactory.lineWidth(
                        if (hasRuns) TrackWidths.CONTEXT_LINE else TrackWidths.LINE,
                    ),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                ),
            )
        }
        if (s.runs.isNotEmpty()) addRuns(style, s)
        // Start dot + end flag: of the session without runs, of the selected run in run scope (see applySelection).
        addStartEnd(style, s)
    }

    /** Runs drawn in order (later on top), the highlighted run last, then all numbered start markers. */
    private fun addRuns(style: Style, s: TrackSpec) {
        val ordered = s.runs.sortedBy { if (it.highlight) Int.MAX_VALUE else it.number }
        for (run in ordered) {
            val color = if (run.highlight) s.accentArgb else s.runArgb
            val id = run.number
            if (run.points.size >= 2) {
                val line = LineString.fromLngLats(
                    run.points.map { (lat, lon) ->
                        Point.fromLngLat(lon, lat)
                    },
                )
                style.addSource(GeoJsonSource("$SOURCE_RUN$id", line))
                style.addLayer(
                    LineLayer("$LAYER_RUN_CASING$id", "$SOURCE_RUN$id").withProperties(
                        PropertyFactory.lineColor(s.casingArgb),
                        PropertyFactory.lineWidth(TrackWidths.CASING),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    ),
                )
                style.addLayer(
                    LineLayer("$LAYER_RUN_LINE$id", "$SOURCE_RUN$id").withProperties(
                        PropertyFactory.lineColor(color),
                        PropertyFactory.lineWidth(TrackWidths.LINE),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    ),
                )
            }
        }
        if (s.runsAreLaps) return
        for (run in ordered) {
            val (lat, lon) = run.points.first()
            val id = run.number
            val color = if (run.highlight) s.accentArgb else s.runArgb
            style.addImage("$IMAGE_RUN$id", numberMarkerBitmap(context, id, color))
            style.addSource(GeoJsonSource("$SOURCE_RUN_START$id", Point.fromLngLat(lon, lat)))
            style.addLayer(
                SymbolLayer("$LAYER_RUN_START$id", "$SOURCE_RUN_START$id").withProperties(
                    PropertyFactory.iconImage("$IMAGE_RUN$id"),
                    PropertyFactory.iconAllowOverlap(true),
                    PropertyFactory.iconIgnorePlacement(true),
                ),
            )
        }
    }

    private fun addStartEnd(style: Style, s: TrackSpec) {
        val start = s.geometry.start ?: return
        val end = s.geometry.end ?: return
        // End first, so the start dot stays visible on loops that finish where they began.
        style.addImage(IMAGE_FINISH, finishFlagBitmap(context))
        style.addSource(GeoJsonSource(SOURCE_END, Point.fromLngLat(end.second, end.first)))
        style.addLayer(
            SymbolLayer(LAYER_END, SOURCE_END).withProperties(
                PropertyFactory.iconImage(IMAGE_FINISH),
                PropertyFactory.iconAllowOverlap(true),
                PropertyFactory.iconIgnorePlacement(true),
            ),
        )
        style.addSource(GeoJsonSource(SOURCE_START, Point.fromLngLat(start.second, start.first)))
        style.addLayer(
            CircleLayer(LAYER_START, SOURCE_START).withProperties(
                PropertyFactory.circleRadius(7f),
                PropertyFactory.circleColor(START_GREEN),
                PropertyFactory.circleStrokeWidth(2f),
                PropertyFactory.circleStrokeColor(android.graphics.Color.WHITE),
            ),
        )
    }

    /**
     * Session scope: transit + all runs with numbered markers. Run scope: only the selected run (activity color)
     * with its start dot and end flag. A selected run without GPS keeps the session view.
     * Laps: [lapMapLook].
     */
    private fun applySelection(style: Style) {
        val s = spec ?: return
        // Laps apply their look even when no lap has a GPS point: a selected one still dims the track.
        if (s.runs.isEmpty() && !s.runsAreLaps) return
        val run = (trackSelection(s.runs, selected) as? TrackSelection.Segment)?.run
        fun show(layer: String, visible: Boolean) {
            style.getLayer(
                layer,
            )?.setProperties(
                PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE),
            )
        }
        val session = run == null
        if (s.runsAreLaps) {
            applyLapSelection(style, s, lapMapLook(s.geometry, s.runs, selected))
            return
        }
        show(LAYER_CASING, session)
        show(LAYER_LINE, session)
        for (r in s.runs) {
            val id = r.number
            val visible = session || r.number == run?.number
            show("$LAYER_RUN_CASING$id", visible)
            show("$LAYER_RUN_LINE$id", visible)
            show("$LAYER_RUN_START$id", session)
            style.getLayer("$LAYER_RUN_LINE$id")?.setProperties(
                PropertyFactory.lineColor(if (r.highlight && session) s.accentArgb else s.runArgb),
            )
        }
        show(LAYER_START, !session)
        show(LAYER_END, !session)
        if (run != null) {
            val (startLat, startLon) = run.points.first()
            val (endLat, endLon) = run.points.last()
            style.getSourceAs<GeoJsonSource>(
                SOURCE_START,
            )?.setGeoJson(Point.fromLngLat(startLon, startLat))
            style.getSourceAs<GeoJsonSource>(
                SOURCE_END,
            )?.setGeoJson(Point.fromLngLat(endLon, endLat))
        }
    }

    /** Draws [look]: the track plain or dimmed as context, the lap on top, the start dot and end flag. */
    private fun applyLapSelection(style: Style, s: TrackSpec, look: LapMapLook) {
        fun show(layer: String, visible: Boolean) {
            style.getLayer(
                layer,
            )?.setProperties(
                PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE),
            )
        }
        val dimmed = look.trackDimmed
        // The rest of the track stays visible as context: a thinner casing keeps the muted line
        // apart from the basemap's roads.
        show(LAYER_CASING, true)
        val casingWidth = if (dimmed) TrackWidths.CONTEXT_CASING else TrackWidths.CASING
        style.getLayer(LAYER_CASING)?.setProperties(PropertyFactory.lineWidth(casingWidth))
        style.getLayer(LAYER_LINE)?.setProperties(
            PropertyFactory.lineColor(if (dimmed) s.transitArgb else s.lineArgb),
            PropertyFactory.lineWidth(if (dimmed) TrackWidths.CONTEXT_LINE else TrackWidths.LINE),
        )
        for (r in s.runs) {
            val visible = r.number == look.lap?.number
            show("$LAYER_RUN_CASING${r.number}", visible)
            show("$LAYER_RUN_LINE${r.number}", visible)
            style.getLayer(
                "$LAYER_RUN_LINE${r.number}",
            )?.setProperties(PropertyFactory.lineColor(s.runArgb))
        }
        look.ends?.let { (start, end) ->
            style.getSourceAs<GeoJsonSource>(
                SOURCE_START,
            )?.setGeoJson(Point.fromLngLat(start.second, start.first))
            style.getSourceAs<GeoJsonSource>(
                SOURCE_END,
            )?.setGeoJson(Point.fromLngLat(end.second, end.first))
        }
        show(LAYER_START, look.ends != null)
        show(LAYER_END, look.ends != null)
    }

    private fun fitCamera(animate: Boolean, durationMs: Int = ROTATION_EASE_MS) {
        val map = map ?: return
        val s = spec ?: return
        val b = cameraBounds(s.geometry, s.runs, selected) ?: return
        if (mapView.width == 0 || mapView.height == 0) {
            mapView.post { if (!released) fitCamera(animate, durationMs) }
            return
        }
        val padding = fitPadding(s.paddingPx, mapView.width, mapView.height)
        val update = runCatching {
            CameraUpdateFactory.newLatLngBounds(
                LatLngBounds.from(b.north, b.east, b.south, b.west),
                padding.left,
                padding.top,
                padding.right,
                padding.bottom,
            )
        }.getOrNull() ?: return
        map.moveTo(update, animate, durationMs)
    }
}

private const val SOURCE_TRACK = "saltboard-track"
private const val SOURCE_START = "saltboard-track-start"
private const val SOURCE_END = "saltboard-track-end"
private const val LAYER_CASING = "saltboard-track-casing"
private const val LAYER_LINE = "saltboard-track-line"
private const val LAYER_START = "saltboard-track-start-dot"
private const val LAYER_END = "saltboard-track-end-flag"
private const val IMAGE_FINISH = "saltboard-finish-flag"
private const val SOURCE_RUN = "saltboard-run-"
private const val SOURCE_RUN_START = "saltboard-run-start-"
private const val LAYER_RUN_CASING = "saltboard-run-casing-"
private const val LAYER_RUN_LINE = "saltboard-run-line-"
private const val LAYER_RUN_START = "saltboard-run-marker-"
private const val IMAGE_RUN = "saltboard-run-number-"
private const val ROTATION_EASE_MS = 250
private const val SCOPE_EASE_MS = 400
