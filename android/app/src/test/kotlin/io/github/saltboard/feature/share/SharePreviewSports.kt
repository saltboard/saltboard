// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asAndroidBitmap
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.ui.art.SceneClassifier
import io.github.saltboard.core.ui.art.SkyLight
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.map.TownMap
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.GeoPolyline
import io.github.saltboard.testing.InventedTown
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin

/** A synthetic track: a loop of [n] points around a made-up place (no real location). */
private fun syntheticTrack(n: Int = 120): List<LatLon> = (0 until n).map { i ->
    val t = 2 * Math.PI * i / n
    (10.0 + 0.012 * sin(t) + 0.004 * sin(3 * t)) to (20.0 + 0.02 * cos(t))
}

/** A flat, map-like bitmap (pale land, a lagoon, a few streets) instead of a MapLibre snapshot. */
private fun syntheticMap(widthPx: Int, heightPx: Int, dark: Boolean): Bitmap {
    val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(if (dark) 0xFF1E2A33.toInt() else 0xFFF1EFE8.toInt())
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = if (dark) 0xFF13324A.toInt() else 0xFFAAD3DF.toInt()
    canvas.drawOval(widthPx * 0.55f, heightPx * 0.1f, widthPx * 1.3f, heightPx * 0.9f, paint)
    paint.color = if (dark) 0xFF34434E.toInt() else 0xFFFFFFFF.toInt()
    paint.strokeWidth = 10f
    for (k in 0..6) {
        val y = heightPx * (0.1f + 0.13f * k)
        canvas.drawLine(0f, y, widthPx * 0.6f, y + 30f, paint)
    }
    return bitmap
}

/** The synthetic activity of [case]'s sport, with the numbers of [PreviewSport]. */
private fun singleContent(case: PreviewCase): ShareContent {
    val sport = case.sport
    return ShareContent(
        name = sport.title,
        typeKey = sport.typeKey,
        sport = SessionSport.of(sport.typeKey),
        date = case.date,
        place = PLACE,
        hero = sport.hero,
        metrics = sport.metrics,
        tracks = listOf(syntheticTrack()),
        runStarts = emptyList(),
        deviceModel = case.deviceModel,
        notFromGarmin = false,
        sweatMl = 1085.0,
    )
}

/**
 * The run around the marina of the invented town ([InventedTown]), built as the app builds a shared
 * activity: its distance, time and pace are those of the drawn track.
 */
internal fun townRun(case: PreviewCase): ShareContent {
    val town = InventedTown.instance
    val track = town.runTrack
    val metres = track.zipWithNext(::haversineMeters).sum()
    val seconds = town.runSeconds.toDouble()
    val start = case.date.atTime(case.hour, 0)
    val activity = Activity(
        activityName = case.sport.title,
        activityTypeDTO = ActivityType(typeKey = case.sport.typeKey),
        locationName = PLACE,
        summaryDTO = ActivitySummary(
            startTimeLocal = GARMIN_TIME.format(start),
            distance = metres,
            duration = seconds,
            movingDuration = seconds,
            averageSpeed = metres / seconds,
            averageHR = case.sport.metrics.single { it.kind == SessionMetricKind.AvgHr }
                .number.toDouble(),
            waterEstimated = seconds / 60 * SWEAT_ML_A_MINUTE,
        ),
    )
    val line = GeoPolyline(polyline = track.map { (lat, lon) -> GeoPoint(lat, lon) })
    return buildShareContent(activity, ActivityDetails(geoPolylineDTO = line), fit = null)
        .copy(deviceModel = case.deviceModel)
}

/** A made-up name. */
private const val PLACE = "Lagoon Bay"
private const val SWEAT_ML_A_MINUTE = 20.0
private val GARMIN_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

/** What the image of [case] tells: one activity, joined ones or the run in the invented town. */
internal fun previewContent(case: PreviewCase): ShareContent = when {
    case.inTown -> townRun(case)
    case.parts > 1 -> joinedContent(case)
    else -> singleContent(case)
}

/**
 * The [ShareCardModel] of a preview case, as the Share screen would build it, with a map for a card
 * of [mapHeight] px ([PreviewShareCard] passes the laid out height, as the screen does).
 */
fun previewModel(
    case: PreviewCase,
    mapHeight: Int = shareMapHeight(case.format, case.parts.takeIf { it > 1 } ?: 0),
): ShareCardModel {
    val sport = case.sport
    val timeOfDay = SkyLight.at(null, null, null, LocalTime.of(case.hour, 0))
    val motif = SportMotif.fromTypeKey(sport.typeKey)
    val content = previewContent(case).copy(
        timeOfDay = timeOfDay,
        // No position in the synthetic data: without a chosen scene the automatic setting is the
        // default one, except for the snow sports, which are always snowy (docs/ux-art.md §8).
        sceneSetting = case.scene ?: SceneClassifier.classify(null, null, null, null, motif),
    )
    val points = content.tracks.flatten()
    // The whole synthetic tracks, as with "Hide start and end" off.
    val card = shareCardModel(
        content,
        ShareUiState(
            options = ShareOptions(
                format = case.format,
                style = case.style,
                mapMode = case.mapMode,
                // Joined sessions as the app's own defaults show them, without the place.
                showPlace = case.parts == 1,
                showName = case.showName,
            ),
            surfMode = case.surfMode,
            showBrand = case.showBrand,
        ),
        shownTracks(content, hideEnds = false),
        darkTheme = case.darkTheme,
        surfArt = case.surfArt,
        place = case.scene?.place,
    )
    if (case.mapMode != ShareMapMode.Map) return card
    val width = case.format.cardWidthPx
    val camera = checkNotNull(shareMapCamera(points, width, mapHeight))
    val dark = card.palette.darkMap
    val map = if (case.inTown) {
        TownMap.image(
            Size(camera.widthPx.toFloat(), camera.heightPx.toFloat()),
            camera.pixelRatio.toFloat(),
            dark,
        ) { place -> camera.project(place).let { (x, y) -> Offset(x, y) } }.asAndroidBitmap()
    } else {
        syntheticMap(width, camera.heightPx, dark)
    }
    return card.withMap(ShareMap(ShareMapImage(map, camera, mapHeight)))
}

/** Every motif with a scene has a preview sport (checked by ShareScenePlacementTest). */
val PREVIEW_MOTIFS: Set<SportMotif?>
    get() = PreviewSport.entries.map { SportMotif.fromTypeKey(it.typeKey) }.toSet()
