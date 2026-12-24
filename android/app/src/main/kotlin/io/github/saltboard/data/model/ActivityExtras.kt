// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.model

import io.github.saltboard.core.metric.isOpenWater
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.FitDevice
import io.github.saltboard.data.json.GarminJson
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/*
 * What the app reads from an activity's original FIT file (docs/ux-activity-extras.md): the public
 * model of the FIT extras that features show. `data.fit` parses the file into these types and
 * caches them; features read them through ActivityExtrasRepository.
 */

/** What reading an activity's FIT file gave (`ActivityRunsStore.load`). */
sealed interface FitFileResult {
    /** Parsed (from the cache or a fresh download). */
    data class Loaded(val runs: ActivityRuns) : FitFileResult

    /** Garmin answered without a file (204 / empty body). */
    data object NoFile : FitFileResult

    /**
     * The download is not a FIT file (or a zip without one) that the parser can read, or it is
     * larger than the limits of [FitLimits].
     */
    data object Unreadable : FitFileResult
}

/**
 * "Runs" inside one activity: the active segments the watch records as FIT `split` messages
 * (e.g. each wave ridden in a wakesurf session, `split_type = surf_active`). Garmin Connect shows them as
 * "Total runs", "Longest run", "Active time". The Personal API JSON does not contain them, the FIT file does.
 *
 * Units: seconds, meters, m/s, degrees; times are Unix epoch seconds.
 */
@Serializable
data class ActivityRun(
    val number: Int,
    val startEpochSeconds: Long? = null,
    val endEpochSeconds: Long? = null,
    val elapsedSeconds: Double? = null,
    val timerSeconds: Double? = null,
    val distanceMeters: Double? = null,
    val avgSpeed: Double? = null,
    val maxSpeed: Double? = null,
    /** `split.total_calories` (kcal). Splits have no BMR, so there is no active/resting split. */
    val calories: Int? = null,
    /** Avg/max of FIT `record.heart_rate` within the run's time window (bpm). */
    val avgHr: Double? = null,
    val maxHr: Int? = null,
    /** Track of the run from FIT `record` positions (parallel lists). */
    val lats: List<Double> = emptyList(),
    val lons: List<Double> = emptyList(),
) {
    /** Active time of the run (timer time, falling back to elapsed). */
    val durationSeconds: Double? get() = timerSeconds ?: elapsedSeconds
}

/**
 * Everything the app reads from an activity's original FIT file (the Personal API JSON has none of it): the
 * "runs" (active `split`s), the laps with pool lengths and workout step names, per-km and
 * per-mile splits computed from the records when the watch recorded fewer than 2 laps, the
 * elevation profile, the chart streams, the heart-rate zones and the recording device.
 * Parsed once per activity and cached as JSON ([encodeCache]); bump [FORMAT_VERSION] when this shape changes.
 */
@Serializable
data class ActivityRuns(
    val runs: List<ActivityRun> = emptyList(),
    /** FIT split type of the runs (11 = surf_active), null when there are none. */
    val splitType: Int? = null,
    /** `split_summary.total_timer_time`, else the sum of the runs. */
    val activeSeconds: Double? = null,
    /** `split_summary.max_speed`, else the max of the runs. */
    val maxSpeed: Double? = null,
    /** Device that recorded the FIT file (for the "Data from Garmin [model]" attribution); null if not named. */
    val device: FitDevice? = null,
    /** FIT `lap` messages in order (docs/ux-activity-extras.md 2). */
    val laps: List<ActivityLap> = emptyList(),
    /** Per-km splits computed from the records; only filled when there are fewer than 2 [laps]. */
    val kmSplits: List<ActivityLap> = emptyList(),
    /** Per-mile splits, like [kmSplits], for imperial units (docs/ux-units.md 4). */
    val mileSplits: List<ActivityLap> = emptyList(),
    /** Pool length (m) of a pool swim (`session.pool_length`). */
    val poolLengthMeters: Double? = null,
    /** Unit the pool is measured in (`session.pool_length_unit`); null when not recorded. */
    val poolUnit: LengthUnit? = null,
    /** Altitude along the distance, for the lap chart background; null without altitude data. */
    val elevation: ElevationProfile? = null,
    /**
     * The watch recorded invalid altitude (FIT sentinel values or jumps of 100 m and more within
     * seconds), so the activity's elevation gain, loss and minimum cannot be trusted
     * ([FitLaps.checkAltitude]).
     */
    val altitudeUnreliable: Boolean = false,
    /** Pace/speed, elevation, heart rate and cadence along the activity, for the charts. */
    val streams: ActivityStreams? = null,
    /** Heart-rate zones and the time in them; null without zones or heart rate. */
    val hrZones: HrZones? = null,
    /**
     * The whole activity's GPS track from the FIT `record` positions (parallel lists), thinned to
     * at most [FitRuns.MAX_TRACK_POINTS]; empty without positions. The map draws it when the
     * details bring no track ([trackOf]).
     */
    val trackLats: List<Double> = emptyList(),
    val trackLons: List<Double> = emptyList(),
    val version: Int = FORMAT_VERSION,
) {
    val count: Int get() = runs.size

    /** Read from an older cache file without the pool's unit: usable, but worth a new download. */
    val isOutdated: Boolean get() = version != FORMAT_VERSION

    /** [trackLats] and [trackLons] as points, in order. */
    fun track(): List<GeoPoint> = trackLats.zip(trackLons) { lat, lon -> GeoPoint(lat, lon) }

    /** The run with the longest distance (Garmin's "Longest run"). */
    val longest: ActivityRun? get() = runs.filter { (it.distanceMeters ?: 0.0) > 0.0 }.maxByOrNull {
        it.distanceMeters
            ?: 0.0
    }

    companion object {
        /**
         * Version of the cached JSON shape and extraction rules. Bump it on any change, so cache
         * files of another version are rebuilt from the FIT file instead of decoded (but see
         * [decodeCache] for [VERSION_WITHOUT_POOL_UNIT]).
         */
        const val FORMAT_VERSION = 9

        /** The version whose files differ from [FORMAT_VERSION] only by the missing [poolUnit]. */
        private const val VERSION_WITHOUT_POOL_UNIT = 8

        /**
         * The unit a swim of [typeKey] is shown in (docs/ux-units.md 1). In a pool the one its FIT
         * file ([runs]) records, and meters while that is not known (no file yet, no file at all,
         * not recorded): it is never guessed from the pool's length. Open water has no unit of its
         * own, so it follows the person's [units].
         */
        fun swimUnit(typeKey: String?, runs: ActivityRuns?, units: UnitSystem): LengthUnit = when {
            !isOpenWater(typeKey) -> runs?.poolUnit ?: LengthUnit.Meters
            units == UnitSystem.Imperial -> LengthUnit.Yards
            else -> LengthUnit.Meters
        }

        /**
         * The GPS track to draw for an activity: the details' polyline when it has at least 2
         * points, else the FIT file's ([track]). Garmin can answer the details with 404 while the
         * FIT file has the positions (#221), so the map does not depend on the details alone.
         */
        fun trackOf(details: ActivityDetails?, runs: ActivityRuns?): List<GeoPoint> {
            val fromDetails = details?.track().orEmpty()
            if (fromDetails.size >= 2) return fromDetails
            val fromFit = runs?.track().orEmpty()
            return if (fromFit.size >= 2) fromFit else fromDetails
        }

        /**
         * Cache format: like [GarminJson] but writing default values too. [GarminJson] skips defaults,
         * and [version] is always the default, so without this it would never reach the file and
         * [decodeCache] could not tell versions apart.
         */
        private val CacheJson = Json(GarminJson) { encodeDefaults = true }

        /** JSON for the on-disk cache; always carries [version]. */
        fun encodeCache(runs: ActivityRuns): String = CacheJson.encodeToString(serializer(), runs)

        /**
         * Cached runs, or null when [text] is not valid or was written by another [FORMAT_VERSION]
         * (or none). A file of [VERSION_WITHOUT_POOL_UNIT] is complete without a pool, so it reads
         * as current; a pool swim keeps its old [version], which tells [isOutdated].
         */
        fun decodeCache(text: String): ActivityRuns? {
            val obj =
                runCatching { CacheJson.parseToJsonElement(text).jsonObject }.getOrNull()
                    ?: return null
            val version = runCatching { obj["version"]?.jsonPrimitive?.intOrNull }.getOrNull()
            if (version != FORMAT_VERSION && version != VERSION_WITHOUT_POOL_UNIT) return null
            val runs =
                runCatching { CacheJson.decodeFromJsonElement(serializer(), obj) }.getOrNull()
            return if (runs?.poolLengthMeters != null) {
                runs
            } else {
                runs?.copy(version = FORMAT_VERSION)
            }
        }
    }
}

/**
 * One pool length inside a lap (FIT `length`, docs/ux-activity-extras.md 2.1). [active] = false is an idle
 * length (rest at the wall). Units: seconds; [stroke] is the FIT `swim_stroke` enum (0 freestyle, 1 backstroke,
 * 2 breaststroke, 3 butterfly, 4 drill, 5 mixed, 6 IM).
 */
@Serializable
data class SwimLength(
    val number: Int,
    val active: Boolean = true,
    val timerSeconds: Double? = null,
    val strokes: Int? = null,
    val stroke: Int? = null,
) {
    /** SWOLF = seconds (rounded) + strokes, Garmin's swim efficiency score; null without both values. */
    val swolf: Int?
        get() {
            val seconds = timerSeconds ?: return null
            val count = strokes ?: return null
            return Math.round(seconds).toInt() + count
        }
}

/**
 * A lap of an activity: a FIT `lap` message, or a per-km split computed from the `record` stream
 * ([ActivityRuns.kmSplits]). Units: seconds, meters, m/s, bpm, W, kcal; times are Unix epoch seconds.
 *
 * [trigger] is the FIT `lap_trigger` (0 manual, 1 time, 2 distance, 3..6 position, 7 session end) and
 * [intensity] the FIT `intensity` (0 active, 1 rest, 2 warm-up, 3 cool-down, 4 recovery, 5 interval).
 * [stepIndex]/[stepName] link the lap to its structured-workout step (FIT `workout_step`).
 * [lats]/[lons] are the lap's track from the FIT `record` positions (parallel lists, may be empty).
 */
@Serializable
data class ActivityLap(
    val number: Int,
    val startEpochSeconds: Long? = null,
    val endEpochSeconds: Long? = null,
    val elapsedSeconds: Double? = null,
    val timerSeconds: Double? = null,
    val distanceMeters: Double? = null,
    val avgSpeed: Double? = null,
    val maxSpeed: Double? = null,
    val avgHr: Int? = null,
    val maxHr: Int? = null,
    val ascentMeters: Int? = null,
    val descentMeters: Int? = null,
    val avgCadence: Int? = null,
    val avgPower: Int? = null,
    val calories: Int? = null,
    val trigger: Int? = null,
    val intensity: Int? = null,
    val stepIndex: Int? = null,
    val stepName: String? = null,
    val stroke: Int? = null,
    val lengths: List<SwimLength> = emptyList(),
    val lats: List<Double> = emptyList(),
    val lons: List<Double> = emptyList(),
) {
    /** Moving time of the lap (timer time, falling back to elapsed). */
    val durationSeconds: Double? get() = timerSeconds ?: elapsedSeconds

    /** Average speed (m/s): the recorded one, else distance / time; null without both. */
    val speed: Double?
        get() = avgSpeed?.takeIf { it > 0.0 } ?: run {
            val d = distanceMeters ?: return null
            val t = durationSeconds ?: return null
            if (d > 0.0 && t > 0.0) d / t else null
        }

    /** Active lengths in this lap (pool swims). */
    val activeLengths: List<SwimLength> get() = lengths.filter { it.active }

    /** Average SWOLF of the active lengths; null when no length has both time and strokes. */
    val swolf: Int?
        get() = activeLengths.mapNotNull {
            it.swolf
        }.takeIf { it.isNotEmpty() }?.let { Math.round(it.average()).toInt() }
}

/**
 * Altitude against distance along the activity, downsampled for the lap chart's background (hike, trail run).
 * Parallel lists: meters from the start and meters above sea level.
 */
@Serializable
data class ElevationProfile(
    val distanceMeters: List<Double> = emptyList(),
    val altitudeMeters: List<Double> = emptyList(),
) {
    val isUsable: Boolean
        get() = distanceMeters.size >= 2 &&
            (altitudeMeters.maxOrNull() ?: 0.0) - (altitudeMeters.minOrNull() ?: 0.0) > 0.0
}

/**
 * The activity's per-second `record` stream, cleaned and thinned for the activity charts
 * (docs/ux-activity-extras.md 5): pace or speed, elevation, heart rate and cadence. The Personal
 * API has no such streams; the FIT file has.
 *
 * Parallel lists, one entry per point; a null is "no value here" (never zero). Points are
 * [stepSeconds] apart in wall-clock time; paused stretches (the watch's timer stopped, or no
 * records for more than [MAX_GAP_S]) have no points, so a time axis shows them as
 * gaps. Units: seconds since [startEpochSeconds], meters, m/s, bpm; [cadence] is the FIT cadence
 * (revolutions per minute; one foot's strides for running and walking, so steps per minute is
 * twice it).
 *
 * Speed has GPS spikes removed and is smoothed; altitude has invalid stretches removed
 * ([FitLaps.checkAltitude]) and is lightly smoothed; heart rate is kept as recorded.
 */
@Serializable
data class ActivityStreams(
    val startEpochSeconds: Long,
    val stepSeconds: Int = 1,
    val seconds: List<Int> = emptyList(),
    val distanceMeters: List<Double?> = emptyList(),
    val speedMps: List<Double?> = emptyList(),
    val altitudeMeters: List<Double?> = emptyList(),
    val heartRate: List<Int?> = emptyList(),
    val cadence: List<Double?> = emptyList(),
) {
    val size: Int get() = seconds.size

    /** Distance at wall-clock [epochSeconds] (m), linearly interpolated; null without distance. */
    fun distanceAt(epochSeconds: Long): Double? {
        val t = (epochSeconds - startEpochSeconds).toDouble()
        val points = seconds.indices.filter { distanceMeters[it] != null }
        if (points.isEmpty()) return null
        if (t <= seconds[points.first()]) return distanceMeters[points.first()]
        if (t >= seconds[points.last()]) return distanceMeters[points.last()]
        val after = points.first { seconds[it] >= t }
        val before = points.last { seconds[it] <= t }
        if (after == before) return distanceMeters[after]
        val f = (t - seconds[before]) / (seconds[after] - seconds[before])
        return distanceMeters[before]!! + f * (distanceMeters[after]!! - distanceMeters[before]!!)
    }

    /** The points from [fromEpoch] to [toEpoch] (inclusive), with the same start; empty when none. */
    fun window(fromEpoch: Long, toEpoch: Long): ActivityStreams {
        val from = fromEpoch - startEpochSeconds
        val to = toEpoch - startEpochSeconds
        val keep = seconds.indices.filter { seconds[it] in from..to }
        return copy(
            seconds = keep.map { seconds[it] },
            distanceMeters = keep.map { distanceMeters[it] },
            speedMps = keep.map { speedMps[it] },
            altitudeMeters = keep.map { altitudeMeters[it] },
            heartRate = keep.map { heartRate[it] },
            cadence = keep.map { cadence[it] },
        )
    }

    companion object {
        /** No records for longer than this (s) is a pause (auto pause, signal loss). */
        const val MAX_GAP_S = 10L
    }
}

/** Where an activity's heart-rate zones come from. */
@Serializable
enum class HrZoneSource {
    /** The zones the watch used for this activity (FIT `time_in_zone` or `hr_zone`). */
    Watch,

    /**
     * Garmin's default zones (50, 60, 70, 80 and 90 % of the max heart rate) from the max heart
     * rate the watch had set; used when the file names no zones of its own.
     */
    MaxHrDefault,
}

/**
 * The heart-rate zones of an activity and the time spent in them (docs/ux-activity-extras.md 5.4).
 *
 * [lowBpm] = the lower bound of zones 1 to 5 (5 values, ascending); a heart rate in
 * `lowBpm[k]..<lowBpm[k + 1]` is zone k + 1, at or above `lowBpm[4]` zone 5, below `lowBpm[0]`
 * "below zone 1". [maxBpm] = the top of zone 5 (the max heart rate setting), when known.
 *
 * [seconds] = timer seconds (pauses excluded) in zones 1 to 5 and [belowSeconds] below zone 1:
 * the watch's own totals ([fromWatchTotals], the same numbers Garmin Connect shows) or counted
 * from the records.
 */
@Serializable
data class HrZones(
    val lowBpm: List<Int>,
    val maxBpm: Int? = null,
    val source: HrZoneSource = HrZoneSource.Watch,
    val seconds: List<Double> = emptyList(),
    val belowSeconds: Double = 0.0,
    val fromWatchTotals: Boolean = false,
) {
    /** Timer seconds in zones 1 to 5 together. */
    val totalSeconds: Double get() = seconds.sum()

    companion object {
        /** Zone (1 to 5) of [bpm] for the zone floors [lowBpm], or 0 below zone 1. */
        fun zoneOf(bpm: Number, lowBpm: List<Int>): Int {
            val v = bpm.toDouble()
            val above = lowBpm.indexOfLast { v >= it }
            return above + 1
        }
    }
}
