// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.ui.art.SceneClassifier
import io.github.saltboard.core.ui.art.SkyLight
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.effectiveSceneSetting
import java.time.LocalDate
import java.time.LocalTime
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
        date = LocalDate.of(2026, 12, 5),
        place = "Lagoon Bay",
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
 * The [ShareCardModel] of a preview case, as the Share screen would build it, with a map for a card of
 * [mapHeight] px ([PreviewShareCard] passes the laid out height, as the screen does).
 */
fun previewModel(
    case: PreviewCase,
    mapHeight: Int = shareMapHeight(case.format, case.parts.takeIf { it > 1 } ?: 0),
): ShareCardModel {
    val sport = case.sport
    val timeOfDay = SkyLight.at(null, null, null, LocalTime.of(case.hour, 0))
    val content = (if (case.parts > 1) joinedContent(case) else singleContent(case))
        .copy(timeOfDay = timeOfDay)
    val points = content.tracks.flatten()
    val palette = SharePalette.of(case.style.light(case.darkTheme, timeOfDay))
    val mapImage = if (case.mapMode == ShareMapMode.Map) {
        val width = case.format.widthPx - 2 * (if (case.format == ShareFormat.Story) 66 else 48)
        val camera = checkNotNull(shareMapCamera(points, width, mapHeight))
        ShareMapImage(syntheticMap(width, camera.heightPx, palette.darkMap), camera)
    } else {
        null
    }
    return ShareCardModel(
        content = content,
        format = case.format,
        palette = palette,
        mapMode = case.mapMode,
        routes = content.tracks,
        runMarkers = emptyList(),
        mapImage = mapImage,
        // Joined sessions as the app's own defaults show them, without the place.
        showPlace = case.parts == 1,
        secondary = content.metrics.take(3),
        showSweat = case.surfArt,
        scene = shareScene(sport.typeKey, surfArt = case.surfArt),
        // No position in the synthetic data: without a chosen scene the automatic setting is the default one, except for
        // the snow sports, which are always snowy (docs/ux-art.md §8).
        sceneSetting = effectiveSceneSetting(
            SportMotif.fromTypeKey(sport.typeKey),
            case.scene ?: SceneClassifier.classify(
                null,
                null,
                null,
                null,
                SportMotif.fromTypeKey(sport.typeKey),
            ),
            case.surfMode,
            place = case.scene?.place,
        ),
        showBrand = case.showBrand,
        showName = case.showName,
    )
}

/** Every motif with a scene has a preview sport (checked by ShareScenePlacementTest). */
val PREVIEW_MOTIFS: Set<SportMotif?>
    get() = PreviewSport.entries.map { SportMotif.fromTypeKey(it.typeKey) }.toSet()
