// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.Gravity
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.ColorUtils
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.saltboard.core.ui.Format
import io.github.saltboard.data.model.GeoPoint
import kotlin.math.max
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

/** OpenFreeMap vector styles: free, no API key (design.md 6). */
object MapStyles {
    const val LIGHT = "https://tiles.openfreemap.org/styles/liberty"
    const val DARK = "https://tiles.openfreemap.org/styles/dark"
}

/** Camera padding of design.md 6: 48 dp sides and top (add the status bar on top), 56 dp bottom. */
object TrackMapDefaults {
    fun cameraPadding(extraTop: Dp = 0.dp): PaddingValues =
        PaddingValues(start = 48.dp, top = 48.dp + extraTop, end = 48.dp, bottom = 56.dp)

    const val MAX_ZOOM = 17.0
}

/** Bounding box of a track in degrees. */
data class TrackBounds(val north: Double, val east: Double, val south: Double, val west: Double) {
    val latSpan: Double get() = north - south
    val lonSpan: Double get() = east - west
}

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
                if (lat.isNaN() || lon.isNaN() || lat !in -90.0..90.0 ||
                    lon !in -180.0..180.0
                ) {
                    return@mapNotNull null
                }
                // (0, 0) is what some devices write before the first fix.
                if (lat == 0.0 && lon == 0.0) return@mapNotNull null
                lat to lon
            }
            return TrackGeometry(points, boundsOf(points))
        }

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

/** Everything the map draws; a new value restyles the map. */
private data class TrackSpec(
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
) {
    override fun equals(other: Any?): Boolean = other is TrackSpec &&
        geometry == other.geometry && runs == other.runs && runsAreLaps == other.runsAreLaps &&
        runArgb == other.runArgb && accentArgb == other.accentArgb &&
        transitArgb == other.transitArgb && dark == other.dark && lineArgb == other.lineArgb &&
        casingArgb == other.casingArgb && fallbackArgb == other.fallbackArgb &&
        paddingPx.contentEquals(other.paddingPx)

    override fun hashCode(): Int =
        listOf(geometry, runs, runsAreLaps, runArgb, accentArgb, transitArgb, dark, lineArgb, casingArgb, fallbackArgb, paddingPx.contentHashCode()).hashCode()
}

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
 *   (ux-activity-extras.md §7). null = session scope, fit to the whole track.
 * - [runsAreLaps] (laps, docs/ux-activity-extras.md 2.3): the whole track is drawn normally and the [runs] stay
 *   hidden until one is selected; then the track is muted ([transitColor] at 55%) under the selected lap, which gets
 *   its own start dot and end flag. No numbered markers.
 * - Uses TextureView so the map can be clipped (rounded corners) by Compose.
 * - The map data credit ([MapCredit]) sits at the bottom end and MapLibre's attribution button at
 *   the bottom start, both at [MapCreditDefaults]'s margins from the map's bottom corners.
 * - With [LocalMapEngine] [MapEngine.StandIn] (QA renders, Robolectric tests, previews) no MapLibre
 *   code runs: [TrackMapStandIn] fills the same space, under the same credit, so the renders show
 *   the credit's place and size.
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
    val casingColor = if (dark) Color(0xFF0F1514) else Color.White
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
 * Margins (left, top, right, bottom px) of MapLibre's attribution button at the bottom start: the
 * credit's margins ([MapCreditDefaults]) on both sides, so the button mirrors in right to left,
 * and on the [interactive] full-screen map clear of the navigation bar and display cutouts.
 */
@Composable
private fun attributionMargins(interactive: Boolean): IntArray {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing.takeIf { interactive }
    val side = with(density) { MapCreditDefaults.side.roundToPx() }
    return intArrayOf(
        side + (insets?.getLeft(density, layoutDirection) ?: 0),
        0,
        side + (insets?.getRight(density, layoutDirection) ?: 0),
        with(density) { MapCreditDefaults.bottom.roundToPx() } + (insets?.getBottom(density) ?: 0),
    )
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
                    PropertyFactory.lineWidth(if (hasRuns) 5f else 7f),
                    PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                    PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                ),
            )
            style.addLayer(
                LineLayer(LAYER_LINE, SOURCE_TRACK).withProperties(
                    // With runs, the session line is only the transit between them: thin and muted.
                    PropertyFactory.lineColor(if (hasRuns) s.transitArgb else s.lineArgb),
                    PropertyFactory.lineWidth(if (hasRuns) 3f else 5f),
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
                        PropertyFactory.lineWidth(7f),
                        PropertyFactory.lineCap(Property.LINE_CAP_ROUND),
                        PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND),
                    ),
                )
                style.addLayer(
                    LineLayer("$LAYER_RUN_LINE$id", "$SOURCE_RUN$id").withProperties(
                        PropertyFactory.lineColor(color),
                        PropertyFactory.lineWidth(5f),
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
     */
    private fun applySelection(style: Style) {
        val s = spec ?: return
        if (s.runs.isEmpty()) return
        val run = selected?.let { n -> s.runs.firstOrNull { it.number == n } }?.takeIf {
            it.points.size >=
                2
        }
        fun show(layer: String, visible: Boolean) {
            style.getLayer(
                layer,
            )?.setProperties(
                PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE),
            )
        }
        val session = run == null
        if (s.runsAreLaps) {
            applyLapSelection(style, s, run)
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

    /** Lap scope: the track muted under lap [lap] with its start dot and end flag; whole scope: the plain track. */
    private fun applyLapSelection(style: Style, s: TrackSpec, lap: TrackRun?) {
        fun show(layer: String, visible: Boolean) {
            style.getLayer(
                layer,
            )?.setProperties(
                PropertyFactory.visibility(if (visible) Property.VISIBLE else Property.NONE),
            )
        }
        val whole = lap == null
        // The rest of the track stays visible as context: a thinner casing keeps the muted line
        // apart from the basemap's roads (without it, the 55% outline line vanished and only the
        // lap seemed to be drawn).
        show(LAYER_CASING, true)
        val casingWidth = if (whole) 7f else 5f
        style.getLayer(LAYER_CASING)?.setProperties(PropertyFactory.lineWidth(casingWidth))
        style.getLayer(LAYER_LINE)?.setProperties(
            PropertyFactory.lineColor(if (whole) s.lineArgb else s.transitArgb),
            PropertyFactory.lineWidth(if (whole) 5f else 3f),
            PropertyFactory.lineOpacity(if (whole) 1f else LAP_CONTEXT_OPACITY),
        )
        for (r in s.runs) {
            val visible = r.number == lap?.number
            show("$LAYER_RUN_CASING${r.number}", visible)
            show("$LAYER_RUN_LINE${r.number}", visible)
            style.getLayer(
                "$LAYER_RUN_LINE${r.number}",
            )?.setProperties(PropertyFactory.lineColor(s.runArgb))
        }
        val start = lap?.points?.first() ?: s.geometry.start
        val end = lap?.points?.last() ?: s.geometry.end
        if (start !=
            null
        ) {
            style.getSourceAs<GeoJsonSource>(
                SOURCE_START,
            )?.setGeoJson(Point.fromLngLat(start.second, start.first))
        }
        if (end !=
            null
        ) {
            style.getSourceAs<GeoJsonSource>(
                SOURCE_END,
            )?.setGeoJson(Point.fromLngLat(end.second, end.first))
        }
        show(LAYER_START, true)
        show(LAYER_END, true)
    }

    private fun fitCamera(animate: Boolean, durationMs: Int = ROTATION_EASE_MS) {
        val map = map ?: return
        val s = spec ?: return
        val runBounds = selected?.let { n -> s.runs.firstOrNull { it.number == n } }?.takeIf {
            it.points.size >=
                2
        }?.bounds
        val b = runBounds ?: s.geometry.bounds ?: return
        if (mapView.width == 0 || mapView.height == 0) {
            mapView.post { if (!released) fitCamera(animate, durationMs) }
            return
        }
        val p = s.paddingPx
        // Never let the padding eat the whole view (small maps, landscape).
        val left = p[0].coerceAtMost(mapView.width / 3)
        val right = p[2].coerceAtMost(mapView.width / 3)
        val top = p[1].coerceAtMost(mapView.height / 2)
        val bottom = p[3].coerceAtMost(mapView.height / 4)
        val update = runCatching {
            CameraUpdateFactory.newLatLngBounds(
                LatLngBounds.from(b.north, b.east, b.south, b.west),
                left,
                top,
                right,
                bottom,
            )
        }.getOrNull() ?: return
        if (animate) map.animateCamera(update, durationMs) else map.moveCamera(update)
    }
}

/** A minimal style with only a background: used when the basemap cannot be loaded. */
private fun fallbackStyleJson(argb: Int): String {
    val hex = "#%06X".format(argb and 0xFFFFFF)
    return """{"version":8,"name":"saltboard-fallback","sources":{},"layers":[""" +
        """{"id":"background","type":"background","paint":{"background-color":"$hex"}}]}"""
}

/** 16 dp disk with a 4x4 black/white checker and a thin white ring (design.md 6: end marker). */
private fun finishFlagBitmap(context: Context): Bitmap {
    val metrics = context.resources.displayMetrics
    val size = (16 * metrics.density).toInt().coerceAtLeast(16)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    val radius = size / 2f
    val ring = (1.5f * metrics.density).coerceAtLeast(1f)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(radius, radius, radius, paint)
    val inner = radius - ring
    val clip = Path().apply { addCircle(radius, radius, inner, Path.Direction.CW) }
    canvas.save()
    canvas.clipPath(clip)
    val cells = 4
    val cell = size / cells.toFloat()
    for (row in 0 until cells) {
        for (col in 0 until cells) {
            paint.color =
                if ((row + col) % 2 ==
                    0
                ) {
                    android.graphics.Color.BLACK
                } else {
                    android.graphics.Color.WHITE
                }
            canvas.drawRect(col * cell, row * cell, (col + 1) * cell, (row + 1) * cell, paint)
        }
    }
    canvas.restore()
    return bitmap
}

/** 22 dp disk in the run color with a white ring and the run number (run start markers). */
private fun numberMarkerBitmap(context: Context, number: Int, argb: Int): Bitmap {
    val metrics = context.resources.displayMetrics
    val size = (22 * metrics.density).toInt().coerceAtLeast(22)
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    bitmap.density = metrics.densityDpi
    val canvas = Canvas(bitmap)
    val radius = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = android.graphics.Color.WHITE
    canvas.drawCircle(radius, radius, radius, paint)
    paint.color = argb or (0xFF shl 24)
    canvas.drawCircle(radius, radius, radius - 2 * metrics.density, paint)
    val text = Format.integer(number)
    val fill = argb or (0xFF shl 24)
    // Light run colors (dark theme) get dark digits so the number keeps its contrast.
    paint.color =
        if (ColorUtils.calculateLuminance(fill) >
            0.45
        ) {
            android.graphics.Color.BLACK
        } else {
            android.graphics.Color.WHITE
        }
    paint.textAlign = Paint.Align.CENTER
    paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
    paint.textSize = (if (text.length > 2) 9f else 11f) * metrics.density
    val baseline = radius - (paint.descent() + paint.ascent()) / 2
    canvas.drawText(text, radius, baseline, paint)
    return bitmap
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

/** The whole track under a selected lap: muted to 55% (docs/ux-activity-extras.md 2.3). */
private const val LAP_CONTEXT_OPACITY = 0.55f

/** trendGood light (design.md 6: start marker). */
internal val START_GREEN = android.graphics.Color.rgb(0x1A, 0x6B, 0x3C)
