// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.placeSetting
import io.github.saltboard.core.ui.art.sceneChanges
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/*
 * Pure logic of the share image (docs/ux-activity-extras.md 3): formats, styles, the privacy
 * trimming of the track, the map camera and projection, and the file name. No Android dependencies:
 * unit-tested on the JVM.
 */

/**
 * Where the cards of an image stand, in px: [sidePx] from the left and right edge, [topPx] below
 * the safe zone at the top, and [gapPx] between one and the next.
 */
data class ShareFrame(val sidePx: Int, val topPx: Int, val gapPx: Int)

/** Image format. Sizes in px; the story's safe zones are where Instagram draws its own UI (3.2). */
enum class ShareFormat(
    val widthPx: Int,
    val heightPx: Int,
    val safeTopPx: Int,
    val safeBottomPx: Int,
    val frame: ShareFrame,
) {
    Story(1080, 1920, 270, 384, ShareFrame(sidePx = 66, topPx = 40, gapPx = 30)),
    Post(1080, 1350, 0, 0, ShareFrame(sidePx = 48, topPx = 48, gapPx = 26)),
    ;

    /** The width of the text panel and of the map card, whose snapshot is taken at this size. */
    val cardWidthPx: Int get() = widthPx - 2 * frame.sidePx
}

/**
 * The styles to choose from, in the order of their chips: [TimeOfDay] follows the sun of the
 * activity and [MatchTheme] the phone's theme; the others are always the same ([light]).
 */
enum class ShareStyle {
    TimeOfDay,
    Day,
    Sunset,
    Night,
    MatchTheme,
    ;

    /** The light of an image in this style, for the phone's theme and the light of the activity. */
    fun light(darkTheme: Boolean, timeOfDay: SceneLight): SceneLight = when (this) {
        TimeOfDay -> timeOfDay
        Day -> SceneLight.HighSun
        Sunset -> SceneLight.LowSun
        Night -> SceneLight.Moon
        MatchTheme -> if (darkTheme) SceneLight.Moon else SceneLight.LowSun
    }
}

/** What the map card shows: a basemap snapshot, the route on the backdrop, or nothing. */
enum class ShareMapMode { Map, RouteOnly, None }

/** The choices on the Share screen, remembered per sport (3.1 step 4). */
data class ShareOptions(
    val format: ShareFormat = ShareFormat.Story,
    val style: ShareStyle = ShareStyle.TimeOfDay,
    val mapMode: ShareMapMode = ShareMapMode.Map,
    val hideEnds: Boolean = true,
    val showPlace: Boolean = false,
    /** The activity's own name instead of its sport; Garmin's names often hold the place. */
    val showName: Boolean = false,
) {
    /** Compact text form for the preferences store: `Story|TimeOfDay|Map|1|0|0`. */
    fun encode(): String = listOf(
        format.name,
        style.name,
        mapMode.name,
        if (hideEnds) "1" else "0",
        if (showPlace) "1" else "0",
        if (showName) "1" else "0",
    )
        .joinToString("|")

    companion object {
        /**
         * The style saved as [name]; "Lagoon", which a phone may still have saved, reads as Day.
         */
        private fun styleOf(name: String): ShareStyle? =
            if (name == "Lagoon") ShareStyle.Day else ShareStyle.entries.find { it.name == name }

        /** Parses [encode]'s text; unknown or broken parts fall back to the defaults. */
        fun decode(text: String?): ShareOptions {
            val parts = text?.split("|") ?: return ShareOptions()
            val d = ShareOptions()
            return ShareOptions(
                format =
                    ShareFormat.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: d.format,
                style = parts.getOrNull(1)?.let(::styleOf) ?: d.style,
                mapMode =
                    ShareMapMode.entries.firstOrNull { it.name == parts.getOrNull(2) } ?: d.mapMode,
                hideEnds = parts.getOrNull(3)?.let { it == "1" } ?: d.hideEnds,
                showPlace = parts.getOrNull(4)?.let { it == "1" } ?: d.showPlace,
                showName = parts.getOrNull(5)?.let { it == "1" } ?: d.showName,
            )
        }
    }
}

/**
 * Where the Share screen's choices are remembered and what "Hide start and end" starts as
 * (docs/ux-activity-extras.md 3.1): per sport, keyed by the same motif as the share art.
 */
object ShareOptionsPolicy {
    /**
     * Boat-towed water sports start in the water, away from home: trimming the first and last
     * 200 m hides nothing there, so the switch starts off.
     */
    private val TOWED = setOf(SportMotif.Wakesurf, SportMotif.Wakeboard, SportMotif.Waterski)

    /** The store key of [typeKey]: its motif name, else Garmin's type key ("other" when blank). */
    fun storeKey(typeKey: String?): String =
        SportMotif.fromTypeKey(typeKey)?.name ?: typeKey?.lowercase()?.ifBlank { null } ?: "other"

    /** Whether [typeKey] is a towed water sport (wakesurf, wakeboard, water ski, tubing). */
    fun startsInWater(typeKey: String?): Boolean {
        val k = typeKey.orEmpty().lowercase()
        return SportMotif.fromTypeKey(typeKey) in TOWED || "tubing" in k || "towed" in k
    }

    /** "Hide start and end" when nothing is saved: off for towed water sports, on otherwise. */
    fun defaultHideEnds(typeKey: String?): Boolean = !startsInWater(typeKey)

    /**
     * The options a share of [typeKey] opens with: the sport's [saved] choices, else the defaults
     * with the sport's default trim.
     */
    fun initial(typeKey: String?, saved: String?): ShareOptions = when {
        saved != null -> ShareOptions.decode(saved)
        else -> ShareOptions(hideEnds = defaultHideEnds(typeKey))
    }
}

/**
 * The sport scene of the share image's backdrop (docs/ux-activity-extras.md 3.2), so not every
 * image looks the same: the activity's own [SportMotif] scene (wakesurf boat wake, kite, pool
 * lanes, run road, hike hills, …). Null with "Surf art" off or for a sport without a scene: the
 * generic surf backdrop is drawn instead.
 */
fun shareScene(typeKey: String?, surfArt: Boolean): SportMotif? =
    if (surfArt) SportMotif.fromTypeKey(typeKey) else null

/**
 * Whether the Share screen offers the "Surf mode" switch (docs/ux-art.md §4): only when a
 * sport scene is drawn and the activity's [auto] setting gives it a non-tropical look, so the
 * switch would change the image. Shown in both states, so it can be turned off again. A [place]
 * that the person chose is the same in both, so the switch is there with the automatic one only.
 */
fun showSurfModeSwitch(scene: SportMotif?, auto: SceneSetting, place: ScenePlace?): Boolean =
    scene != null && sceneChanges(scene, auto) && placeSetting(scene, auto, place) == null

/** Whether the image shows a map or route card (the same rule as `ShareCard`). */
fun shareMapShown(mapMode: ShareMapMode, hasMapImage: Boolean, hasRoute: Boolean): Boolean =
    (mapMode == ShareMapMode.Map && hasMapImage) || (mapMode != ShareMapMode.None && hasRoute)

/** A point as (latitude, longitude) in degrees. */
typealias LatLon = Pair<Double, Double>

/** Distance in meters between two points (haversine, mean Earth radius). */
fun haversineMeters(a: LatLon, b: LatLon): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(b.first - a.first)
    val dLon = Math.toRadians(b.second - a.second)
    val h =
        sin(dLat / 2).pow(2) +
            cos(Math.toRadians(a.first)) * cos(Math.toRadians(b.first)) * sin(dLon / 2).pow(2)
    return 2 * r * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

/** Meters cut from each end with "Hide start and end" (3.3). */
const val TRIM_METERS = 200.0

/** Under this track length, 10% is cut from each end instead. */
const val TRIM_SHORT_TRACK_METERS = 1000.0
const val TRIM_SHORT_FRACTION = 0.10

/** Meters cut from each end of a track of [total] meters. */
private fun trimmedMeters(total: Double): Double =
    if (total < TRIM_SHORT_TRACK_METERS) total * TRIM_SHORT_FRACTION else TRIM_METERS

/**
 * What of the tracks the image may show: the [routes], one for an activity and one per part for
 * joined sessions, empty for a part without GPS, and the [runMarkers], indexes into
 * [ShareContent.runStarts].
 */
data class ShownTracks(val routes: List<List<LatLon>>, val runMarkers: List<Int>)

/**
 * The tracks of [content], with [hideEnds] cut at both ends of every joined session, so also at the
 * breaks, and without the markers near those ends.
 */
fun shownTracks(content: ShareContent, hideEnds: Boolean) = ShownTracks(
    routes = content.tracks.map { trimTrack(it, hideEnds) },
    runMarkers = markersOutsideTrim(
        content.runStarts,
        content.tracks.singleOrNull().orEmpty(),
        hideEnds,
    ),
)

/**
 * The track with its ends cut off, measured along the track: 200 m from each end, or 10% of the
 * length for tracks shorter than 1 km (3.3). The cut points are interpolated, so the result starts
 * exactly that far in. Empty when fewer than 2 points remain.
 */
fun trimTrack(points: List<LatLon>, enabled: Boolean = true): List<LatLon> {
    if (!enabled || points.size < 2) return points
    val cumulative = DoubleArray(points.size)
    for (i in 1 until points.size) {
        cumulative[i] =
            cumulative[i - 1] + haversineMeters(points[i - 1], points[i])
    }
    val total = cumulative.last()
    if (total <= 0.0) return emptyList()
    val cut = trimmedMeters(total)
    val from = cut
    val to = total - cut
    if (to <= from) return emptyList()
    fun pointAt(d: Double): LatLon {
        var i = cumulative.indexOfFirst { it >= d }.coerceAtLeast(1)
        if (i >= points.size) i = points.lastIndex
        val d0 = cumulative[i - 1]
        val d1 = cumulative[i]
        val f = if (d1 > d0) (d - d0) / (d1 - d0) else 0.0
        val (a, b) = points[i - 1] to points[i]
        return (a.first + (b.first - a.first) * f) to (a.second + (b.second - a.second) * f)
    }
    val inner = points.indices.filter {
        cumulative[it] > from && cumulative[it] < to
    }.map { points[it] }
    val out = listOf(pointAt(from)) + inner + pointAt(to)
    return if (out.size >= 2) out else emptyList()
}

/**
 * Markers that may be drawn on a trimmed route (wakesurf run numbers): only those farther than the
 * trim distance (straight line) from both original ends, so no marker gives away where the track
 * started or ended.
 */
fun markersOutsideTrim(markers: List<LatLon>, track: List<LatLon>, enabled: Boolean): List<Int> {
    if (track.size < 2) return emptyList()
    if (!enabled) return markers.indices.toList()
    var total = 0.0
    for (i in 1 until track.size) total += haversineMeters(track[i - 1], track[i])
    val cut = trimmedMeters(total)
    return markers.indices.filter { i ->
        haversineMeters(markers[i], track.first()) > cut &&
            haversineMeters(markers[i], track.last()) > cut
    }
}

/**
 * Web Mercator camera that fits a track into a box (MapLibre: 512 px tiles). [zoom] and the camera
 * centre ([centerX], [centerY] in 0..1 world units); [project] maps a point to pixels of a
 * [widthPx] x [heightPx] image. The same projection draws the route on the map snapshot and on the
 * plain backdrop, so both line up.
 */
data class MapCamera(
    val zoom: Double,
    val centerX: Double,
    val centerY: Double,
    val widthPx: Int,
    val heightPx: Int,
    val pixelRatio: Double,
) {
    private val worldPx: Double get() = TILE_SIZE * 2.0.pow(zoom) * pixelRatio

    fun project(p: LatLon): Pair<Float, Float> {
        val x = (mercatorX(p.second) - centerX) * worldPx + widthPx / 2.0
        val y = (mercatorY(p.first) - centerY) * worldPx + heightPx / 2.0
        return x.toFloat() to y.toFloat()
    }

    /** Latitude and longitude of the camera centre (for MapLibre's `CameraPosition`). */
    val center: LatLon get() = inverseMercatorY(centerY) to (centerX * 360.0 - 180.0)

    companion object {
        const val TILE_SIZE = 512.0
        const val MAX_ZOOM = 16.0

        fun mercatorX(lon: Double): Double = (lon + 180.0) / 360.0

        fun mercatorY(lat: Double): Double {
            val phi = Math.toRadians(lat.coerceIn(-85.0, 85.0))
            return (1.0 - ln(tan(phi) + 1.0 / cos(phi)) / PI) / 2.0
        }

        fun inverseMercatorY(y: Double): Double =
            Math.toDegrees(atan(kotlin.math.sinh(PI * (1 - 2 * y))))

        /**
         * Fits [points] into the top [visibleHeightPx] of a [widthPx] x [heightPx] image with
         * [padding] (fraction of each side, at least [minPaddingPx]) left free; rows below the
         * visible part hold the credit or are cropped away later (the map's own attribution). The
         * columns of [hiddenLeftPx] at the left stay free too. Null without at least 2 points.
         */
        fun fit(
            points: List<LatLon>,
            widthPx: Int,
            heightPx: Int,
            visibleHeightPx: Int = heightPx,
            hiddenLeftPx: Int = 0,
            pixelRatio: Double = 1.0,
            padding: Double = 0.14,
            minPaddingPx: Int = 0,
        ): MapCamera? {
            if (points.size < 2) return null
            val xs = points.map { mercatorX(it.second) }
            val ys = points.map { mercatorY(it.first) }
            val dx = max(xs.max() - xs.min(), 1e-9)
            val dy = max(ys.max() - ys.min(), 1e-9)
            fun usable(side: Int) =
                (side - 2 * max(side * padding, minPaddingPx.toDouble())).coerceAtLeast(1.0) /
                    pixelRatio
            val usableW = usable(widthPx - hiddenLeftPx)
            val usableH = usable(visibleHeightPx)
            val zoom = min(
                log2(usableW / (dx * TILE_SIZE)),
                log2(usableH / (dy * TILE_SIZE)),
            ).coerceIn(1.0, MAX_ZOOM)
            val worldPx = TILE_SIZE * 2.0.pow(zoom) * pixelRatio
            val cx = (xs.max() + xs.min()) / 2 - hiddenLeftPx / 2.0 / worldPx
            // Put the track's centre in the middle of the visible part, not of the whole image.
            val cy = (ys.max() + ys.min()) / 2 + (heightPx - visibleHeightPx) / 2.0 / worldPx
            return MapCamera(zoom, cx, cy, widthPx, heightPx, pixelRatio)
        }
    }
}

/**
 * `saltboard-<sport>-<yyyy-mm-dd>.png`: the sport type in kebab case and the date only, never a
 * place (3.3).
 */
fun shareFileName(typeKey: String?, date: LocalDate?): String {
    val sport = typeKey.orEmpty().lowercase()
        .replace(Regex("_v\\d+$"), "")
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifEmpty { "activity" }
    val day = date?.format(DateTimeFormatter.ISO_LOCAL_DATE)
    return listOfNotNull("saltboard", sport, day).joinToString("-") + ".png"
}
