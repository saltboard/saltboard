// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import kotlin.math.abs
import kotlinx.serialization.Serializable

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
 * Laps, pool lengths, workout steps, computed per-km splits and the elevation profile from the FIT messages
 * (`lap` 19, `length` 101, `workout_step` 27, `record` 20, `session` 18). Field numbers follow the FIT SDK
 * profile; raw values are scaled here (time /1000 s, distance /100 m, speed /1000 m/s, altitude /5 - 500 m).
 */
object FitLaps {
    const val MESG_LAP = 19
    const val MESG_WORKOUT_STEP = 27
    const val MESG_LENGTH = 101

    // lap fields
    private const val LAP_START_TIME = 2
    private const val LAP_ELAPSED = 7
    private const val LAP_TIMER = 8
    private const val LAP_DISTANCE = 9
    private const val LAP_CALORIES = 11
    private const val LAP_AVG_SPEED = 13
    private const val LAP_MAX_SPEED = 14
    private const val LAP_AVG_HR = 15
    private const val LAP_MAX_HR = 16
    private const val LAP_AVG_CADENCE = 17
    private const val LAP_AVG_POWER = 19
    private const val LAP_ASCENT = 21
    private const val LAP_DESCENT = 22
    private const val LAP_INTENSITY = 23
    private const val LAP_TRIGGER = 24
    private const val LAP_NUM_LENGTHS = 32
    private const val LAP_FIRST_LENGTH = 35
    private const val LAP_SWIM_STROKE = 38
    private const val LAP_WKT_STEP = 71
    private const val LAP_ENHANCED_AVG_SPEED = 110
    private const val LAP_ENHANCED_MAX_SPEED = 111

    // length fields
    private const val LENGTH_START_TIME = 2
    private const val LENGTH_TIMER = 4
    private const val LENGTH_STROKES = 5
    private const val LENGTH_STROKE = 7
    private const val LENGTH_TYPE = 12

    // workout_step fields
    private const val STEP_NAME = 0
    private const val STEP_INTENSITY = 7

    // session fields
    private const val SESSION_POOL_LENGTH = 44

    // record fields
    private const val RECORD_LAT = 0
    private const val RECORD_LON = 1
    private const val RECORD_ALTITUDE = 2
    private const val RECORD_HR = 3
    private const val RECORD_CADENCE = 4
    private const val RECORD_DISTANCE = 5
    private const val RECORD_SPEED = 6
    private const val RECORD_FRACTIONAL_CADENCE = 53
    private const val RECORD_ENHANCED_SPEED = 73
    private const val RECORD_ENHANCED_ALTITUDE = 78

    private const val MESSAGE_INDEX = 254
    private const val SEMICIRCLE_TO_DEGREES = 180.0 / 2147483648.0

    /** Altitude changes smaller than this (m) are noise for the per-km ascent/descent. */
    private const val ELEVATION_HYSTERESIS_M = 1.0

    /**
     * Hysteresis (m) when a lap's ascent/descent is recomputed from the records because its
     * altitude had invalid samples. 2 m comes closest to the watch's own lap totals on clean laps
     * of the same activities.
     */
    private const val LAP_CLIMB_HYSTERESIS_M = 2.0

    /**
     * Altitude at or below this (m) is never real: the FIT altitude offset is -500 m, so a raw 0
     * ("no altitude") decodes to -500 m, and Garmin reports min elevation -500 m for such
     * activities. The lowest dry land is about -430 m.
     */
    const val ALTITUDE_SENTINEL_M = -499.0

    /**
     * An altitude change between two consecutive records larger than this slack (m) plus
     * [MAX_VERTICAL_SPEED_MPS] times the seconds between them is physically impossible for a
     * person: the watch recorded invalid altitude (seen as swings of hundreds of metres within
     * seconds).
     */
    private const val JUMP_SLACK_M = 20.0

    /** Vertical speed (m/s) no one reaches on foot, bike or skis for long; see [JUMP_SLACK_M]. */
    private const val MAX_VERTICAL_SPEED_MPS = 10.0

    /** Impossible jumps closer than this (s) belong to one invalid stretch. */
    private const val INVALID_MERGE_S = 300L

    /** Seconds dropped around an invalid stretch: the altitude drifts away and back around it. */
    private const val INVALID_PAD_S = 30L

    /**
     * A jump at least this large (m) within [UNRELIABLE_JUMP_WINDOW_S] makes the whole activity's
     * elevation unreliable. Smaller one-off jumps (a single spike at the start, a barometer
     * recalibration) only drop the samples around them.
     */
    private const val UNRELIABLE_JUMP_M = 100.0

    /** See [UNRELIABLE_JUMP_M] (s). */
    private const val UNRELIABLE_JUMP_WINDOW_S = 10L

    /** Length of a per-km split (m); splits need at least one whole split of recorded distance. */
    const val KM_SPLIT_M = 1000.0

    /** Length of a per-mile split (m), for imperial units. */
    const val MILE_SPLIT_M = 1609.344

    /** A last split shorter than this (m) is dropped as GPS noise. */
    private const val MIN_LAST_SPLIT_M = 10.0

    /** Points kept in the [ElevationProfile]. */
    private const val PROFILE_POINTS = 120

    /**
     * One decoded `record`: FIT timestamp (s), position (degrees), distance (m), altitude (m), HR
     * (bpm), speed (m/s, the watch's own, GPS or foot pod) and cadence (FIT `cadence` +
     * `fractional_cadence`: revolutions per minute, which for running and walking is strides, one
     * foot, per minute).
     */
    internal data class Sample(
        val ts: Long,
        val lat: Double?,
        val lon: Double?,
        val distance: Double?,
        val altitude: Double?,
        val hr: Int?,
        val speed: Double? = null,
        val cadence: Double? = null,
    )

    /**
     * The altitude check of an activity's records. [samples] are the records with invalid altitude
     * removed (set to null): sentinel values (at or below [ALTITUDE_SENTINEL_M]) and the stretches
     * around impossible jumps. [invalid] are the FIT time ranges (s) whose altitude was dropped.
     * [unreliable] = the watch recorded invalid altitude badly enough that the activity's elevation
     * (Garmin's gain, loss and min) cannot be trusted.
     */
    internal data class AltitudeCheck(
        val samples: List<Sample>,
        val invalid: List<LongRange>,
        val unreliable: Boolean,
    ) {
        /** Whether any dropped altitude lies inside [start]..[end] (FIT seconds). */
        fun overlaps(start: Long, end: Long): Boolean =
            invalid.any { it.first <= end && it.last >= start }
    }

    /**
     * Finds invalid altitude in [samples] (time-sorted). A sample at or below [ALTITUDE_SENTINEL_M]
     * is invalid on its own. Between the remaining samples, a change larger than [JUMP_SLACK_M] +
     * [MAX_VERTICAL_SPEED_MPS] x seconds is an impossible jump; jumps less than [INVALID_MERGE_S]
     * apart form one invalid stretch, widened by [INVALID_PAD_S] on both sides, and every altitude
     * inside it is dropped. Positions, distance and heart rate are kept.
     */
    internal fun checkAltitude(samples: List<Sample>): AltitudeCheck {
        val sentinel = samples.filter { a -> a.altitude?.let { it <= ALTITUDE_SENTINEL_M } == true }
        val valid = samples.filter { a -> a.altitude?.let { it > ALTITUDE_SENTINEL_M } == true }
        val stretches = mutableListOf<LongArray>()
        var bigJump = false
        for (i in 1 until valid.size) {
            val a = valid[i - 1]
            val b = valid[i]
            val seconds = (b.ts - a.ts).coerceAtLeast(1L)
            val delta = abs(b.altitude!! - a.altitude!!)
            if (delta <= JUMP_SLACK_M + MAX_VERTICAL_SPEED_MPS * seconds) continue
            if (delta >= UNRELIABLE_JUMP_M && seconds <= UNRELIABLE_JUMP_WINDOW_S) bigJump = true
            val last = stretches.lastOrNull()
            if (last != null && a.ts - last[1] <= INVALID_MERGE_S) {
                last[1] = b.ts
            } else {
                stretches += longArrayOf(a.ts, b.ts)
            }
        }
        val invalid = stretches.map { (it[0] - INVALID_PAD_S)..(it[1] + INVALID_PAD_S) } +
            sentinel.map { it.ts..it.ts }
        if (invalid.isEmpty()) return AltitudeCheck(samples, emptyList(), unreliable = false)
        val cleaned = samples.map { s ->
            val bad = s.altitude != null && invalid.any { s.ts in it }
            if (bad) s.copy(altitude = null) else s
        }
        val unreliable = sentinel.isNotEmpty() || bigJump
        return AltitudeCheck(cleaned, invalid.sortedBy { it.first }, unreliable)
    }

    internal fun samples(messages: List<FitParser.Message>): List<Sample> =
        messages.filter { it.global == FitRuns.MESG_RECORD }.mapNotNull { r ->
            val ts = r[FitParser.TIMESTAMP] ?: return@mapNotNull null
            val lat = r[RECORD_LAT]
            val lon = r[RECORD_LON]
            val altitudeRaw = r[RECORD_ENHANCED_ALTITUDE] ?: r[RECORD_ALTITUDE]
            Sample(
                ts = ts,
                lat = if (lat != null && lon != null) lat * SEMICIRCLE_TO_DEGREES else null,
                lon = if (lat != null && lon != null) lon * SEMICIRCLE_TO_DEGREES else null,
                distance = r[RECORD_DISTANCE]?.let { it / 100.0 },
                altitude = altitudeRaw?.let { it / 5.0 - 500.0 },
                hr = r[RECORD_HR]?.toInt()?.takeIf { it > 0 },
                speed = (r[RECORD_ENHANCED_SPEED] ?: r[RECORD_SPEED])?.let { it / 1000.0 },
                cadence = r[RECORD_CADENCE]?.let { c ->
                    c + (r[RECORD_FRACTIONAL_CADENCE]?.let { it / 128.0 } ?: 0.0)
                },
            )
        }.sortedBy { it.ts }

    /** Pool length (m) of a pool swim from `session.pool_length`; null for other sports. */
    fun poolLength(messages: List<FitParser.Message>): Double? =
        messages.firstOrNull { it.global == FitRuns.MESG_SESSION }?.get(SESSION_POOL_LENGTH)?.let {
            it /
                100.0
        }?.takeIf { it > 0.0 }

    /**
     * The FIT laps in start order, with their lengths, workout step names and track.
     *
     * A lap's window is `start_time` + `total_elapsed_time` (elapsed includes pauses, so the window
     * covers the lap's wall-clock span). The lap `timestamp` is only a fallback: some watches write
     * the session start into every lap's timestamp, which made the first lap's window empty (start
     * = end) and the others reversed. Without elapsed time, the timestamp is used when it is after
     * the start, else the next lap's start.
     *
     * [samples] should already have invalid altitude removed ([checkAltitude]); a lap that overlaps
     * one of the [altitude] check's invalid ranges gets its ascent/descent recomputed from the
     * valid samples instead of the watch's totals, which summed the invalid swings (null when the
     * lap has no valid altitude left).
     */
    internal fun laps(
        messages: List<FitParser.Message>,
        samples: List<Sample>,
        altitude: AltitudeCheck? = null,
    ): List<ActivityLap> {
        val lapMessages = messages.filter { it.global == MESG_LAP }
        if (lapMessages.isEmpty()) return emptyList()
        val steps = messages.filter { it.global == MESG_WORKOUT_STEP }.associateBy {
            (
                it[MESSAGE_INDEX]
                    ?: -1L
                ).toInt()
        }
        val lengthMessages = messages.filter { it.global == MESG_LENGTH }
        val lengthsByIndex = lengthMessages.associateBy { it[MESSAGE_INDEX]?.toInt() }
        val sorted = lapMessages.sortedBy {
            it[LAP_START_TIME] ?: it[FitParser.TIMESTAMP] ?: Long.MAX_VALUE
        }
        return sorted
            .mapIndexed { index, m ->
                val start = m[LAP_START_TIME]
                val elapsed = m[LAP_ELAPSED]?.let { it / 1000.0 }
                val nextStart = sorted.getOrNull(index + 1)?.get(LAP_START_TIME)
                val end = lapEnd(start, elapsed, m[FitParser.TIMESTAMP], nextStart)
                val stepIndex = m[LAP_WKT_STEP]?.toInt()
                val step = stepIndex?.let { steps[it] }
                val lapLengths = lapLengths(m, lengthMessages, lengthsByIndex, start, end)
                val segment = if (start != null && end != null) {
                    samples.filter { it.ts in start..end && it.lat != null && it.lon != null }
                } else {
                    emptyList()
                }
                // The watch's lap totals summed the invalid altitude: recount the valid samples.
                val recounted = if (start != null && end != null &&
                    altitude?.overlaps(start, end) == true
                ) {
                    val altitudes = samples.filter { it.ts in start..end }
                        .mapNotNull { it.altitude }
                    climb(altitudes, LAP_CLIMB_HYSTERESIS_M)
                } else {
                    null
                }
                ActivityLap(
                    number = index + 1,
                    startEpochSeconds = start?.plus(FitRuns.FIT_EPOCH_OFFSET),
                    endEpochSeconds = end?.plus(FitRuns.FIT_EPOCH_OFFSET),
                    elapsedSeconds = elapsed,
                    timerSeconds = m[LAP_TIMER]?.let { it / 1000.0 },
                    distanceMeters = m[LAP_DISTANCE]?.let { it / 100.0 },
                    avgSpeed = (m[LAP_ENHANCED_AVG_SPEED] ?: m[LAP_AVG_SPEED])?.let { it / 1000.0 },
                    maxSpeed = (m[LAP_ENHANCED_MAX_SPEED] ?: m[LAP_MAX_SPEED])?.let { it / 1000.0 },
                    avgHr = m[LAP_AVG_HR]?.toInt()?.takeIf { it > 0 },
                    maxHr = m[LAP_MAX_HR]?.toInt()?.takeIf { it > 0 },
                    ascentMeters = if (recounted != null) {
                        recounted.first
                    } else {
                        m[LAP_ASCENT]?.toInt()
                    },
                    descentMeters = if (recounted != null) {
                        recounted.second
                    } else {
                        m[LAP_DESCENT]?.toInt()
                    },
                    avgCadence = m[LAP_AVG_CADENCE]?.toInt(),
                    avgPower = m[LAP_AVG_POWER]?.toInt()?.takeIf { it > 0 },
                    calories = m[LAP_CALORIES]?.toInt(),
                    trigger = m[LAP_TRIGGER]?.toInt(),
                    intensity = (m[LAP_INTENSITY] ?: step?.get(STEP_INTENSITY))?.toInt(),
                    stepIndex = stepIndex,
                    stepName = step?.string(STEP_NAME),
                    stroke = m[LAP_SWIM_STROKE]?.toInt(),
                    lengths = lapLengths,
                    lats = segment.map { it.lat!! },
                    lons = segment.map { it.lon!! },
                )
            }
    }

    /**
     * End (FIT seconds) of a lap that starts at [start]: [start] + [elapsedSeconds] (rounded), else
     * [timestamp] when it is after [start], else [nextStart]. Null when none is known or the start
     * is unknown and no timestamp.
     */
    internal fun lapEnd(
        start: Long?,
        elapsedSeconds: Double?,
        timestamp: Long?,
        nextStart: Long?,
    ): Long? {
        if (start == null) return timestamp
        if (elapsedSeconds != null && elapsedSeconds > 0.0) {
            return start + Math.round(elapsedSeconds)
        }
        return timestamp?.takeIf { it > start } ?: nextStart?.takeIf { it > start }
    }

    /**
     * Lengths of [lap]: by `first_length_index` + `num_lengths` when the lap names them, else the lengths that
     * start inside the lap's time window. Numbered 1..n within the lap.
     */
    private fun lapLengths(
        lap: FitParser.Message,
        all: List<FitParser.Message>,
        byIndex: Map<Int?, FitParser.Message>,
        start: Long?,
        end: Long?,
    ): List<SwimLength> {
        if (all.isEmpty()) return emptyList()
        val first = lap[LAP_FIRST_LENGTH]?.toInt()
        val count = lap[LAP_NUM_LENGTHS]?.toInt()
        val picked = if (first != null && count != null && count > 0) {
            (first until first + count).mapNotNull { byIndex[it] }
        } else if (start != null && end != null) {
            all.filter { l ->
                (l[LENGTH_START_TIME] ?: l[FitParser.TIMESTAMP])?.let {
                    it in
                        start until end
                } ==
                    true
            }
        } else {
            emptyList()
        }
        return picked.mapIndexed { i, l ->
            SwimLength(
                number = i + 1,
                active = l[LENGTH_TYPE]?.toInt() != 0,
                timerSeconds = l[LENGTH_TIMER]?.let { it / 1000.0 },
                strokes = l[LENGTH_STROKES]?.toInt(),
                stroke = l[LENGTH_STROKE]?.toInt(),
            )
        }
    }

    /**
     * Splits of [splitMeters] (1,000 m per km, 1,609.344 m per mile) from the `record` distance
     * (docs/ux-activity-extras.md 2.2, "Computed from GPS"; docs/ux-units.md 4): each split ends
     * where the distance crosses the next whole split (time interpolated between records). The
     * last, shorter split is kept as its own row unless it is under 10 m. Time is elapsed time
     * (pauses included). Empty when the records cover less than one split.
     */
    internal fun splits(samples: List<Sample>, splitMeters: Double): List<ActivityLap> {
        val withDistance = samples.filter { it.distance != null }
        val total = withDistance.lastOrNull()?.distance ?: return emptyList()
        if (total < splitMeters) return emptyList()
        // Boundary times (FIT seconds, fractional) at 0, 1000, 2000, ... and the end.
        val boundaries =
            mutableListOf(
                withDistance.first().ts.toDouble() to (withDistance.first().distance ?: 0.0),
            )
        var nextKm = splitMeters
        for (i in 1 until withDistance.size) {
            val a = withDistance[i - 1]
            val b = withDistance[i]
            val da = a.distance!!
            val db = b.distance!!
            while (db >= nextKm && da < nextKm) {
                val f = if (db > da) (nextKm - da) / (db - da) else 0.0
                boundaries += (a.ts + f * (b.ts - a.ts)) to nextKm
                nextKm += splitMeters
            }
        }
        val last = withDistance.last()
        if (total - boundaries.last().second >=
            MIN_LAST_SPLIT_M
        ) {
            boundaries += last.ts.toDouble() to total
        }
        return boundaries.zipWithNext().mapIndexed { index, (from, to) ->
            val (t0, d0) = from
            val (t1, d1) = to
            val inside = samples.filter { it.ts >= t0 && it.ts <= t1 }
            val hr = inside.mapNotNull { it.hr }
            val (ascent, descent) = climb(inside.mapNotNull { it.altitude })
            val positioned = inside.filter { it.lat != null && it.lon != null }
            val seconds = t1 - t0
            val distance = d1 - d0
            ActivityLap(
                number = index + 1,
                startEpochSeconds = Math.round(t0) + FitRuns.FIT_EPOCH_OFFSET,
                endEpochSeconds = Math.round(t1) + FitRuns.FIT_EPOCH_OFFSET,
                elapsedSeconds = seconds,
                timerSeconds = seconds,
                distanceMeters = distance,
                avgSpeed = if (seconds > 0.0) distance / seconds else null,
                avgHr = hr.takeIf { it.isNotEmpty() }?.let { Math.round(it.average()).toInt() },
                maxHr = hr.maxOrNull(),
                ascentMeters = ascent,
                descentMeters = descent,
                lats = positioned.map { it.lat!! },
                lons = positioned.map { it.lon!! },
            )
        }
    }

    /**
     * Total ascent and descent (m, rounded) of an altitude series, ignoring changes under
     * [hysteresis] (m). Null for fewer than 2 altitudes.
     */
    internal fun climb(
        altitudes: List<Double>,
        hysteresis: Double = ELEVATION_HYSTERESIS_M,
    ): Pair<Int?, Int?> {
        if (altitudes.size < 2) return null to null
        var anchor = altitudes.first()
        var up = 0.0
        var down = 0.0
        for (a in altitudes.drop(1)) {
            val delta = a - anchor
            if (abs(delta) >= hysteresis) {
                if (delta > 0) up += delta else down -= delta
                anchor = a
            }
        }
        return Math.round(up).toInt() to Math.round(down).toInt()
    }

    /** Altitude against distance, evenly thinned to at most [PROFILE_POINTS] points; null without altitude. */
    internal fun elevationProfile(samples: List<Sample>): ElevationProfile? {
        val points = samples.filter { it.distance != null && it.altitude != null }
        if (points.size < 2) return null
        val step = maxOf(1, (points.size + PROFILE_POINTS - 1) / PROFILE_POINTS)
        val kept = points.filterIndexed { i, _ -> i % step == 0 || i == points.lastIndex }
        val profile = ElevationProfile(kept.map { it.distance!! }, kept.map { it.altitude!! })
        return profile.takeIf { it.isUsable }
    }
}
