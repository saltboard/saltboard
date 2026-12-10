// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.vibe.SceneClassifier
import io.github.saltboard.core.ui.vibe.SportMotif
import io.github.saltboard.core.ui.vibe.effectiveSceneSetting
import java.io.File
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real share image ([ShareCard], the composable the app captures into the PNG) for
 * every sport with a scene × Story / Post × with / without a map, Sunset style, plus one Night
 * row, with synthetic but realistic data (docs/ux-activity-extras.md 3.6). Run on request only
 * (`gradle :app:testDebugUnitTest --tests '*SharePreviewRenderTest*' -PsharePreviews`, the
 * "Share previews" workflow); the PNGs land in `app/build/share-previews/` and
 * `design/share-previews/make_sheets.py` turns them into contact sheets. Also logs the measured
 * panel and pill rows, which the composition tests use (ShareSceneCompositionTest).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w1080dp-h1920dp-mdpi",
    application = android.app.Application::class,
)
class SharePreviewRenderTest(private val case: PreviewCase) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** One image: [sport] in [format], with or without the map card, in [style]. */
    data class PreviewCase(
        val sport: PreviewSport,
        val format: ShareFormat,
        val map: Boolean,
        val style: ShareStyle,
        /** Surf mode on: the tropical scene (the snow sports' twist) whatever the auto setting. */
        val surfMode: Boolean = false,
    ) {
        val fileName: String
            get() = "%s-%s-%s-%s.png".format(
                if (surfMode) "surfmode" else style.name.lowercase(),
                format.name.lowercase(),
                if (map) "map" else "nomap",
                sport.key,
            )

        override fun toString(): String = fileName
    }

    @Test
    fun render() {
        val out = System.getProperty("sharePreviews.out")
        assumeTrue("run with -PsharePreviews", out != null)
        val model = previewModel(case)
        compose.setContent { ShareCard(model, Modifier.testTag(TAG)) }
        compose.waitForIdle()
        val image = compose.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
        val dir = File(out!!).apply { mkdirs() }
        File(dir, case.fileName).outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        // The measured rows of the panel and the pill (px), for the composition thresholds.
        val card = compose.onNodeWithTag(TAG).fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag(SHARE_PANEL_TAG).fetchSemanticsNode().boundsInRoot
        val pill = compose.onNodeWithTag(SHARE_PILL_TAG).fetchSemanticsNode().boundsInRoot
        File(dir, "layout.csv").appendText(
            "%s,%.0f,%.0f,%.0f,%.0f,%.0f\n".format(
                case.fileName,
                panel.top - card.top,
                panel.bottom - card.top,
                pill.left - card.left,
                pill.right - card.left,
                pill.bottom - card.top,
            ),
        )
    }

    companion object {
        private const val TAG = "share-card"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> {
            val sunset = PreviewSport.entries.flatMap { sport ->
                ShareFormat.entries.flatMap { format ->
                    listOf(true, false).map { map ->
                        PreviewCase(sport, format, map, ShareStyle.Sunset)
                    }
                }
            }
            val night = PreviewSport.entries.map {
                PreviewCase(it, ShareFormat.Post, map = false, ShareStyle.Night)
            }
            // Surf mode only changes the scenes of the sports that are not tropical by default.
            val surfMode = PreviewSport.entries
                .filter { SportMotif.fromTypeKey(it.typeKey)?.isWinter == true }
                .map {
                    PreviewCase(
                        it,
                        ShareFormat.Post,
                        map = false,
                        ShareStyle.Sunset,
                        surfMode = true,
                    )
                }
            return (sunset + night + surfMode).map { arrayOf<Any>(it) }
        }
    }
}

/** A sport with a scene and its synthetic activity. */
enum class PreviewSport(
    val key: String,
    val typeKey: String,
    val title: String,
    val hero: ShareMetric,
    val metrics: List<ShareMetric>,
) {
    Wakesurf(
        "wakesurf",
        "wakesurfing",
        "Evening wakesurf",
        ShareMetric(ShareMetricKind.Waves, "14", count = 14),
        listOf(
            ShareMetric(ShareMetricKind.LongestWave, "2:41"),
            ShareMetric(ShareMetricKind.OnTheWater, "1:12:40"),
            ShareMetric(ShareMetricKind.MaxSpeed, "19.8", "km/h"),
        ),
    ),
    Wakeboard(
        "wakeboard",
        "wakeboarding",
        "Lake laps",
        ShareMetric(ShareMetricKind.Duration, "48:10"),
        listOf(
            ShareMetric(ShareMetricKind.MaxSpeed, "36.2", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "138", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "412", "kcal"),
        ),
    ),
    Surf(
        "surf",
        "surfing_v2",
        "Dawn patrol",
        ShareMetric(ShareMetricKind.Waves, "11", count = 11),
        listOf(
            ShareMetric(ShareMetricKind.LongestWave, "0:24"),
            ShareMetric(ShareMetricKind.OnTheWater, "1:48:05"),
            ShareMetric(ShareMetricKind.MaxSpeed, "27.4", "km/h"),
        ),
    ),
    Kite(
        "kitesurf",
        "kiteboarding_v2",
        "Kite session",
        ShareMetric(ShareMetricKind.Distance, "34.6", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:31:20"),
            ShareMetric(ShareMetricKind.MaxSpeed, "41.3", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "129", "bpm"),
        ),
    ),
    Windsurf(
        "windsurf",
        "windsurfing_v2",
        "Windsurf",
        ShareMetric(ShareMetricKind.Distance, "28.9", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:20:45"),
            ShareMetric(ShareMetricKind.MaxSpeed, "44.1", "km/h"),
            ShareMetric(ShareMetricKind.Calories, "688", "kcal"),
        ),
    ),
    Wingfoil(
        "wingfoil",
        "wing_foil",
        "Wing foil",
        ShareMetric(ShareMetricKind.Distance, "18.2", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:05:10"),
            ShareMetric(ShareMetricKind.MaxSpeed, "32.0", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "124", "bpm"),
        ),
    ),
    Sup(
        "sup",
        "stand_up_paddleboarding",
        "SUP tour",
        ShareMetric(ShareMetricKind.Distance, "7.84", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:22:30"),
            ShareMetric(ShareMetricKind.AvgSpeed, "5.7", "km/h"),
            ShareMetric(ShareMetricKind.Calories, "455", "kcal"),
        ),
    ),
    Waterski(
        "waterski",
        "waterskiing",
        "Slalom ski",
        ShareMetric(ShareMetricKind.Duration, "32:15"),
        listOf(
            ShareMetric(ShareMetricKind.MaxSpeed, "52.6", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "142", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "301", "kcal"),
        ),
    ),
    Pool(
        "pool",
        "lap_swimming",
        "Pool swim",
        ShareMetric(ShareMetricKind.Distance, "2,000", "m"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "41:20"),
            ShareMetric(ShareMetricKind.Pace100, "2:04", "/100 m"),
            ShareMetric(ShareMetricKind.Intervals, "8"),
        ),
    ),
    OpenWater(
        "open_water",
        "open_water_swimming",
        "Open-water swim",
        ShareMetric(ShareMetricKind.Distance, "1.92", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "38:55"),
            ShareMetric(ShareMetricKind.Pace100, "2:01", "/100 m"),
            ShareMetric(ShareMetricKind.AvgHr, "137", "bpm"),
        ),
    ),
    Run(
        "run",
        "running",
        "Morning run",
        ShareMetric(ShareMetricKind.Distance, "10.24", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "52:18"),
            ShareMetric(ShareMetricKind.AvgPace, "5:06", "/km"),
            ShareMetric(ShareMetricKind.AvgHr, "152", "bpm"),
        ),
    ),
    Trail(
        "trail",
        "trail_running",
        "Ridge trail",
        ShareMetric(ShareMetricKind.Distance, "14.6", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:38:02"),
            ShareMetric(ShareMetricKind.ElevGain, "612", "m"),
            ShareMetric(ShareMetricKind.AvgHr, "148", "bpm"),
        ),
    ),
    Walk(
        "walk",
        "walking",
        "Beach walk",
        ShareMetric(ShareMetricKind.Distance, "5.31", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:02:14"),
            ShareMetric(ShareMetricKind.AvgPace, "11:43", "/km"),
            ShareMetric(ShareMetricKind.Calories, "289", "kcal"),
        ),
    ),
    Hike(
        "hike",
        "hiking",
        "Summit hike",
        ShareMetric(ShareMetricKind.Distance, "12.9", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "4:12:30"),
            ShareMetric(ShareMetricKind.ElevGain, "1,045", "m"),
            ShareMetric(ShareMetricKind.Calories, "1,210", "kcal"),
        ),
    ),
    Bike(
        "bike",
        "road_biking",
        "Coast ride",
        ShareMetric(ShareMetricKind.Distance, "62.4", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "2:05:40"),
            ShareMetric(ShareMetricKind.AvgSpeed, "29.8", "km/h"),
            ShareMetric(ShareMetricKind.ElevGain, "540", "m"),
        ),
    ),
    Strength(
        "strength",
        "strength_training",
        "Strength",
        ShareMetric(ShareMetricKind.Duration, "55:00"),
        listOf(
            ShareMetric(ShareMetricKind.AvgHr, "112", "bpm"),
            ShareMetric(ShareMetricKind.MaxHr, "158", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "356", "kcal"),
        ),
    ),
    Cardio(
        "cardio",
        "indoor_cardio",
        "Indoor cardio",
        ShareMetric(ShareMetricKind.Duration, "40:00"),
        listOf(
            ShareMetric(ShareMetricKind.AvgHr, "139", "bpm"),
            ShareMetric(ShareMetricKind.MaxHr, "171", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "420", "kcal"),
        ),
    ),
    AlpineSki(
        "alpine_ski",
        "resort_skiing",
        "Powder morning",
        ShareMetric(ShareMetricKind.Distance, "38.4", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "4:05:20"),
            ShareMetric(ShareMetricKind.MaxSpeed, "71.2", "km/h"),
            ShareMetric(ShareMetricKind.Calories, "1,140", "kcal"),
        ),
    ),
    Snowboard(
        "snowboard",
        "resort_snowboarding",
        "Park laps",
        ShareMetric(ShareMetricKind.Distance, "26.7", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "3:12:45"),
            ShareMetric(ShareMetricKind.MaxSpeed, "58.9", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "121", "bpm"),
        ),
    ),
    SkiTouring(
        "ski_touring",
        "backcountry_skiing",
        "Skin to the col",
        ShareMetric(ShareMetricKind.ElevGain, "1,280", "m"),
        listOf(
            ShareMetric(ShareMetricKind.Distance, "14.2", "km"),
            ShareMetric(ShareMetricKind.Duration, "5:21:10"),
            ShareMetric(ShareMetricKind.AvgHr, "138", "bpm"),
        ),
    ),
    XcClassic(
        "xc_ski",
        "cross_country_skiing_ws",
        "Classic loop",
        ShareMetric(ShareMetricKind.Distance, "18.6", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:34:20"),
            ShareMetric(ShareMetricKind.AvgSpeed, "11.8", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "146", "bpm"),
        ),
    ),
    XcSkate(
        "xc_skate",
        "skate_skiing_ws",
        "Skate intervals",
        ShareMetric(ShareMetricKind.Distance, "21.3", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:08:55"),
            ShareMetric(ShareMetricKind.AvgSpeed, "18.5", "km/h"),
            ShareMetric(ShareMetricKind.MaxHr, "181", "bpm"),
        ),
    ),
    Snowshoe(
        "snowshoe",
        "snow_shoe_ws",
        "Snowshoe walk",
        ShareMetric(ShareMetricKind.Distance, "7.9", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "2:28:40"),
            ShareMetric(ShareMetricKind.ElevGain, "410", "m"),
            ShareMetric(ShareMetricKind.Calories, "820", "kcal"),
        ),
    ),
    IceSkate(
        "ice_skate",
        "skating_ws",
        "Lake skate",
        ShareMetric(ShareMetricKind.Distance, "12.4", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "52:30"),
            ShareMetric(ShareMetricKind.AvgSpeed, "14.2", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "128", "bpm"),
        ),
    ),
    Foil(
        "foil",
        "e_foil",
        "Foil glide",
        ShareMetric(ShareMetricKind.Distance, "16.3", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "58:40"),
            ShareMetric(ShareMetricKind.MaxSpeed, "29.6", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "118", "bpm"),
        ),
    ),
    Skateboard(
        "skate",
        "skate_boarding",
        "Promenade cruise",
        ShareMetric(ShareMetricKind.Distance, "9.4", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "41:15"),
            ShareMetric(ShareMetricKind.MaxSpeed, "24.8", "km/h"),
            ShareMetric(ShareMetricKind.Calories, "305", "kcal"),
        ),
    ),
    InlineSkate(
        "inline",
        "inline_skating",
        "Sunset skate",
        ShareMetric(ShareMetricKind.Distance, "21.7", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "1:02:30"),
            ShareMetric(ShareMetricKind.AvgSpeed, "20.8", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "141", "bpm"),
        ),
    ),
    Scooter(
        "scooter",
        "scooter",
        "Scooter ride",
        ShareMetric(ShareMetricKind.Distance, "6.2", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "28:10"),
            ShareMetric(ShareMetricKind.AvgSpeed, "13.2", "km/h"),
            ShareMetric(ShareMetricKind.Calories, "190", "kcal"),
        ),
    ),
    Tennis(
        "tennis",
        "tennis",
        "Doubles evening",
        ShareMetric(ShareMetricKind.Duration, "1:28:40"),
        listOf(
            ShareMetric(ShareMetricKind.AvgHr, "128", "bpm"),
            ShareMetric(ShareMetricKind.MaxHr, "171", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "702", "kcal"),
        ),
    ),
    Padel(
        "padel",
        "padel",
        "Padel with friends",
        ShareMetric(ShareMetricKind.Duration, "1:30:00"),
        listOf(
            ShareMetric(ShareMetricKind.AvgHr, "134", "bpm"),
            ShareMetric(ShareMetricKind.MaxHr, "176", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "760", "kcal"),
        ),
    ),
    Pickleball(
        "pickleball",
        "pickleball",
        "Pickleball drills",
        ShareMetric(ShareMetricKind.Duration, "58:20"),
        listOf(
            ShareMetric(ShareMetricKind.AvgHr, "118", "bpm"),
            ShareMetric(ShareMetricKind.MaxHr, "152", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "410", "kcal"),
        ),
    ),
    Badminton(
        "badminton",
        "badminton",
        "Badminton club",
        ShareMetric(ShareMetricKind.Duration, "1:12:10"),
        listOf(
            ShareMetric(ShareMetricKind.AvgHr, "141", "bpm"),
            ShareMetric(ShareMetricKind.MaxHr, "183", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "655", "kcal"),
        ),
    ),
    TableTennis(
        "table_tennis",
        "table_tennis",
        "Table tennis",
        ShareMetric(ShareMetricKind.Duration, "45:30"),
        listOf(
            ShareMetric(ShareMetricKind.AvgHr, "109", "bpm"),
            ShareMetric(ShareMetricKind.MaxHr, "146", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "260", "kcal"),
        ),
    ),
    Squash(
        "squash",
        "squash",
        "Squash match",
        ShareMetric(ShareMetricKind.Duration, "48:15"),
        listOf(
            ShareMetric(ShareMetricKind.AvgHr, "156", "bpm"),
            ShareMetric(ShareMetricKind.MaxHr, "188", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "590", "kcal"),
        ),
    ),
    Track(
        "track",
        "track_running",
        "Track 8 x 400",
        ShareMetric(ShareMetricKind.Distance, "6.40", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "28:44"),
            ShareMetric(ShareMetricKind.AvgPace, "4:29", "/km"),
            ShareMetric(ShareMetricKind.AvgHr, "163", "bpm"),
        ),
    ),
    Treadmill(
        "treadmill",
        "treadmill_running",
        "Treadmill tempo",
        ShareMetric(ShareMetricKind.Distance, "8.00", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "40:00"),
            ShareMetric(ShareMetricKind.AvgPace, "5:00", "/km"),
            ShareMetric(ShareMetricKind.AvgHr, "155", "bpm"),
        ),
    ),
    Mtb(
        "mtb",
        "mountain_biking",
        "Enduro loop",
        ShareMetric(ShareMetricKind.Distance, "24.8", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "2:12:30"),
            ShareMetric(ShareMetricKind.ElevGain, "910", "m"),
            ShareMetric(ShareMetricKind.AvgHr, "149", "bpm"),
        ),
    ),
    Gravel(
        "gravel",
        "gravel_cycling",
        "Gravel loop",
        ShareMetric(ShareMetricKind.Distance, "71.5", "km"),
        listOf(
            ShareMetric(ShareMetricKind.Duration, "3:05:10"),
            ShareMetric(ShareMetricKind.AvgSpeed, "23.2", "km/h"),
            ShareMetric(ShareMetricKind.ElevGain, "780", "m"),
        ),
    ),
    IndoorBike(
        "indoor_bike",
        "indoor_cycling",
        "Zone 2 ride",
        ShareMetric(ShareMetricKind.Duration, "1:00:00"),
        listOf(
            ShareMetric(ShareMetricKind.AvgSpeed, "31.4", "km/h"),
            ShareMetric(ShareMetricKind.AvgHr, "132", "bpm"),
            ShareMetric(ShareMetricKind.Calories, "640", "kcal"),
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

/** The [ShareCardModel] of a preview case, as the Share screen would build it. */
fun previewModel(case: SharePreviewRenderTest.PreviewCase): ShareCardModel {
    val sport = case.sport
    val story = case.format == ShareFormat.Story
    val track = syntheticTrack()
    val content = ShareContent(
        title = sport.title,
        typeKey = sport.typeKey,
        sport = ShareSport.of(sport.typeKey),
        date = LocalDate.of(2026, 12, 5),
        place = "Lagoon Bay",
        hero = sport.hero,
        metrics = sport.metrics,
        track = track,
        runStarts = emptyList(),
        deviceModel = "fenix 8",
        notFromGarmin = false,
        sweatMl = 1085.0,
    )
    val palette = SharePalette.of(case.style)
    val mapImage = if (case.map) {
        val width = case.format.widthPx - 2 * (if (story) 66 else 48)
        val height = if (story) 500 else 520
        val camera = MapCamera.fit(track, width, height)!!
        ShareMapImage(syntheticMap(width, height, palette.darkMap), camera, height)
    } else {
        null
    }
    return ShareCardModel(
        content = content,
        format = case.format,
        palette = palette,
        mapMode = if (case.map) ShareMapMode.Map else ShareMapMode.None,
        route = track,
        runMarkers = emptyList(),
        mapImage = mapImage,
        showPlace = true,
        secondary = sport.metrics,
        showSweat = true,
        scene = shareScene(sport.typeKey, surfArt = true),
        sceneTint = shareSceneTint(case.style, darkTheme = false),
        // No position in the synthetic data: the automatic setting is the default one, except for
        // the snow sports, which are always snowy (docs/ux-art.md §8).
        sceneSetting = effectiveSceneSetting(
            SceneClassifier.classify(null, null, null, null, SportMotif.fromTypeKey(sport.typeKey)),
            case.surfMode,
        ),
    )
}

/** Every motif with a scene has a preview sport (checked by ShareSceneCompositionTest). */
val PREVIEW_MOTIFS: Set<SportMotif?>
    get() = PreviewSport.entries.map { SportMotif.fromTypeKey(it.typeKey) }.toSet()
