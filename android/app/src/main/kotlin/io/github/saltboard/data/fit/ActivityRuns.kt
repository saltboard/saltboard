// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.json.GarminJson
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
    val version: Int = FORMAT_VERSION,
) {
    val count: Int get() = runs.size

    /** The run with the longest distance (Garmin's "Longest run"). */
    val longest: ActivityRun? get() = runs.filter { (it.distanceMeters ?: 0.0) > 0.0 }.maxByOrNull {
        it.distanceMeters
            ?: 0.0
    }

    companion object {
        /**
         * Version of the cached JSON shape and extraction rules. Bump it on any change, so cache
         * files of another version are rebuilt from the FIT file instead of decoded.
         */
        const val FORMAT_VERSION = 7

        /**
         * Cache format: like [GarminJson] but writing default values too. [GarminJson] skips defaults,
         * and [version] is always the default, so without this it would never reach the file and
         * [decodeCache] could not tell versions apart.
         */
        private val CacheJson = Json(GarminJson) { encodeDefaults = true }

        /** JSON for the on-disk cache; always carries [version]. */
        fun encodeCache(runs: ActivityRuns): String = CacheJson.encodeToString(serializer(), runs)

        /** Cached runs, or null when [text] is not valid or was written by another [FORMAT_VERSION] (or none). */
        fun decodeCache(text: String): ActivityRuns? {
            val obj =
                runCatching { CacheJson.parseToJsonElement(text).jsonObject }.getOrNull()
                    ?: return null
            val version = runCatching { obj["version"]?.jsonPrimitive?.intOrNull }.getOrNull()
            if (version != FORMAT_VERSION) return null
            return runCatching { CacheJson.decodeFromJsonElement(serializer(), obj) }.getOrNull()
        }
    }
}

object FitRuns {
    const val MESG_SESSION = 18
    const val MESG_RECORD = 20
    const val MESG_SPLIT = 312
    const val MESG_SPLIT_SUMMARY = 313

    /** Seconds between the Unix epoch and the FIT epoch (1989-12-31T00:00:00Z). */
    const val FIT_EPOCH_OFFSET = 631_065_600L

    /**
     * FIT `split_type` values that mark an active "run" segment (FIT profile `split_type`):
     * surf_active 11, windsurf_active 23, ski_run_split 30. Interval/climb splits of workouts are not runs.
     */
    val ACTIVE_SPLIT_TYPES = setOf(11, 23, 30)

    private const val SEMICIRCLE_TO_DEGREES = 180.0 / 2147483648.0

    /** Every message type [fromMessages] reads. */
    private val WANTED = setOf(
        FitDevices.MESG_FILE_ID,
        FitDevices.MESG_DEVICE_INFO,
        MESG_SESSION,
        MESG_RECORD,
        MESG_SPLIT,
        MESG_SPLIT_SUMMARY,
        FitLaps.MESG_LAP,
        FitLaps.MESG_LENGTH,
        FitLaps.MESG_WORKOUT_STEP,
    ) + FitStreams.MESSAGES + FitHrZones.MESSAGES

    /**
     * Extracts runs, laps, per-km splits, the elevation profile and the recording device from FIT bytes
     * (one pass; records are needed for the tracks, heart rate and computed splits).
     */
    fun fromFit(bytes: ByteArray): ActivityRuns =
        fromMessages(FitParser(WANTED, FitHrZones.ARRAYS).parse(bytes))

    private fun isActiveSplit(m: FitParser.Message): Boolean =
        m.global == MESG_SPLIT && m[0]?.let { it.toInt() in ACTIVE_SPLIT_TYPES } == true

    fun fromMessages(messages: List<FitParser.Message>): ActivityRuns {
        // Invalid altitude is dropped before laps, splits and the profile use it.
        val altitude = FitLaps.checkAltitude(FitLaps.samples(messages))
        val samples = altitude.samples
        val laps = FitLaps.laps(messages, samples, altitude)
        val pauses = FitStreams.pauses(messages)
        // Splits only when the watch recorded no laps of its own; both lengths, so the units
        // setting can change without downloading the file again.
        val computeSplits = laps.size < 2
        fun splits(length: Double) =
            if (computeSplits) FitLaps.splits(samples, length) else emptyList()
        val base = ActivityRuns(
            device = FitDevices.fromMessages(messages),
            laps = laps,
            kmSplits = splits(FitLaps.KM_SPLIT_M),
            mileSplits = splits(FitLaps.MILE_SPLIT_M),
            poolLengthMeters = FitLaps.poolLength(messages),
            elevation = FitLaps.elevationProfile(samples),
            altitudeUnreliable = altitude.unreliable,
            streams = FitStreams.build(samples, pauses),
            hrZones = FitHrZones.fromMessages(messages, samples, pauses),
        )
        return withRuns(base, messages)
    }

    /** [base] plus the runs (active splits) and their summary; [base] unchanged when there are none. */
    private fun withRuns(base: ActivityRuns, messages: List<FitParser.Message>): ActivityRuns {
        val splits = messages.filter { isActiveSplit(it) }
        if (splits.isEmpty()) return base
        val splitType = splits.first()[0]?.toInt()
        val summary = messages.firstOrNull { m ->
            m.global == MESG_SPLIT_SUMMARY &&
                m[0]?.toInt() == splitType
        }

        // Positions of the records, by FIT timestamp.
        val records = messages.filter { it.global == MESG_RECORD }.mapNotNull { r ->
            val ts = r[FitParser.TIMESTAMP] ?: return@mapNotNull null
            val lat = r[0] ?: return@mapNotNull null
            val lon = r[1] ?: return@mapNotNull null
            Triple(ts, lat * SEMICIRCLE_TO_DEGREES, lon * SEMICIRCLE_TO_DEGREES)
        }.sortedBy { it.first }

        // Heart rate of every record (positions not required), by FIT timestamp.
        val heartRates = messages.filter { it.global == MESG_RECORD }.mapNotNull { r ->
            val ts = r[FitParser.TIMESTAMP] ?: return@mapNotNull null
            val hr = r[3]?.takeIf { it > 0 } ?: return@mapNotNull null
            ts to hr.toInt()
        }

        val runs = splits.sortedBy { it[9] ?: Long.MAX_VALUE }.mapIndexed { index, s ->
            val start = s[9]
            val elapsed = s[1]?.let { it / 1000.0 }
            val end =
                s[27] ?: if (start != null && elapsed != null) start + elapsed.toLong() else null
            val segment = if (start != null &&
                end != null
            ) {
                records.filter { it.first in start..end }
            } else {
                emptyList()
            }
            val hr = if (start != null &&
                end != null
            ) {
                heartRates.filter { it.first in start..end }.map { it.second }
            } else {
                emptyList()
            }
            ActivityRun(
                number = index + 1,
                startEpochSeconds = start?.plus(FIT_EPOCH_OFFSET),
                endEpochSeconds = end?.plus(FIT_EPOCH_OFFSET),
                elapsedSeconds = elapsed,
                timerSeconds = s[2]?.let { it / 1000.0 },
                distanceMeters = s[3]?.let { it / 100.0 },
                avgSpeed = s[4]?.let { it / 1000.0 },
                maxSpeed = s[25]?.let { it / 1000.0 },
                calories = s[28]?.toInt(),
                avgHr = hr.takeIf { it.isNotEmpty() }?.average(),
                maxHr = hr.maxOrNull(),
                lats = segment.map { it.second },
                lons = segment.map { it.third },
            )
        }
        return base.copy(
            runs = runs,
            splitType = splitType,
            activeSeconds =
                summary?.get(4)?.let { it / 1000.0 } ?: runs.sumOf { it.durationSeconds ?: 0.0 },
            maxSpeed =
                summary?.get(7)?.let { it / 1000.0 } ?: runs.mapNotNull { it.maxSpeed }.maxOrNull(),
        )
    }

    /**
     * The FIT bytes of a download: Garmin serves a zip with one `.fit` entry; a bare FIT file is accepted too.
     * Null when no FIT content is found.
     */
    fun fitBytes(download: ByteArray): ByteArray? {
        if (download.size >= 12 &&
            String(download, 8, 4, Charsets.US_ASCII) == ".FIT"
        ) {
            return download
        }
        if (download.size < 4 || download[0] != 'P'.code.toByte() ||
            download[1] != 'K'.code.toByte()
        ) {
            return null
        }
        ZipInputStream(ByteArrayInputStream(download)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory &&
                    entry.name.lowercase().endsWith(".fit")
                ) {
                    return zip.readBytes()
                }
            }
        }
        return null
    }
}
