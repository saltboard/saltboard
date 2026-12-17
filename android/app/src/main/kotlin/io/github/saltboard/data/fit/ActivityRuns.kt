// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.GeoPoint
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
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
         * files of another version are rebuilt from the FIT file instead of decoded.
         */
        const val FORMAT_VERSION = 8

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
        val track = track(samples)
        val withTrack = base.copy(
            trackLats = track.map { it.first },
            trackLons = track.map { it.second },
        )
        return withRuns(withTrack, messages)
    }

    /** The most points kept in [ActivityRuns.trackLats]: enough for a smooth line at any zoom. */
    const val MAX_TRACK_POINTS = 2_000

    /**
     * The track of time-sorted [samples]: every sample with a valid position (latitude within
     * ±90°, longitude within ±180°), evenly thinned to at most [MAX_TRACK_POINTS] with the first
     * and last point kept.
     */
    internal fun track(samples: List<FitLaps.Sample>): List<Pair<Double, Double>> {
        val points = samples.sortedBy { it.ts }.mapNotNull { s ->
            val lat = s.lat ?: return@mapNotNull null
            val lon = s.lon ?: return@mapNotNull null
            if (lat in -90.0..90.0 && lon in -180.0..180.0) lat to lon else null
        }
        if (points.size <= MAX_TRACK_POINTS) return points
        val last = points.lastIndex
        return (0 until MAX_TRACK_POINTS).map { i ->
            points[Math.round(i.toDouble() * last / (MAX_TRACK_POINTS - 1)).toInt()]
        }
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
     * The FIT bytes of a [download]: Garmin serves a zip with one `.fit` entry; a bare FIT file is
     * accepted too. Null when no FIT content is found or the download breaks a limit of
     * [FitLimits]: FIT content over [FitLimits.MAX_FIT_BYTES] (decompressed, so a ZIP bomb stops
     * there), more than [FitLimits.MAX_ZIP_ENTRIES] entries, more than [FitLimits.MAX_FIT_BYTES]
     * decompressed in the entries before the `.fit` one, an entry name that leaves its folder
     * (`../`, an absolute path), or a damaged zip. Nothing is ever written to disk from the zip.
     */
    fun fitBytes(download: InputStream): ByteArray? = try {
        val input = BufferedInputStream(download)
        input.mark(FIT_HEADER_BYTES)
        val header = input.readNBytesCompat(FIT_HEADER_BYTES)
        input.reset()
        when {
            header.size == FIT_HEADER_BYTES &&
                String(header, 8, 4, Charsets.US_ASCII) == ".FIT" ->
                readAtMost(input, FitLimits.MAX_FIT_BYTES)

            header.size >= 2 && header[0] == 'P'.code.toByte() &&
                header[1] == 'K'.code.toByte() -> fitEntry(ZipInputStream(input))

            else -> null
        }
    } catch (ignored: IOException) {
        // Damaged zip, or a name Android's zip path check refuses: not a file the app can read.
        null
    }

    /**
     * The first `.fit` entry of [zip] within the limits of [fitBytes]. [zip] is left open: it
     * wraps the caller's stream, which the caller closes.
     */
    private fun fitEntry(zip: ZipInputStream): ByteArray? {
        var entries = 0
        var skipped = 0L
        while (true) {
            val entry = zip.nextEntry ?: return null
            if (++entries > FitLimits.MAX_ZIP_ENTRIES || !isSafeEntryName(entry.name)) return null
            if (!entry.isDirectory && entry.name.lowercase().endsWith(".fit")) {
                return if (entry.size > FitLimits.MAX_FIT_BYTES) {
                    null
                } else {
                    readAtMost(zip, FitLimits.MAX_FIT_BYTES)
                }
            }
            // Read through the other entries counted, so they cannot inflate without limit.
            skipped += drain(zip, FitLimits.MAX_FIT_BYTES - skipped + 1)
            if (skipped > FitLimits.MAX_FIT_BYTES) return null
        }
    }

    /**
     * False for a zip entry name that would leave the folder it is unpacked into: a `..` part, a
     * leading `/` or `\`, a drive letter, or a NUL character.
     */
    internal fun isSafeEntryName(name: String): Boolean {
        if (name.isEmpty() || name.startsWith('/') || name.startsWith('\\')) return false
        if ('\u0000' in name || (name.length >= 2 && name[1] == ':')) return false
        return name.split('/', '\\').none { it == ".." }
    }

    /** All of [input] if it is at most [limit] bytes long, else null (the rest is not read). */
    private fun readAtMost(input: InputStream, limit: Long): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return out.toByteArray()
            if (out.size() + read.toLong() > limit) return null
            out.write(buffer, 0, read)
        }
    }

    /** Reads and drops at most [limit] bytes of [input]; the number of bytes read. */
    private fun drain(input: InputStream, limit: Long): Long {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (total < limit) {
            val read = input.read(buffer, 0, minOf(buffer.size.toLong(), limit - total).toInt())
            if (read < 0) break
            total += read
        }
        return total
    }

    /** Up to [n] bytes, fewer only at the end of the stream (readNBytes needs API 33). */
    private fun InputStream.readNBytesCompat(n: Int): ByteArray {
        val bytes = ByteArray(n)
        var filled = 0
        while (filled < n) {
            val read = read(bytes, filled, n - filled)
            if (read < 0) break
            filled += read
        }
        return bytes.copyOf(filled)
    }

    /** A FIT file header: its bytes 8 to 11 are `.FIT`. */
    private const val FIT_HEADER_BYTES = 12
}
