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
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.cos
import kotlin.math.sin
import org.robolectric.annotation.Config

/** A sport with a scene and its synthetic activity. */
enum class PreviewSport(
    val key: String,
    val typeKey: String,
    val title: String,
    val hero: SessionMetric,
    val metrics: List<SessionMetric>,
) {
    Wakesurf(
        "wakesurf",
        "wakesurfing",
        "Evening wakesurf",
        SessionMetric(SessionMetricKind.Waves, "14", count = 14),
        listOf(
            SessionMetric(SessionMetricKind.LongestWave, "2:41"),
            SessionMetric(SessionMetricKind.RidingTime, "21:35"),
            SessionMetric(SessionMetricKind.MaxSpeed, "19.8", "km/h"),
        ),
    ),
    Wakeboard(
        "wakeboard",
        "wakeboarding",
        "Lake laps",
        SessionMetric(SessionMetricKind.Duration, "48:10"),
        listOf(
            SessionMetric(SessionMetricKind.MaxSpeed, "36.2", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "138", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "412", "kcal"),
        ),
    ),
    Surf(
        "surf",
        "surfing_v2",
        "Dawn patrol",
        SessionMetric(SessionMetricKind.Waves, "11", count = 11),
        listOf(
            SessionMetric(SessionMetricKind.LongestWave, "0:24"),
            SessionMetric(SessionMetricKind.RidingTime, "2:52"),
            SessionMetric(SessionMetricKind.MaxSpeed, "27.4", "km/h"),
        ),
    ),
    Kite(
        "kitesurf",
        "kiteboarding_v2",
        "Kite session",
        SessionMetric(SessionMetricKind.Distance, "34.6", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:31:20"),
            SessionMetric(SessionMetricKind.MaxSpeed, "41.3", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "129", "bpm"),
        ),
    ),
    Windsurf(
        "windsurf",
        "windsurfing_v2",
        "Windsurf",
        SessionMetric(SessionMetricKind.Distance, "28.9", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:20:45"),
            SessionMetric(SessionMetricKind.MaxSpeed, "44.1", "km/h"),
            SessionMetric(SessionMetricKind.Calories, "688", "kcal"),
        ),
    ),
    Wingfoil(
        "wingfoil",
        "wing_foil",
        "Wing foil",
        SessionMetric(SessionMetricKind.Distance, "18.2", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:05:10"),
            SessionMetric(SessionMetricKind.MaxSpeed, "32.0", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "124", "bpm"),
        ),
    ),
    Sup(
        "sup",
        "stand_up_paddleboarding",
        "SUP tour",
        SessionMetric(SessionMetricKind.Distance, "7.84", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:22:30"),
            SessionMetric(SessionMetricKind.AvgSpeed, "5.7", "km/h"),
            SessionMetric(SessionMetricKind.Calories, "455", "kcal"),
        ),
    ),
    Waterski(
        "waterski",
        "waterskiing",
        "Slalom ski",
        SessionMetric(SessionMetricKind.Duration, "32:15"),
        listOf(
            SessionMetric(SessionMetricKind.MaxSpeed, "52.6", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "142", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "301", "kcal"),
        ),
    ),
    Pool(
        "pool",
        "lap_swimming",
        "Pool swim",
        SessionMetric(SessionMetricKind.Distance, "2,000", "m"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "41:20"),
            SessionMetric(SessionMetricKind.Pace100, "2:04", "/100 m"),
            SessionMetric(SessionMetricKind.Intervals, "8"),
        ),
    ),
    OpenWater(
        "open_water",
        "open_water_swimming",
        "Open-water swim",
        SessionMetric(SessionMetricKind.Distance, "1.92", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "38:55"),
            SessionMetric(SessionMetricKind.Pace100, "2:01", "/100 m"),
            SessionMetric(SessionMetricKind.AvgHr, "137", "bpm"),
        ),
    ),
    Run(
        "run",
        "running",
        "Morning run",
        SessionMetric(SessionMetricKind.Distance, "10.24", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "52:18"),
            SessionMetric(SessionMetricKind.AvgPace, "5:06", "/km"),
            SessionMetric(SessionMetricKind.AvgHr, "152", "bpm"),
        ),
    ),
    Trail(
        "trail",
        "trail_running",
        "Ridge trail",
        SessionMetric(SessionMetricKind.Distance, "14.6", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:38:02"),
            SessionMetric(SessionMetricKind.ElevGain, "612", "m"),
            SessionMetric(SessionMetricKind.AvgHr, "148", "bpm"),
        ),
    ),
    Walk(
        "walk",
        "walking",
        "Beach walk",
        SessionMetric(SessionMetricKind.Distance, "5.31", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:02:14"),
            SessionMetric(SessionMetricKind.AvgPace, "11:43", "/km"),
            SessionMetric(SessionMetricKind.Calories, "289", "kcal"),
        ),
    ),
    Hike(
        "hike",
        "hiking",
        "Summit hike",
        SessionMetric(SessionMetricKind.Distance, "12.9", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "4:12:30"),
            SessionMetric(SessionMetricKind.ElevGain, "1,045", "m"),
            SessionMetric(SessionMetricKind.Calories, "1,210", "kcal"),
        ),
    ),
    Bike(
        "bike",
        "road_biking",
        "Coast ride",
        SessionMetric(SessionMetricKind.Distance, "62.4", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "2:05:40"),
            SessionMetric(SessionMetricKind.AvgSpeed, "29.8", "km/h"),
            SessionMetric(SessionMetricKind.ElevGain, "540", "m"),
        ),
    ),
    Strength(
        "strength",
        "strength_training",
        "Strength",
        SessionMetric(SessionMetricKind.Duration, "55:00"),
        listOf(
            SessionMetric(SessionMetricKind.AvgHr, "112", "bpm"),
            SessionMetric(SessionMetricKind.MaxHr, "158", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "356", "kcal"),
        ),
    ),
    Cardio(
        "cardio",
        "indoor_cardio",
        "Indoor cardio",
        SessionMetric(SessionMetricKind.Duration, "40:00"),
        listOf(
            SessionMetric(SessionMetricKind.AvgHr, "139", "bpm"),
            SessionMetric(SessionMetricKind.MaxHr, "171", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "420", "kcal"),
        ),
    ),
    Rowing(
        "rowing",
        "indoor_rowing",
        "Indoor rowing",
        SessionMetric(SessionMetricKind.Distance, "5.00", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "20:50"),
            SessionMetric(SessionMetricKind.Pace500, "2:05", "/500 m"),
            SessionMetric(SessionMetricKind.AvgHr, "151", "bpm"),
        ),
    ),
    AlpineSki(
        "alpine_ski",
        "resort_skiing",
        "Powder morning",
        SessionMetric(SessionMetricKind.Distance, "38.4", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "4:05:20"),
            SessionMetric(SessionMetricKind.MaxSpeed, "71.2", "km/h"),
            SessionMetric(SessionMetricKind.Calories, "1,140", "kcal"),
        ),
    ),
    Snowboard(
        "snowboard",
        "resort_snowboarding",
        "Park laps",
        SessionMetric(SessionMetricKind.Distance, "26.7", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "3:12:45"),
            SessionMetric(SessionMetricKind.MaxSpeed, "58.9", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "121", "bpm"),
        ),
    ),
    SkiTouring(
        "ski_touring",
        "backcountry_skiing",
        "Skin to the col",
        SessionMetric(SessionMetricKind.ElevGain, "1,280", "m"),
        listOf(
            SessionMetric(SessionMetricKind.Distance, "14.2", "km"),
            SessionMetric(SessionMetricKind.Duration, "5:21:10"),
            SessionMetric(SessionMetricKind.AvgHr, "138", "bpm"),
        ),
    ),
    XcClassic(
        "xc_ski",
        "cross_country_skiing_ws",
        "Classic loop",
        SessionMetric(SessionMetricKind.Distance, "18.6", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:34:20"),
            SessionMetric(SessionMetricKind.AvgSpeed, "11.8", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "146", "bpm"),
        ),
    ),
    XcSkate(
        "xc_skate",
        "skate_skiing_ws",
        "Skate intervals",
        SessionMetric(SessionMetricKind.Distance, "21.3", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:08:55"),
            SessionMetric(SessionMetricKind.AvgSpeed, "18.5", "km/h"),
            SessionMetric(SessionMetricKind.MaxHr, "181", "bpm"),
        ),
    ),
    Snowshoe(
        "snowshoe",
        "snow_shoe_ws",
        "Snowshoe walk",
        SessionMetric(SessionMetricKind.Distance, "7.9", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "2:28:40"),
            SessionMetric(SessionMetricKind.ElevGain, "410", "m"),
            SessionMetric(SessionMetricKind.Calories, "820", "kcal"),
        ),
    ),
    IceSkate(
        "ice_skate",
        "skating_ws",
        "Lake skate",
        SessionMetric(SessionMetricKind.Distance, "12.4", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "52:30"),
            SessionMetric(SessionMetricKind.AvgSpeed, "14.2", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "128", "bpm"),
        ),
    ),
    Foil(
        "foil",
        "e_foil",
        "Foil glide",
        SessionMetric(SessionMetricKind.Distance, "16.3", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "58:40"),
            SessionMetric(SessionMetricKind.MaxSpeed, "29.6", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "118", "bpm"),
        ),
    ),
    Skateboard(
        "skate",
        "skate_boarding",
        "Promenade cruise",
        SessionMetric(SessionMetricKind.Distance, "9.4", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "41:15"),
            SessionMetric(SessionMetricKind.MaxSpeed, "24.8", "km/h"),
            SessionMetric(SessionMetricKind.Calories, "305", "kcal"),
        ),
    ),
    InlineSkate(
        "inline",
        "inline_skating",
        "Sunset skate",
        SessionMetric(SessionMetricKind.Distance, "21.7", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "1:02:30"),
            SessionMetric(SessionMetricKind.AvgSpeed, "20.8", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "141", "bpm"),
        ),
    ),
    Scooter(
        "scooter",
        "scooter",
        "Scooter ride",
        SessionMetric(SessionMetricKind.Distance, "6.2", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "28:10"),
            SessionMetric(SessionMetricKind.AvgSpeed, "13.2", "km/h"),
            SessionMetric(SessionMetricKind.Calories, "190", "kcal"),
        ),
    ),
    Tennis(
        "tennis",
        "tennis",
        "Doubles evening",
        SessionMetric(SessionMetricKind.Duration, "1:28:40"),
        listOf(
            SessionMetric(SessionMetricKind.AvgHr, "128", "bpm"),
            SessionMetric(SessionMetricKind.MaxHr, "171", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "702", "kcal"),
        ),
    ),
    Padel(
        "padel",
        "padel",
        "Padel with friends",
        SessionMetric(SessionMetricKind.Duration, "1:30:00"),
        listOf(
            SessionMetric(SessionMetricKind.AvgHr, "134", "bpm"),
            SessionMetric(SessionMetricKind.MaxHr, "176", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "760", "kcal"),
        ),
    ),
    Pickleball(
        "pickleball",
        "pickleball",
        "Pickleball drills",
        SessionMetric(SessionMetricKind.Duration, "58:20"),
        listOf(
            SessionMetric(SessionMetricKind.AvgHr, "118", "bpm"),
            SessionMetric(SessionMetricKind.MaxHr, "152", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "410", "kcal"),
        ),
    ),
    Badminton(
        "badminton",
        "badminton",
        "Badminton club",
        SessionMetric(SessionMetricKind.Duration, "1:12:10"),
        listOf(
            SessionMetric(SessionMetricKind.AvgHr, "141", "bpm"),
            SessionMetric(SessionMetricKind.MaxHr, "183", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "655", "kcal"),
        ),
    ),
    TableTennis(
        "table_tennis",
        "table_tennis",
        "Table tennis",
        SessionMetric(SessionMetricKind.Duration, "45:30"),
        listOf(
            SessionMetric(SessionMetricKind.AvgHr, "109", "bpm"),
            SessionMetric(SessionMetricKind.MaxHr, "146", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "260", "kcal"),
        ),
    ),
    Squash(
        "squash",
        "squash",
        "Squash match",
        SessionMetric(SessionMetricKind.Duration, "48:15"),
        listOf(
            SessionMetric(SessionMetricKind.AvgHr, "156", "bpm"),
            SessionMetric(SessionMetricKind.MaxHr, "188", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "590", "kcal"),
        ),
    ),
    Track(
        "track",
        "track_running",
        "Track 8 x 400",
        SessionMetric(SessionMetricKind.Distance, "6.40", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "28:44"),
            SessionMetric(SessionMetricKind.AvgPace, "4:29", "/km"),
            SessionMetric(SessionMetricKind.AvgHr, "163", "bpm"),
        ),
    ),
    Treadmill(
        "treadmill",
        "treadmill_running",
        "Treadmill tempo",
        SessionMetric(SessionMetricKind.Distance, "8.00", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "40:00"),
            SessionMetric(SessionMetricKind.AvgPace, "5:00", "/km"),
            SessionMetric(SessionMetricKind.AvgHr, "155", "bpm"),
        ),
    ),
    Mtb(
        "mtb",
        "mountain_biking",
        "Enduro loop",
        SessionMetric(SessionMetricKind.Distance, "24.8", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "2:12:30"),
            SessionMetric(SessionMetricKind.ElevGain, "910", "m"),
            SessionMetric(SessionMetricKind.AvgHr, "149", "bpm"),
        ),
    ),
    Gravel(
        "gravel",
        "gravel_cycling",
        "Gravel loop",
        SessionMetric(SessionMetricKind.Distance, "71.5", "km"),
        listOf(
            SessionMetric(SessionMetricKind.Duration, "3:05:10"),
            SessionMetric(SessionMetricKind.AvgSpeed, "23.2", "km/h"),
            SessionMetric(SessionMetricKind.ElevGain, "780", "m"),
        ),
    ),
    IndoorBike(
        "indoor_bike",
        "indoor_cycling",
        "Zone 2 ride",
        SessionMetric(SessionMetricKind.Duration, "1:00:00"),
        listOf(
            SessionMetric(SessionMetricKind.AvgSpeed, "31.4", "km/h"),
            SessionMetric(SessionMetricKind.AvgHr, "132", "bpm"),
            SessionMetric(SessionMetricKind.Calories, "640", "kcal"),
        ),
    ),
}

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
    val look = case.style.look(case.darkTheme, timeOfDay)
    val points = content.tracks.flatten()
    val palette = SharePalette.of(look)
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
        sceneTint = shareSceneTint(look),
        // No position in the synthetic data: without a chosen scene the automatic setting is the default one, except for
        // the snow sports, which are always snowy (docs/ux-art.md §8).
        sceneSetting = effectiveSceneSetting(
            case.scene ?: SceneClassifier.classify(
                null,
                null,
                null,
                null,
                SportMotif.fromTypeKey(sport.typeKey),
            ),
            case.surfMode,
        ),
        showBrand = case.showBrand,
        showName = case.showName,
    )
}

/** Every motif with a scene has a preview sport (checked by ShareScenePlacementTest). */
val PREVIEW_MOTIFS: Set<SportMotif?>
    get() = PreviewSport.entries.map { SportMotif.fromTypeKey(it.typeKey) }.toSet()
