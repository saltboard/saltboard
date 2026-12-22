// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import android.view.Gravity
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.saltboard.data.model.GeoPoint
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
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
 * Activity track on an OpenFreeMap basemap (MapLibre Native in an AndroidView, design.md 6).
 *
 * - Cased line in [lineColor], round joins/caps; start = green dot with a white ring, end = checkered-flag disk.
 * - Camera fitted to the track with [cameraPadding], max zoom 17, no animation on first render.
 * - If the style cannot be loaded (offline, no cache), the track is drawn on a plain [fallbackColor] background.
 * - [interactive] = false: no gestures (header map in a scroll view); true: pan/zoom/rotate (full-screen map).
 * - With [runs], the session track is drawn muted ([transitColor]) and each run on top in [lineColor]
 *   ([accentColor] for the highlighted one) with a numbered start marker. [selectedRun] (a run number with GPS)
 *   switches to run scope: only that run, in [lineColor], with its start dot and end flag, camera fitted to it
 *   (ux-activity-extras.md §7); a run without GPS keeps the session view. null = session
 *   scope, fit to the whole track ([trackSelection], [cameraBounds]).
 * - [runsAreLaps] (laps, docs/ux-activity-extras.md 2.3): [lapMapLook]. The whole track is
 *   drawn normally and the [runs] stay hidden until one is selected; then the track is muted
 *   ([transitColor], thinner) under the selected lap, which gets its own start dot and end flag
 *   and the camera, however few its GPS points. A selected lap without any GPS point draws no
 *   segment and no start dot or end flag: the muted track stays as context, framed as for the
 *   whole activity. No numbered markers.
 * - Uses TextureView so the map can be clipped (rounded corners) by Compose.
 * - The map data credit ([MapCredit]) sits at the bottom end and MapLibre's attribution button at
 *   the bottom start, both at [MapCreditDefaults]'s margins from the map's bottom corners.
 * - With [LocalMapEngine] [MapEngine.StandIn] (QA renders, Robolectric tests, previews) no MapLibre
 *   code runs: [TrackMapStandIn] fills the same space, under the same credit, so the renders show
 *   the credit's place and size, and draws the same [lapMapLook].
 */
@Composable
fun TrackMap(
    track: List<GeoPoint>,
    lineColor: Color,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    cameraPadding: PaddingValues = TrackMapDefaults.cameraPadding(),
    fallbackColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    runs: List<TrackRun> = emptyList(),
    selectedRun: Int? = null,
    accentColor: Color = lineColor,
    transitColor: Color = MaterialTheme.colorScheme.outline,
    runsAreLaps: Boolean = false,
) {
    Box(modifier) {
        when (LocalMapEngine.current) {
            MapEngine.MapLibre -> MapLibreTrackMap(
                track = track,
                lineColor = lineColor,
                modifier = Modifier.matchParentSize(),
                interactive = interactive,
                cameraPadding = cameraPadding,
                fallbackColor = fallbackColor,
                runs = runs,
                selectedRun = selectedRun,
                accentColor = accentColor,
                transitColor = transitColor,
                runsAreLaps = runsAreLaps,
            )

            MapEngine.StandIn -> TrackMapStandIn(
                track = track,
                lineColor = lineColor,
                modifier = Modifier.matchParentSize(),
                cameraPadding = cameraPadding,
                backgroundColor = fallbackColor,
                laps = if (runsAreLaps) runs else emptyList(),
                selectedLap = if (runsAreLaps) selectedRun else null,
                transitColor = transitColor,
            )
        }
        MapCredit(interactive = interactive, modifier = Modifier.align(Alignment.BottomEnd))
    }
}

/** [TrackMap] drawn by MapLibre Native (the phone). */
@Composable
private fun MapLibreTrackMap(
    track: List<GeoPoint>,
    lineColor: Color,
    modifier: Modifier,
    interactive: Boolean,
    cameraPadding: PaddingValues,
    fallbackColor: Color,
    runs: List<TrackRun>,
    selectedRun: Int?,
    accentColor: Color,
    transitColor: Color,
    runsAreLaps: Boolean,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val dark = isSystemInDarkTheme()
    val geometry = remember(track) { TrackGeometry.of(track) }
    val casingColor = trackCasing(dark)
    val paddingPx = with(density) {
        intArrayOf(
            cameraPadding.calculateStartPadding(layoutDirection).roundToPx(),
            cameraPadding.calculateTopPadding().roundToPx(),
            cameraPadding.calculateEndPadding(layoutDirection).roundToPx(),
            cameraPadding.calculateBottomPadding().roundToPx(),
        )
    }
    val spec = TrackSpec(
        geometry = geometry,
        runs = runs.filter { it.points.isNotEmpty() },
        runsAreLaps = runsAreLaps,
        runArgb = lineColor.toArgb(),
        accentArgb = accentColor.toArgb(),
        transitArgb = transitColor.toArgb(),
        dark = dark,
        lineArgb = lineColor.toArgb(),
        casingArgb = casingColor.toArgb(),
        fallbackArgb = fallbackColor.toArgb(),
        paddingPx = paddingPx,
    )
    val attributionMargins = attributionMargins(interactive)

    val mapView = remember {
        MapLibreSetup.ensure(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .logoEnabled(false)
            .compassEnabled(interactive)
            .attributionEnabled(true)
            .attributionGravity(Gravity.BOTTOM or Gravity.START)
            .attributionMargins(attributionMargins)
            .scrollGesturesEnabled(interactive)
            .horizontalScrollGesturesEnabled(interactive)
            .zoomGesturesEnabled(interactive)
            .doubleTapGesturesEnabled(interactive)
            .quickZoomGesturesEnabled(interactive)
            .rotateGesturesEnabled(interactive)
            .tiltGesturesEnabled(false)
            .foregroundLoadColor(spec.fallbackArgb)
            .maxZoomPreference(TrackMapDefaults.MAX_ZOOM)
        MapView(context, options).apply { onCreate(null) }
    }
    val controller = remember(mapView) { TrackMapController(context, mapView) }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(mapView) {
        val observer = MapViewLifecycle(mapView)
        // addObserver replays ON_CREATE/ON_START/ON_RESUME up to the current state.
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            observer.stop()
            controller.release()
            mapView.onDestroy()
        }
    }

    Box(modifier = modifier.background(fallbackColor)) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.matchParentSize(),
            update = {
                controller.show(spec)
                controller.select(selectedRun)
                controller.attributionMargins(attributionMargins)
            },
        )
    }
}

/**
 * Forwards the screen's lifecycle to [mapView] (start, resume, pause, stop), each call once per
 * change, so a replayed event never starts or resumes the map twice.
 */
private class MapViewLifecycle(private val mapView: MapView) : LifecycleEventObserver {
    private var started = false
    private var resumed = false

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        when (event) {
            Lifecycle.Event.ON_START -> if (!started) {
                mapView.onStart()
                started = true
            }

            Lifecycle.Event.ON_RESUME -> if (!resumed) {
                mapView.onResume()
                resumed = true
            }

            Lifecycle.Event.ON_PAUSE -> if (resumed) {
                mapView.onPause()
                resumed = false
            }

            Lifecycle.Event.ON_STOP -> if (started) {
                mapView.onStop()
                started = false
            }

            else -> Unit
        }
    }

    /** Pauses and stops the map if it is running, before it is destroyed. */
    fun stop() {
        if (resumed) mapView.onPause()
        if (started) mapView.onStop()
        resumed = false
        started = false
    }
}

/** Loads the style, adds track layers and fits the camera. Falls back to a plain style if the basemap fails. */
private class TrackMapController(private val context: Context, private val mapView: MapView) {
    private var spec: TrackSpec? = null
    private var selected: Int? = null
    private var usingFallback = false
    private var map: MapLibreMap? = null
    private var style: Style? = null
    private var styleReady = false
    private var released = false
    private var shownAttributionMargins: IntArray? = null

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
    }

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
                fitCamera(animate = false)
            }
        }
    }

    private fun addTrack(style: Style, s: TrackSpec) {
        val geometry = s.geometry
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
                    PropertyFactory.lineOpacity(if (hasRuns) 0.7f else 1f),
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
        if (animate) map.animateCamera(update, durationMs) else map.moveCamera(update)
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
