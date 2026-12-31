// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor

/*
 * Local scenes (docs/ux-art.md §7): the sport art matches where the activity happened. The
 * setting is worked out on the phone from the activity's own start point, date and elevation (no
 * location permission, no geocoding, no network); the region grid is generated from Natural Earth
 * (SceneRegionData.kt, tools/generate_scene_regions.py).
 */

/** The backdrop family of a sport scene. [Tropical] is the default surf look (palms, warm sea). */
enum class SceneSetting(
    /**
     * The place that a person chose for the image; null for the settings that [SceneClassifier]
     * picks.
     */
    val place: ScenePlace? = null,
) {
    Tropical,

    /** A temperate coast: dune grass, a cool sea and a headland, no palm. */
    Coast,

    /** Inland away from deserts and snow: green hills and trees (covers towns and parks too). */
    Countryside,

    /** Snow on the ground, snowy pines, a pale low sun. */
    Winter,

    /**
     * A coast in winter: for the water sports the open sea and its waves under a cold sky, with
     * snowy islands. The sports on land have the same scene as in [Winter].
     */
    WinterCoast,

    /** Rocky peaks with snow caps above an alpine meadow. */
    Mountains,

    /** Dunes, gravel and acacias, no sea and no palms. */
    Desert,

    City(ScenePlace.City),
    Forest(ScenePlace.Forest),
    Park(ScenePlace.Park),

    /** The city with snow on its roofs, trees and streets. */
    CityWinter(ScenePlace.City),
    ForestWinter(ScenePlace.Forest),
    ParkWinter(ScenePlace.Park),
    ;

    /** Whether snow lies here. */
    val isSnowy: Boolean
        get() = when (this) {
            Winter, WinterCoast, CityWinter, ForestWinter, ParkWinter -> true
            else -> false
        }

    /** Whether the water here is a lake or a river with a far shore instead of the open sea. */
    val isLake: Boolean
        get() = when (this) {
            Tropical, Coast, WinterCoast -> false
            Countryside, Winter, Mountains, Desert -> true
            City, Forest, CityWinter, ForestWinter -> true
            Park, ParkWinter -> false // no sport on the water has it
        }
}

/**
 * A place that a person can choose for the image instead of the one that [SceneClassifier] works
 * out (docs/ux-art.md §7.8). The app never picks one: it cannot tell a city, a forest or a park
 * from the countryside.
 */
enum class ScenePlace {
    /** A promenade by a river with a skyline on the other bank. */
    City,

    /** A clearing between tall trunks. */
    Forest,

    /** A lawn with a pond, a small bridge and round trees. */
    Park,
}

/** What lies at a grid cell of the region table. */
enum class SceneRegion {
    /** Sea or a large lake. */
    Water,

    /** Land more than 40 km from water. */
    Inland,

    /** Land within 40 km of water. */
    Coast,

    /** Inland land in a desert or arid interior. */
    Desert,
}

/**
 * Lookup in the generated region grid ([SceneRegionRuns]): decoded once into run starts and
 * classes.
 */
object SceneRegions {
    private const val COLUMNS = 360 * SCENE_REGION_CELLS_PER_DEGREE
    private const val ROWS = 180 * SCENE_REGION_CELLS_PER_DEGREE

    private class Table(val starts: IntArray, val classes: ByteArray)

    private val table: Table by lazy { decode() }

    private fun decode(): Table {
        val starts = ArrayList<Int>()
        val classes = ArrayList<Byte>()
        var cell = 0
        var value = 0
        for (chunk in SceneRegionRuns) {
            for (c in chunk) {
                val digit = SCENE_REGION_DIGITS.indexOf(c)
                value = (value shl 5) or (digit and 31)
                if (digit and 32 == 0) {
                    starts += cell
                    classes += (value and 3).toByte()
                    cell += (value shr 2) + 1
                    value = 0
                }
            }
        }
        check(cell == COLUMNS * ROWS) { "region grid has $cell cells" }
        return Table(starts.toIntArray(), classes.toByteArray())
    }

    /** The region at [lat], [lon] (degrees; longitude wraps, latitude is clamped to the grid). */
    fun at(lat: Double, lon: Double): SceneRegion {
        val row = floor((90.0 - lat) * SCENE_REGION_CELLS_PER_DEGREE).toInt().coerceIn(0, ROWS - 1)
        val col = Math.floorMod(
            floor((lon + 180.0) * SCENE_REGION_CELLS_PER_DEGREE).toInt(),
            COLUMNS,
        )
        val cell = row * COLUMNS + col
        val t = table
        var i = t.starts.binarySearch(cell)
        if (i < 0) i = -i - 2
        return SceneRegion.entries[t.classes[i].toInt()]
    }

    /**
     * The share of water in the [km] straight to the west of [lat], [lon]: from 0 (all land) to 1.
     */
    fun waterToTheWest(lat: Double, lon: Double, km: Double): Double {
        val cellKm = KM_PER_DEGREE * cos(Math.toRadians(abs(lat).coerceAtMost(MAX_LAT))) /
            SCENE_REGION_CELLS_PER_DEGREE
        val cells = (km / cellKm).toInt()
        val water = (1..cells).count {
            at(lat, lon - it.toDouble() / SCENE_REGION_CELLS_PER_DEGREE) == SceneRegion.Water
        }
        return water.toDouble() / cells
    }

    private const val KM_PER_DEGREE = 111.3

    /** Nearer the poles the cells become so narrow that the line would go around the globe. */
    private const val MAX_LAT = 80.0
}

/**
 * Picks the [SceneSetting] of an activity (docs/ux-art.md §7.2). Coarse on purpose: the phone knows
 * the place, the elevation and the month, not the weather, so [SceneSetting.Winter] means that snow
 * usually lies there then. The art should feel right, not be a climate map; "Surf mode" brings the
 * tropical scene back at any time.
 */
object SceneClassifier {
    /** Above this elevation (m) the scene is the mountains. */
    const val MOUNTAIN_M = 1500.0

    /** A hike whose lowest point is above this elevation (m) is in the mountains too. */
    const val HIKE_MOUNTAIN_M = 1000.0

    /** Coasts nearer the equator than this (degrees) are tropical. */
    const val TROPICAL_LAT = 30.0

    /**
     * How far to the west (km) the ground decides what the air is like. In the middle latitudes the
     * weather comes from the west, so the winter is mild behind an ocean (Paris, Copenhagen,
     * Vancouver) and cold behind land (Warsaw, Montreal, Sapporo).
     */
    const val AIR_KM = 2000.0

    /** The share of water in the [AIR_KM] to the west from which the air comes from the sea. */
    private const val SEA_AIR = 1 / 3.0

    /** Poleward of this latitude in the south, Antarctica and its islands, snow lies all year. */
    private const val ALWAYS_SNOW_SOUTH = -60.0

    /** The latitude at which the snow lines of the sea and of the land meet. */
    private const val MEETING_LAT = 35.0

    /** How the snow line rises from [MEETING_LAT] towards the equator (m per degree). */
    private const val RISE_TO_EQUATOR = 150.0

    /**
     * When snow usually lies: poleward of [seaLat] in air from the sea and of [landLat] in air from
     * the land down to sea level, and at [meetingM] metres at [MEETING_LAT].
     */
    private enum class SnowSeason(val seaLat: Double, val landLat: Double, val meetingM: Double) {
        /** December to February. */
        Winter(59.0, 43.0, 1800.0),

        /** November: the ground is still warm. */
        Early(66.0, 56.0, 2800.0),

        /** March: what fell in the winter still lies. */
        Late(60.0, 45.0, 2300.0),

        /** April: the far north and the high mountains. */
        Spring(66.0, 62.0, 2800.0),
    }

    /**
     * The season of [date], half a year later in the [south]; null when there is no snow to expect.
     */
    private fun season(date: LocalDate, south: Boolean): SnowSeason? =
        when (if (south) (date.monthValue + 5) % 12 + 1 else date.monthValue) {
            12, 1, 2 -> SnowSeason.Winter
            11 -> SnowSeason.Early
            3 -> SnowSeason.Late
            4 -> SnowSeason.Spring
            else -> null
        }

    /**
     * The elevation (m) above which snow usually lies at [lat], [lon] on [date]; null in the months
     * without snow and without a date. Poleward of [ALWAYS_SNOW_SOUTH] it lies all year.
     */
    fun snowLine(lat: Double, lon: Double, date: LocalDate?): Double? = when {
        lat <= ALWAYS_SNOW_SOUTH -> 0.0
        date == null -> null
        else -> season(date, south = lat < 0)?.let { snowLine(lat, lon, it) }
    }

    /**
     * A straight line from sea level at the latitude of the [season] up to [MEETING_LAT], and on
     * towards the equator, where only the highest mountains are above it.
     */
    private fun snowLine(lat: Double, lon: Double, season: SnowSeason): Double {
        val seaAir = SceneRegions.waterToTheWest(lat, lon, AIR_KM) >= SEA_AIR
        val zero = if (seaAir) season.seaLat else season.landLat
        val absLat = abs(lat)
        return when {
            absLat >= zero -> 0.0
            absLat >= MEETING_LAT -> season.meetingM * (zero - absLat) / (zero - MEETING_LAT)
            else -> season.meetingM + RISE_TO_EQUATOR * (MEETING_LAT - absLat)
        }
    }

    /**
     * Whether [lat], [lon] are a place on earth. Some devices report 0,0 ("null island") when they
     * know none.
     */
    fun isPlace(lat: Double, lon: Double): Boolean =
        abs(lat) <= 90.0 && abs(lon) <= 180.0 && !(lat == 0.0 && lon == 0.0)

    /**
     * The setting for a start point at [lat], [lon] on [date] at [elevationM] (the activity's
     * lowest believable elevation; null = unknown, taken as sea level) for [motif]. No position
     * ([isPlace]) keeps [SceneSetting.Tropical]. A snow sport
     * ([SportMotif.isWinter]) is always [SceneSetting.Winter].
     */
    fun classify(
        lat: Double?,
        lon: Double?,
        date: LocalDate?,
        elevationM: Double?,
        motif: SportMotif?,
    ): SceneSetting {
        // A snow sport is snowy wherever it was recorded (docs/ux-art.md §8); Surf mode
        // still turns it tropical.
        if (motif?.isWinter == true) return SceneSetting.Winter
        if (lat == null || lon == null || !isPlace(lat, lon)) return SceneSetting.Tropical
        val region = SceneRegions.at(lat, lon)
        val absLat = abs(lat)
        val elevation = elevationM ?: 0.0
        val coastal = region == SceneRegion.Coast || region == SceneRegion.Water
        // A place a little below sea level is no less snowy than the shore.
        val snowLine = snowLine(lat, lon, date)
        if (snowLine != null && elevation.coerceAtLeast(0.0) >= snowLine) {
            return if (coastal && motif.isOnWater) SceneSetting.WinterCoast else SceneSetting.Winter
        }
        if (elevation >= MOUNTAIN_M) return SceneSetting.Mountains
        if (motif == SportMotif.Hike && elevation >= HIKE_MOUNTAIN_M) return SceneSetting.Mountains
        return when {
            coastal && absLat < TROPICAL_LAT -> SceneSetting.Tropical
            region == SceneRegion.Desert -> SceneSetting.Desert
            coastal -> SceneSetting.Coast
            else -> SceneSetting.Countryside
        }
    }

    private val SportMotif?.isOnWater: Boolean
        get() = this != null && (isWater || this == SportMotif.OpenWater)
}

/**
 * Whether [setting] changes [motif]'s art: the land sports get their own scenes, the water sports
 * and open water the water and the horizon of the setting; indoor sports ([SportMotif.isIndoor]:
 * the gym, the pool, the halls) and the tropical setting look the same everywhere.
 */
fun sceneChanges(motif: SportMotif, setting: SceneSetting): Boolean = when {
    setting == SceneSetting.Tropical -> false
    motif.isIndoor -> false
    else -> true
}

/**
 * The setting of [place] for [motif], in winter when the [auto] setting is snowy; null without a
 * choice and when the sport has no such scene, such as tennis in a forest.
 */
fun placeSetting(motif: SportMotif?, auto: SceneSetting, place: ScenePlace?): SceneSetting? =
    if (motif == null || place == null) {
        null
    } else {
        scenePlaces(motif).firstOrNull { it.place == place && it.isSnowy == auto.isSnowy }
    }

/** The places that a person can choose for [motif] where the [auto] setting is this one. */
fun choosablePlaces(motif: SportMotif?, auto: SceneSetting): List<ScenePlace> =
    ScenePlace.entries.filter { placeSetting(motif, auto, it) != null }

/**
 * The setting the art of [motif] uses: the [place] that the person chose, where the sport has it;
 * else the tropical scene in "Surf mode" and the [auto] one without it.
 */
fun effectiveSceneSetting(
    motif: SportMotif?,
    auto: SceneSetting,
    surfMode: Boolean,
    place: ScenePlace?,
): SceneSetting = placeSetting(motif, auto, place) ?: if (surfMode) SceneSetting.Tropical else auto
