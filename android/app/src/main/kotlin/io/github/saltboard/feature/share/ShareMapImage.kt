// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.createBitmap
import io.github.saltboard.core.ui.map.LocalMapEngine
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.core.ui.map.MapLibreSetup
import io.github.saltboard.core.ui.map.MapStyles
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.Style
import org.maplibre.android.snapshotter.MapSnapshotter

/**
 * A basemap image for the map card and the camera it was taken with ([MapCamera.project] draws the
 * route on it).
 */
class ShareMapImage(val bitmap: Bitmap, val camera: MapCamera)

/**
 * The map card's snapshot as far as it is: its [image], or that it [failed] (offline), when the
 * card shows the route alone and the options say why.
 */
data class ShareMap(val image: ShareMapImage? = null, val failed: Boolean = false)

/**
 * The snapshot for [card], taken again when its route, format or map style changes; empty meanwhile
 * and for a card without a map. [heightPx] is how high the card is laid out, so that the whole
 * track shows; until the first layout (null) there is nothing to take.
 */
@Composable
internal fun rememberShareMap(card: ShareCardModel, heightPx: Int?): ShareMap {
    val context = LocalContext.current
    val engine = LocalMapEngine.current
    val standInArgb = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
    val width = card.format.cardWidthPx
    val dark = card.palette.darkMap
    val route = remember(card.tracks) { card.tracks.routes.flatten() }
    var map by remember { mutableStateOf(ShareMap()) }
    LaunchedEffect(card.mapMode, route, dark, card.format, heightPx) {
        map = ShareMap()
        if (card.mapMode == ShareMapMode.Map && route.size >= 2 && heightPx != null) {
            val image = when (engine) {
                MapEngine.MapLibre -> snapshotMap(context, route, width, heightPx, dark)
                MapEngine.StandIn -> standInMapImage(route, width, heightPx, standInArgb)
            }
            map = ShareMap(image, failed = image == null)
        }
    }
    return map
}

/**
 * Extra rows rendered below the card and cropped away: MapLibre draws its own attribution there (we
 * print ours).
 */
private const val CROP_FRACTION = 0.18

/**
 * Logical-to-image pixel ratio of the snapshot: tiles and labels at a readable size on a 1080 px
 * image.
 */
private const val PIXEL_RATIO = 2.0

/**
 * A MapLibre snapshot of the OpenFreeMap style the app already uses (light or [dark]), fitted to
 * [points], for a [widthPx] x [heightPx] map card (docs/ux-activity-extras.md 3.2). Only tiles are
 * fetched, from the same tile host as the in-app map; nothing about the activity is sent. Null when
 * the style or tiles fail (offline): the screen then falls back to "Route only". Must be called on
 * the main thread.
 */
suspend fun snapshotMap(
    context: Context,
    points: List<LatLon>,
    widthPx: Int,
    heightPx: Int,
    dark: Boolean,
): ShareMapImage? {
    val camera = shareMapCamera(points, widthPx, heightPx) ?: return null
    val fullHeight = camera.heightPx
    MapLibreSetup.ensure(context)
    val (lat, lon) = camera.center
    val options = MapSnapshotter.Options(
        (widthPx / PIXEL_RATIO).toInt(),
        (fullHeight / PIXEL_RATIO).toInt(),
    )
        .withStyleBuilder(Style.Builder().fromUri(if (dark) MapStyles.DARK else MapStyles.LIGHT))
        .withCameraPosition(
            CameraPosition.Builder().target(LatLng(lat, lon)).zoom(camera.zoom).build(),
        )
        .withPixelRatio(PIXEL_RATIO.toFloat())
        .withLogo(false)
    val snapshotter = MapSnapshotter(context.applicationContext, options)
    return suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { val _ = runCatching { snapshotter.cancel() } }
        snapshotter.start(
            { snapshot ->
                val bitmap = snapshot.bitmap
                // The camera assumed the requested size; use the real bitmap size for projection.
                val real = camera.copy(widthPx = bitmap.width, heightPx = bitmap.height)
                if (cont.isActive) {
                    cont.resume(ShareMapImage(bitmap, real))
                }
            },
            { _ -> if (cont.isActive) cont.resume(null) },
        )
    }
}

/**
 * The camera of a [widthPx] x [heightPx] map card's snapshot: rendered [CROP_FRACTION] taller, the
 * tracks fitted into the visible part above the credit ([shareTrackHeight]), or in a low card
 * beside it ([shareTrackLeft]), with room for their numbers.
 * Null without at least 2 points.
 */
fun shareMapCamera(points: List<LatLon>, widthPx: Int, heightPx: Int): MapCamera? = MapCamera.fit(
    points,
    widthPx,
    (heightPx * (1 + CROP_FRACTION)).toInt(),
    visibleHeightPx = shareTrackHeight(heightPx),
    hiddenLeftPx = shareTrackLeft(heightPx),
    pixelRatio = PIXEL_RATIO,
    minPaddingPx = TRACK_MARGIN_PX,
)

/**
 * The map card's image without MapLibre ([MapEngine.StandIn]):
 * a plain [argb] surface of the snapshot's size and camera, so the card keeps its layout and
 * draws the route as over a real snapshot. No tiles, no network. Null like [snapshotMap] without
 * at least 2 points.
 */
fun standInMapImage(points: List<LatLon>, widthPx: Int, heightPx: Int, argb: Int): ShareMapImage? {
    val camera = shareMapCamera(points, widthPx, heightPx) ?: return null
    val bitmap = createBitmap(camera.widthPx, camera.heightPx)
    bitmap.eraseColor(argb)
    return ShareMapImage(bitmap, camera)
}
