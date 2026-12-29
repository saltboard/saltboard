// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import android.view.Gravity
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
import io.github.saltboard.core.ui.motion.rememberAnimatorDurationScale
import io.github.saltboard.data.model.GeoPoint
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView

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
 *   (ux-activity-extras.md §7, [runMapLook]); a run without GPS keeps the session view. null = session
 *   scope, fit to the whole track ([trackSelection], [cameraBounds]).
 * - [runsAreLaps] (laps, docs/ux-activity-extras.md 2.3): [lapMapLook]. The whole track is
 *   drawn normally and the [runs] stay hidden until one is selected; then the track is muted
 *   ([transitColor], thinner) under the selected lap, which gets its own start dot and end flag
 *   and the camera, however few its GPS points. A selected lap without any GPS point draws no
 *   segment and no start dot or end flag: the muted track stays as context, framed as for the
 *   whole activity. No numbered markers.
 * - With [parts] (joined sessions, docs/ux-activity-extras.md 3.6) it draws their tracks instead of
 *   [track], one by one so no line crosses a break: each in its own colour and line style
 *   (`PartLines`) with its number where it starts. With [selectedPart] (an index) the others are
 *   muted under it like the track under a lap, and the camera stays on all of them.
 * - Uses TextureView so the map can be clipped (rounded corners) by Compose.
 * - The map data credit ([MapCredit]) sits at the bottom end and MapLibre's attribution button at
 *   the bottom start, both at [MapCreditDefaults]'s margins from the map's bottom corners.
 * - While the [interactive] map is turned, [MapCompass] stands at its top end.
 * - With [LocalMapEngine] [MapEngine.StandIn] (QA renders, Robolectric tests, previews) no MapLibre
 *   code runs: [TrackMapStandIn] fills the same space, under the same credit, so the renders show
 *   the credit's place and size, and draws the same [lapMapLook] and [runMapLook].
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
    parts: List<TrackPart> = emptyList(),
    selectedPart: Int? = null,
) {
    val turn = remember { MapTurn() }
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
                parts = parts,
                selectedPart = selectedPart,
                turn = turn,
            )

            MapEngine.StandIn -> TrackMapStandIn(
                track = track,
                lineColor = lineColor,
                modifier = Modifier.matchParentSize(),
                cameraPadding = cameraPadding,
                backgroundColor = fallbackColor,
                runs = runs,
                selectedRun = selectedRun,
                accentColor = accentColor,
                transitColor = transitColor,
                runsAreLaps = runsAreLaps,
                parts = parts,
                selectedPart = selectedPart,
                turn = turn.takeIf { interactive },
            )
        }
        MapCredit(interactive = interactive, modifier = Modifier.align(Alignment.BottomEnd))
        if (interactive) MapCompass(turn, Modifier.align(Alignment.TopEnd))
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
    parts: List<TrackPart>,
    selectedPart: Int?,
    turn: MapTurn,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val dark = isSystemInDarkTheme()
    val geometry = remember(track, parts) { geometryOf(track, parts) }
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
        parts = parts,
    )
    val attributionMargins = attributionMargins(interactive)
    val animations = rememberAnimatorDurationScale() != 0f

    val mapView = remember {
        MapLibreSetup.ensure(context)
        val options = MapLibreMapOptions.createFromAttributes(context)
            .textureMode(true)
            .logoEnabled(false)
            .compassEnabled(false)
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
    val controller = remember(mapView) { TrackMapController(context, mapView, turn) }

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
                controller.animations = animations
                controller.show(spec)
                controller.select(selectedRun)
                controller.selectPart(selectedPart)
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
