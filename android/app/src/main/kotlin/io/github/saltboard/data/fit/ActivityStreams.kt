// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/**
 * The activity's per-second `record` stream, cleaned and thinned for the activity charts
 * (docs/ux-activity-extras.md 5): pace or speed, elevation, heart rate and cadence. The Personal
 * API has no such streams; the FIT file has.
 *
 * Parallel lists, one entry per point; a null is "no value here" (never zero). Points are
 * [stepSeconds] apart in wall-clock time; paused stretches (the watch's timer stopped, or no
 * records for more than [FitStreams.MAX_GAP_S]) have no points, so a time axis shows them as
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
}

/**
 * Builds [ActivityStreams] from the FIT records and timer events: pauses, spike removal,
 * resampling and smoothing. Every step is a pure function, unit-tested on synthetic data.
 */
object FitStreams {
    const val MESG_EVENT = 21

    // event fields and values (FIT profile `event`, `event_type`)
    private const val EVENT_EVENT = 0
    private const val EVENT_TYPE = 1
    private const val EVENT_TIMER = 0L
    private const val EVENT_TYPE_START = 0L
    private val EVENT_TYPES_STOP = setOf(1L, 4L, 8L, 9L)

    /** At most this many points are kept (a 2 h run at 1 s becomes 500 points of 15 s). */
    const val MAX_POINTS = 500

    /** No records for longer than this (s) is a pause (auto pause, signal loss). */
    const val MAX_GAP_S = 10L

    /**
     * Speeds above this (m/s, 162 km/h) are never real for anything the watch records under its
     * own power, nor for a wakeboat: a GPS jump.
     */
    const val MAX_SPEED_MPS = 45.0

    /** Half-window (samples) of the spike filter on the 1 s speed. */
    private const val SPIKE_RADIUS = 5

    /** A sample further than this many robust deviations from its neighbours' median is a spike. */
    private const val SPIKE_SIGMAS = 3.0

    /** ... and further than this (m/s) in absolute terms, so steady speeds keep their small noise. */
    private const val SPIKE_MIN_DELTA_MPS = 1.0

    /** Smoothing half-windows (s) after resampling. */
    private const val SPEED_SMOOTH_S = 10
    private const val ALTITUDE_SMOOTH_S = 5
    private const val CADENCE_SMOOTH_S = 5

    /** Every message type [fromMessages] reads besides the records. */
    val MESSAGES = setOf(MESG_EVENT)

    /**
     * Timer pauses (FIT seconds, exclusive of both ends): each timer stop to the next timer start.
     * A stop without a later start (the end of the activity) is not a pause.
     */
    internal fun pauses(messages: List<FitParser.Message>): List<LongRange> {
        val events = messages
            .filter { it.global == MESG_EVENT && it[EVENT_EVENT] == EVENT_TIMER }
            .mapNotNull { m ->
                val ts = m[FitParser.TIMESTAMP] ?: return@mapNotNull null
                ts to (m[EVENT_TYPE] ?: return@mapNotNull null)
            }
            .sortedBy { it.first }
        val out = mutableListOf<LongRange>()
        var stoppedAt: Long? = null
        for ((ts, type) in events) {
            when {
                type in EVENT_TYPES_STOP -> if (stoppedAt == null) stoppedAt = ts

                type == EVENT_TYPE_START -> {
                    stoppedAt?.let { if (ts > it) out += it..ts }
                    stoppedAt = null
                }
            }
        }
        return out
    }

    /**
     * The streams of time-sorted [samples] with [pauses] cut out: speed spikes removed at 1 s,
     * then averaged into points of [stepFor] seconds, then smoothed. Null below 2 points.
     */
    internal fun build(samples: List<FitLaps.Sample>, pauses: List<LongRange>): ActivityStreams? {
        val moving = samples
            .distinctBy { it.ts }
            .filter { s -> pauses.none { s.ts > it.first && s.ts < it.last } }
        if (moving.size < 2) return null
        val t0 = moving.first().ts
        val speeds = removeSpikes(rawSpeeds(moving))
        val step = stepFor(moving.last().ts - t0)
        val buckets = moving.indices.groupBy { ((moving[it].ts - t0) / step).toInt() }.toSortedMap()
        val seconds = mutableListOf<Int>()
        val distance = mutableListOf<Double?>()
        val speed = mutableListOf<Double?>()
        val altitude = mutableListOf<Double?>()
        val hr = mutableListOf<Int?>()
        val cadence = mutableListOf<Double?>()
        for ((_, indices) in buckets) {
            seconds += (indices.map { moving[it].ts - t0 }.average()).roundToInt()
            distance += indices.mapNotNull { moving[it].distance }.maxOrNull()
            speed += indices.mapNotNull { speeds[it] }.averageOrNull()
            altitude += indices.mapNotNull { moving[it].altitude }.averageOrNull()
            hr += indices.mapNotNull { moving[it].hr }.map { it.toDouble() }.averageOrNull()
                ?.roundToInt()
            // Cadence 0 is "standing still", not a value to average in.
            cadence += indices.mapNotNull { moving[it].cadence?.takeIf { c -> c > 0.0 } }
                .averageOrNull()
        }
        if (seconds.size < 2) return null
        val gap = (MAX_GAP_S + step).toInt()
        return ActivityStreams(
            startEpochSeconds = t0 + FitRuns.FIT_EPOCH_OFFSET,
            stepSeconds = step,
            seconds = seconds,
            distanceMeters = distance.map { it?.round(1) },
            speedMps = smooth(speed, seconds, SPEED_SMOOTH_S, gap).map { it?.round(3) },
            altitudeMeters = smooth(altitude, seconds, ALTITUDE_SMOOTH_S, gap).map { it?.round(1) },
            heartRate = hr,
            cadence = smooth(cadence, seconds, CADENCE_SMOOTH_S, gap).map { it?.round(1) },
        )
    }

    /** Seconds per point so that [durationSeconds] gives at most [MAX_POINTS] points (at least 1). */
    internal fun stepFor(durationSeconds: Long): Int =
        maxOf(1, ceil((durationSeconds + 1).toDouble() / MAX_POINTS).toInt())

    /**
     * Speed (m/s) of each sample: the watch's own when recorded, else the distance change since
     * the previous sample over at most [MAX_GAP_S]. Null when neither is known or above
     * [MAX_SPEED_MPS].
     */
    internal fun rawSpeeds(samples: List<FitLaps.Sample>): List<Double?> =
        samples.mapIndexed { i, s ->
            val derived = if (i > 0) {
                val p = samples[i - 1]
                val dt = s.ts - p.ts
                val d0 = p.distance
                val d1 = s.distance
                if (dt in 1..MAX_GAP_S && d0 != null && d1 != null &&
                    d1 >= d0
                ) {
                    (d1 - d0) / dt
                } else {
                    null
                }
            } else {
                null
            }
            (s.speed ?: derived)?.takeIf { it in 0.0..MAX_SPEED_MPS }
        }

    /**
     * A Hampel filter: each value further than [SPIKE_SIGMAS] robust standard deviations (1.4826
     * x the median absolute deviation) and more than [SPIKE_MIN_DELTA_MPS] from the median of its
     * ±[radius] neighbours is replaced by that median. Nulls stay null and are not neighbours.
     */
    internal fun removeSpikes(values: List<Double?>, radius: Int = SPIKE_RADIUS): List<Double?> =
        values.mapIndexed { i, v ->
            if (v == null) return@mapIndexed null
            val window = (maxOf(0, i - radius)..minOf(values.lastIndex, i + radius))
                .mapNotNull { values[it] }
            if (window.size < 3) return@mapIndexed v
            val median = window.median()
            val mad = window.map { abs(it - median) }.median() * 1.4826
            val delta = abs(v - median)
            if (delta > SPIKE_MIN_DELTA_MPS && delta > SPIKE_SIGMAS * mad) median else v
        }

    /**
     * Centred moving average of [values] over ±[radiusSeconds] of [seconds], never across a
     * break of more than [maxGapSeconds] (a pause) and never into a null (no value stays no
     * value).
     */
    internal fun smooth(
        values: List<Double?>,
        seconds: List<Int>,
        radiusSeconds: Int,
        maxGapSeconds: Int,
    ): List<Double?> {
        // Segment number of each point: a new segment after every long break.
        val segment = IntArray(seconds.size)
        for (i in 1 until seconds.size) {
            segment[i] = segment[i - 1] + if (seconds[i] - seconds[i - 1] > maxGapSeconds) 1 else 0
        }
        return values.mapIndexed { i, v ->
            if (v == null) return@mapIndexed null
            var sum = 0.0
            var n = 0
            var j = i
            while (j >= 0 && segment[j] == segment[i] && seconds[i] - seconds[j] <= radiusSeconds) {
                values[j]?.let {
                    sum += it
                    n++
                }
                j--
            }
            j = i + 1
            while (j < values.size && segment[j] == segment[i] &&
                seconds[j] - seconds[i] <= radiusSeconds
            ) {
                values[j]?.let {
                    sum += it
                    n++
                }
                j++
            }
            sum / n
        }
    }

    private fun List<Double>.averageOrNull(): Double? = if (isEmpty()) null else average()

    private fun List<Double>.median(): Double {
        val sorted = sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    private fun Double.round(digits: Int): Double {
        val f = Math.pow(10.0, digits.toDouble())
        return Math.round(this * f) / f
    }
}
