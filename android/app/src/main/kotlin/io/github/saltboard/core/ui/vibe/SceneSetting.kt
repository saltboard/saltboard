// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.floor

/*
 * Local scenes (docs/ux-art.md §7): the sport art matches where the activity happened. The
 * setting is worked out on the phone from the activity's own start point, date and elevation (no
 * location permission, no geocoding, no network); the region grid is generated from Natural Earth
 * (SceneRegionData.kt, tools/generate_scene_regions.py).
 */

/** The backdrop family of a sport scene. [Tropical] is the default surf look (palms, warm sea). */
enum class SceneSetting {
    Tropical,

    /** A temperate coast: dune grass, a cool sea and a lighthouse, no palm. */
    Coast,

    /** Inland away from deserts and snow: green hills and trees (covers towns and parks too). */
    Countryside,

    /** Snow on the ground, snowy pines, a pale low sun. */
    Winter,

    /** Rocky peaks with snow caps above an alpine meadow. */
    Mountains,

    /** Dunes and mesas, no sea and no palms. */
    Desert,
    ;

    /** The water palette a water sport takes here; null keeps the tropical water. */
    val water: SceneWater?
        get() = when (this) {
            Coast, Countryside, Mountains -> SceneWater.Cool
            Winter -> SceneWater.Cold
            Tropical, Desert -> null
        }
}

/** The palette of the water scenes away from the tropics: [Cool] sea and sky, [Cold] with snow ashore. */
enum class SceneWater { Cool, Cold }

/** What lies at a grid cell of the region table. */
enum class SceneRegion {
    /** Sea or a large lake. */
    Water,

    /** Land more than [SCENE_REGION_COAST_KM] km from water. */
    Inland,

    /** Land within [SCENE_REGION_COAST_KM] km of water. */
    Coast,

    /** Inland land in a desert or arid interior. */
    Desert,
}

/** Lookup in the generated region grid ([SceneRegionRuns]): decoded once into run starts and classes. */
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
}

/**
 * Picks the [SceneSetting] of an activity (docs/ux-art.md §7.2). Coarse on purpose: the art
 * should feel right, not be a climate map; "Surf mode" brings the tropical scene back at any time.
 */
object SceneClassifier {
    /** Above this elevation (m) the scene is the mountains. */
    const val MOUNTAIN_M = 1500.0

    /** A hike whose lowest point is above this elevation (m) is in the mountains too. */
    const val HIKE_MOUNTAIN_M = 1000.0

    /** Coasts nearer the equator than this (degrees) are tropical. */
    const val TROPICAL_LAT = 30.0

    /** Poleward of this latitude, the deep-winter months are snowy everywhere. */
    const val SNOW_LAT = 55.0

    /** Inland (continental) places poleward of this latitude are snowy in deep winter. */
    const val INLAND_SNOW_LAT = 44.0

    /** In the shoulder months (November and March in the north) only this far poleward. */
    const val SHOULDER_SNOW_LAT = 60.0

    /**
     * Elevation (m) above which deep winter means snow: 0 m from 55° poleward, 1500 m at 35°,
     * rising 150 m per degree towards the equator (only the high Andes or Himalaya then).
     */
    fun snowLine(absLat: Double): Double = when {
        absLat >= SNOW_LAT -> 0.0
        absLat >= 35.0 -> 1500.0 - 75.0 * (absLat - 35.0)
        else -> 1500.0 + 150.0 * (35.0 - absLat)
    }

    /**
     * The setting for a start point at [lat], [lon] on [date] at [elevationM] (the activity's
     * lowest believable elevation; null = unknown, taken as sea level) for [motif]. No position,
     * or the 0,0 "null island" some devices report, keeps [SceneSetting.Tropical]. A snow sport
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
        if (lat == null || lon == null || lat.isNaN() || lon.isNaN()) return SceneSetting.Tropical
        if (lat == 0.0 && lon == 0.0) return SceneSetting.Tropical
        if (abs(lat) > 90.0 || abs(lon) > 180.0) return SceneSetting.Tropical
        val region = SceneRegions.at(lat, lon)
        val absLat = abs(lat)
        val elevation = elevationM ?: 0.0
        if (date != null &&
            isSnowy(absLat, lat < 0, date, region, elevation)
        ) {
            return SceneSetting.Winter
        }
        if (elevation >= MOUNTAIN_M) return SceneSetting.Mountains
        if (motif == SportMotif.Hike && elevation >= HIKE_MOUNTAIN_M) return SceneSetting.Mountains
        val coastal = region == SceneRegion.Coast || region == SceneRegion.Water
        return when {
            coastal && absLat < TROPICAL_LAT -> SceneSetting.Tropical
            region == SceneRegion.Desert -> SceneSetting.Desert
            coastal -> SceneSetting.Coast
            else -> SceneSetting.Countryside
        }
    }

    /**
     * Snow on the ground: deep winter (December to February in the north, June to August in the
     * south) poleward of [SNOW_LAT], inland poleward of [INLAND_SNOW_LAT], or above the [snowLine];
     * in the shoulder months only poleward of [SHOULDER_SNOW_LAT] or 500 m above the snow line.
     */
    private fun isSnowy(
        absLat: Double,
        south: Boolean,
        date: LocalDate,
        region: SceneRegion,
        elevation: Double,
    ): Boolean {
        // The month as the northern hemisphere has it, so the rules read the same for both.
        val month = if (south) (date.monthValue + 5) % 12 + 1 else date.monthValue
        val line = snowLine(absLat)
        return when (month) {
            12, 1, 2 ->
                absLat >= SNOW_LAT ||
                    (region == SceneRegion.Inland && absLat >= INLAND_SNOW_LAT) ||
                    elevation >= line

            11, 3 -> absLat >= SHOULDER_SNOW_LAT || elevation >= line + 500.0

            else -> false
        }
    }
}

/**
 * Whether [setting] changes [motif]'s art: the land sports get their own scenes, the water sports
 * and open water a water palette; indoor sports ([SportMotif.isIndoor]: the pool, the halls) and
 * the tropical setting look the same everywhere.
 */
fun sceneChanges(motif: SportMotif, setting: SceneSetting): Boolean = when {
    setting == SceneSetting.Tropical -> false
    motif.isIndoor -> false
    motif.isWater || motif == SportMotif.OpenWater -> setting.water != null
    else -> true
}

/** The setting the art uses: the tropical scene in "Surf mode", else the [auto] one. */
fun effectiveSceneSetting(auto: SceneSetting, surfMode: Boolean): SceneSetting =
    if (surfMode) SceneSetting.Tropical else auto
