// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SceneBox
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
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
 * Pure logic of the share image (docs/ux-activity-extras.md 3): formats, styles, the privacy trimming of the
 * track, the map camera and projection, and the file name. No Android dependencies: unit-tested on the JVM.
 */

/** Image format. Sizes in px; the story's safe zones are where Instagram draws its own UI (3.2). */
enum class ShareFormat(
    val widthPx: Int,
    val heightPx: Int,
    val safeTopPx: Int,
    val safeBottomPx: Int,
) {
    Story(1080, 1920, 270, 384),
    Post(1080, 1350, 0, 0),
}

/** Look of the image; [MatchTheme] resolves to Sunset in light and Night in dark mode. */
enum class ShareStyle {
    Sunset,
    Night,
    Lagoon,
    MatchTheme,
    ;

    fun resolve(darkTheme: Boolean): ShareStyle = if (this ==
        MatchTheme
    ) {
        (if (darkTheme) Night else Sunset)
    } else {
        this
    }
}

/** What the map card shows: a basemap snapshot, the route on the backdrop, or nothing. */
enum class ShareMapMode { Map, RouteOnly, None }

/** The choices on the Share screen, remembered per sport (3.1 step 4). */
data class ShareOptions(
    val format: ShareFormat = ShareFormat.Story,
    val style: ShareStyle = ShareStyle.Sunset,
    val mapMode: ShareMapMode = ShareMapMode.Map,
    val hideEnds: Boolean = true,
    val showPlace: Boolean = false,
    /** The activity's own name instead of its sport; Garmin's names often hold the place. */
    val showName: Boolean = false,
) {
    /** Compact text form for the preferences store: `Story|Sunset|Map|1|0|0`. */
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
        /** Parses [encode]'s text; unknown or broken parts fall back to the defaults. */
        fun decode(text: String?): ShareOptions {
            val parts = text?.split("|") ?: return ShareOptions()
            val d = ShareOptions()
            return ShareOptions(
                format =
                    ShareFormat.entries.firstOrNull { it.name == parts.getOrNull(0) } ?: d.format,
                style = ShareStyle.entries.firstOrNull { it.name == parts.getOrNull(1) } ?: d.style,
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

/** Sport families with their own hero and secondary metrics (3.2 table). */
enum class ShareSport {
    WaterSport,
    Run,
    Walk,
    Hike,
    Ride,
    PoolSwim,
    OpenWater,
    Other,
    ;

    companion object {
        fun of(typeKey: String?): ShareSport {
            val k = typeKey.orEmpty().lowercase()
            return when {
                "open_water" in k -> OpenWater

                "swim" in k -> PoolSwim

                "wake" in k || "surf" in k || "kite" in k || "paddl" in k || "sail" in k ||
                    "water" in k ||
                    "foil" in k -> WaterSport

                "run" in k -> Run

                "hik" in k || "mountaineer" in k -> Hike

                "walk" in k -> Walk

                "cycl" in k || "bik" in k || "ride" in k -> Ride

                else -> Other
            }
        }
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
 * switch would change the image. Shown in both states, so it can be turned off again.
 */
fun showSurfModeSwitch(scene: SportMotif?, auto: SceneSetting): Boolean =
    scene != null && sceneChanges(scene, auto)

/**
 * How the sport scene is painted for a share [style]: the dark paints for Night (and Match theme in
 * dark mode), the light ones otherwise; Lagoon lays a teal wash ([wash], ARGB with alpha) over the
 * light paints so it keeps its brand tint.
 */
data class ShareSceneTint(val dark: Boolean, val wash: Long?)

/** The [ShareSceneTint] of [style], with Match theme resolved by [darkTheme]. */
fun shareSceneTint(style: ShareStyle, darkTheme: Boolean): ShareSceneTint =
    when (style.resolve(darkTheme)) {
        ShareStyle.Night -> ShareSceneTint(dark = true, wash = null)
        ShareStyle.Lagoon -> ShareSceneTint(dark = false, wash = LAGOON_SCENE_WASH)
        else -> ShareSceneTint(dark = false, wash = null)
    }

/** Lagoon's wash over the scene: the lagoon aqua `#38C2C4` at 18 %. */
const val LAGOON_SCENE_WASH = 0x2E38C2C4L

/**
 * Width of the scene viewport (of its 600 units) the share image shows across its 1080 px, so the
 * subject (boat, kite, runner's road) reads at story size.
 */
const val SHARE_SCENE_VISIBLE_UNITS = 420f

/** Height of the scene viewport in units (SportArtData: 600 x 216). */
private const val SCENE_VIEWPORT_HEIGHT = 216f

/** How far (px) the scene's foreground runs behind the top of the text panel. */
const val SHARE_SCENE_UNDER_PANEL_PX = 60f

/** Rows (px, top inclusive, bottom exclusive) of the share image that the whole scene fills. */
data class ShareSceneBand(val top: Float, val bottom: Float)

/**
 * Where the sport scene sits in an image of [format]. Without a map or route ([mapShown] false)
 * it fills the empty top slot, its sea running behind the text panel's top edge (at least
 * [SHARE_SCENE_UNDER_PANEL_PX]; more in the post, where the scene starts at the image top). With
 * one, the map or route keeps the top and the scene moves to the bottom of the image (behind the
 * panel and the attribution pill, and in the story's bottom zone, where only background goes).
 * Mirrors the paddings of `ShareCard`.
 */
fun shareSceneBand(format: ShareFormat, mapShown: Boolean): ShareSceneBand {
    val height = SCENE_VIEWPORT_HEIGHT * format.widthPx / SHARE_SCENE_VISIBLE_UNITS
    if (mapShown) return ShareSceneBand(format.heightPx - height, format.heightPx.toFloat())
    val story = format == ShareFormat.Story
    val slotTop = format.safeTopPx + if (story) 40 else 48
    val panelTop = slotTop + shareSlotHeight(format) + (if (story) 30 else 26)
    // Never cut the scene at the image top (the post has no safe zone): more sea under the panel.
    val top = (panelTop + SHARE_SCENE_UNDER_PANEL_PX - height).coerceAtLeast(0f)
    return ShareSceneBand(top, top + height)
}

/**
 * Rows (px) of the share image where the scene's subject may sit, clear of the text panel and the
 * attribution pill, so the panel never covers a sail. Without a
 * map or route it is the empty top slot, from the format's safe top to the panel's top. With one,
 * it is the strip under the pill, down to the image bottom; in the story the last
 * [SHARE_STORY_SUBJECT_BOTTOM_RESERVE_PX] stay free for the app's reply bar.
 */
data class ShareFreeBand(val top: Float, val bottom: Float) {
    val height: Float get() = bottom - top
}

/** Rows at the bottom of the story the subject keeps clear of (Instagram's reply bar). */
const val SHARE_STORY_SUBJECT_BOTTOM_RESERVE_PX = 160f

/** Gap (px) between the subject and the edge of its free band. */
const val SHARE_SUBJECT_MARGIN_PX = 16f

/** Gap (px) between the subject group and the image's left and right edges. */
const val SHARE_SUBJECT_SIDE_MARGIN_PX = 48f

/**
 * Smallest scene scale (px per viewport unit) a subject is shrunk to so it fits its band; the
 * default is 1080 / 420 ≈ 2.57. The tightest case is the post with a map (about 150 px under the
 * pill), where a kite or a wing with its rider (about 135 units tall) needs about 0.9; at 0.75 a
 * 40-unit rider is still 30 px tall.
 */
const val SHARE_SCENE_MIN_SCALE = 0.75f

/** The free band for the subject in an image of [format] ([ShareFreeBand]). */
fun shareFreeBand(
    format: ShareFormat,
    mapShown: Boolean,
    panelTop: Float,
    pillBottom: Float,
): ShareFreeBand = if (!mapShown) {
    ShareFreeBand(format.safeTopPx.toFloat(), panelTop)
} else {
    val reserve = if (format == ShareFormat.Story) SHARE_STORY_SUBJECT_BOTTOM_RESERVE_PX else 0f
    ShareFreeBand(pillBottom, format.heightPx - reserve)
}

/**
 * Where the sport scene is drawn: the rows [top]..[bottom] (px) the whole viewport fills, and the
 * scene x ([centerX], viewport units) drawn at the image's horizontal centre.
 */
data class ShareScenePlacement(val top: Float, val bottom: Float, val centerX: Float) {
    /** Pixels per viewport unit. */
    val scale: Float get() = (bottom - top) / SCENE_VIEWPORT_HEIGHT

    /** The [subject] in image pixels (left, top, right, bottom) on an image [widthPx] wide. */
    fun subjectRect(subject: SceneBox, widthPx: Int): List<Float> {
        val dx = widthPx / 2f - centerX * scale
        return listOf(
            dx + subject.left * scale,
            top + subject.top * scale,
            dx + subject.right * scale,
            top + subject.bottom * scale,
        )
    }
}

/**
 * Places the sport scene so its [subject] group (figure with boat, rope, kite, sail or wing) is
 * whole inside the [free] band and centred across the image (the boat, rope
 * and rider are one group). It starts from the default band ([shareSceneBand]): a subject
 * that already fits keeps it (the wakesurf reference composition); one that reaches over the
 * panel or pill is shifted into the band, and one taller than the band (a sail, a kite) is scaled
 * down to fit it, never below [SHARE_SCENE_MIN_SCALE]. A group wider than the image (minus
 * [SHARE_SUBJECT_SIDE_MARGIN_PX] each side) is scaled down too. Without a [free] band (not
 * measured yet) the default band is used, centred on the group.
 */
fun shareScenePlacement(
    format: ShareFormat,
    mapShown: Boolean,
    subject: SceneBox,
    free: ShareFreeBand?,
): ShareScenePlacement {
    val base = shareSceneBand(format, mapShown)
    val baseScale = (base.bottom - base.top) / SCENE_VIEWPORT_HEIGHT
    if (free == null) return ShareScenePlacement(base.top, base.bottom, subject.centerX)
    val f0 = free.top + SHARE_SUBJECT_MARGIN_PX
    val f1 = free.bottom - SHARE_SUBJECT_MARGIN_PX
    val maxWidth = format.widthPx - 2 * SHARE_SUBJECT_SIDE_MARGIN_PX
    val scale = minOf(baseScale, (f1 - f0) / subject.height, maxWidth / subject.width)
        .coerceAtLeast(SHARE_SCENE_MIN_SCALE)
    var top = if (scale < baseScale) {
        (f0 + f1) / 2f - subject.centerY * scale
    } else {
        base.top
    }
    val subjectTop = top + subject.top * scale
    val subjectBottom = top + subject.bottom * scale
    if (subjectTop < f0) {
        top += f0 - subjectTop
    } else if (subjectBottom > f1) {
        top -= subjectBottom - f1
    }
    return ShareScenePlacement(top, top + SCENE_VIEWPORT_HEIGHT * scale, subject.centerX)
}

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

/**
 * The track with its ends cut off, measured along the track: 200 m from each end, or 10% of the length for tracks
 * shorter than 1 km (3.3). The cut points are interpolated, so the result starts exactly that far in. Empty when
 * fewer than 2 points remain.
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
    val cut = if (total < TRIM_SHORT_TRACK_METERS) total * TRIM_SHORT_FRACTION else TRIM_METERS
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
 * Markers that may be drawn on a trimmed route (wakesurf run numbers): only those farther than the trim distance
 * (straight line) from both original ends, so no marker gives away where the track started or ended.
 */
fun markersOutsideTrim(markers: List<LatLon>, track: List<LatLon>, enabled: Boolean): List<Int> {
    if (track.size < 2) return emptyList()
    if (!enabled) return markers.indices.toList()
    var total = 0.0
    for (i in 1 until track.size) total += haversineMeters(track[i - 1], track[i])
    val cut = if (total < TRIM_SHORT_TRACK_METERS) total * TRIM_SHORT_FRACTION else TRIM_METERS
    return markers.indices.filter { i ->
        haversineMeters(markers[i], track.first()) > cut &&
            haversineMeters(markers[i], track.last()) > cut
    }
}

/**
 * Web Mercator camera that fits a track into a box (MapLibre: 512 px tiles). [zoom] and the camera centre
 * ([centerX], [centerY] in 0..1 world units); [project] maps a point to pixels of a [widthPx] x [heightPx] image.
 * The same projection draws the route on the map snapshot and on the plain backdrop, so both line up.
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
         * Fits [points] into the top [visibleHeightPx] of a [widthPx] x [heightPx] image with [padding] (fraction of
         * each side) left free; rows below the visible part are cropped away later (they hold the map's own
         * attribution). Null without at least 2 points.
         */
        fun fit(
            points: List<LatLon>,
            widthPx: Int,
            heightPx: Int,
            visibleHeightPx: Int = heightPx,
            pixelRatio: Double = 1.0,
            padding: Double = 0.14,
        ): MapCamera? {
            if (points.size < 2) return null
            val xs = points.map { mercatorX(it.second) }
            val ys = points.map { mercatorY(it.first) }
            val dx = max(xs.max() - xs.min(), 1e-9)
            val dy = max(ys.max() - ys.min(), 1e-9)
            val usableW = widthPx * (1 - 2 * padding) / pixelRatio
            val usableH = visibleHeightPx * (1 - 2 * padding) / pixelRatio
            val zoom = min(
                log2(usableW / (dx * TILE_SIZE)),
                log2(usableH / (dy * TILE_SIZE)),
            ).coerceIn(1.0, MAX_ZOOM)
            val worldPx = TILE_SIZE * 2.0.pow(zoom) * pixelRatio
            val cx = (xs.max() + xs.min()) / 2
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
