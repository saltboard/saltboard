// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary

/**
 * The numbers of one session, or of an outing's sessions together ([outingTotals]). Units: seconds,
 * meters, m/s, bpm, kcal. Null means Garmin gave no value, which is not the same as zero.
 */
data class SessionNumbers(
    val durationSeconds: Double? = null,
    /** The part of [durationSeconds] in motion; the distance over it is [averageSpeedMps]. */
    val movingSeconds: Double? = null,
    val distanceMeters: Double? = null,
    /** The average speed of the activity ([ActivitySummary.averageSpeedMps]). */
    val averageSpeedMps: Double? = null,
    val maxSpeedMps: Double? = null,
    val averageHr: Double? = null,
    val maxHr: Double? = null,
    val elevationGainMeters: Double? = null,
    val calories: Double? = null,
    /** Waves (runs) in the FIT file; 0 when it holds none, null without a file. */
    val waves: Int? = null,
    val longestWaveMeters: Double? = null,
    /** How long the longest wave took. */
    val longestWaveSeconds: Double? = null,
    /** Time on the wave: the active seconds of the FIT file. */
    val activeSeconds: Double? = null,
)

/**
 * The numbers of [activity]; [fit] adds the waves. Never an elevation the watch recorded wrongly
 * ([ActivitySummary.elevationUnreliable], [ActivityRuns.altitudeUnreliable]).
 */
fun sessionNumbers(activity: Activity, fit: ActivityRuns?): SessionNumbers {
    val s = activity.summaryDTO ?: ActivitySummary()
    val waves = fit?.runs?.size
    // With waves the speed is the best one on a wave, not of the boat ride between them.
    val waveSpeed = fit?.maxSpeed?.takeIf { it > 0.0 && (waves ?: 0) > 0 }
    return SessionNumbers(
        durationSeconds = s.duration,
        movingSeconds = s.movingDuration?.takeIf { it > 0.0 },
        distanceMeters = s.distance,
        averageSpeedMps = s.averageSpeedMps,
        maxSpeedMps = waveSpeed ?: s.maxSpeed,
        averageHr = s.averageHR,
        maxHr = s.maxHR,
        elevationGainMeters = s.elevationGain?.takeIf {
            !s.elevationUnreliable && fit?.altitudeUnreliable != true
        },
        calories = s.calories,
        waves = waves,
        longestWaveMeters = fit?.longest?.distanceMeters,
        longestWaveSeconds = fit?.longest?.durationSeconds,
        activeSeconds = fit?.activeSeconds,
    )
}

/** The numbers a list knows of an activity: no waves, and the top speed of the whole recording. */
val ActivityListItem.numbers: SessionNumbers
    get() = SessionNumbers(
        durationSeconds = duration,
        movingSeconds = movingDuration?.takeIf { it > 0.0 },
        distanceMeters = distance,
        averageSpeedMps = averageSpeedMps,
        maxSpeedMps = maxSpeed,
        averageHr = averageHR,
        maxHr = maxHR,
        calories = calories,
    )

/**
 * The totals of an outing recorded as [parts]. A sum exists only when every part has the value, so
 * a missing one never passes as a smaller total. The average heart rate is weighted by duration
 * over the parts that have one, the average speed is the whole distance over the whole moving time,
 * and maxima are the best of the parts. When there are waves, the speed is the best one on a wave:
 * a part without any holds only the ride in the boat.
 */
fun outingTotals(parts: List<SessionNumbers>): SessionNumbers {
    val waves = waveTotal(parts)
    val riding = parts.filter { rides(it, waves) }
    val longest = parts.maxByOrNull { it.longestWaveMeters ?: 0.0 }
    return SessionNumbers(
        durationSeconds = parts.sumOrNull { it.durationSeconds },
        movingSeconds = parts.sumOrNull { it.movingSeconds },
        distanceMeters = parts.sumOrNull { it.distanceMeters },
        averageSpeedMps = averageSpeed(parts),
        maxSpeedMps = riding.mapNotNull { it.maxSpeedMps }.maxOrNull(),
        averageHr = averageHr(parts),
        maxHr = parts.mapNotNull { it.maxHr }.maxOrNull(),
        elevationGainMeters = parts.sumOrNull { it.elevationGainMeters },
        calories = parts.sumOrNull { it.calories },
        waves = waves,
        longestWaveMeters = longest?.longestWaveMeters,
        longestWaveSeconds = longest?.takeIf { it.longestWaveMeters != null }?.longestWaveSeconds,
        activeSeconds = riding.sumOrNull { it.activeSeconds },
    )
}

/** The parts (by index) that the best values of [outingTotals] come from; null without a value. */
data class OutingBests(val maxSpeed: Int?, val maxHr: Int?, val longestWave: Int?)

/** Where the maxima of [outingTotals] come from; the first of several parts with the same value. */
fun outingBests(parts: List<SessionNumbers>): OutingBests {
    val waves = waveTotal(parts)
    fun best(value: (SessionNumbers) -> Double?): Int? =
        parts.indices.filter { value(parts[it]) != null }.maxByOrNull { value(parts[it]) ?: 0.0 }
    return OutingBests(
        maxSpeed = best { part -> part.maxSpeedMps.takeIf { rides(part, waves) } },
        maxHr = best { it.maxHr },
        longestWave = best { it.longestWaveMeters },
    )
}

private fun waveTotal(parts: List<SessionNumbers>): Int? =
    parts.sumOrNull { it.waves?.toDouble() }?.toInt()

/** Whether [part] counts for the speed of an outing with [waves]: with waves, only one with some. */
private fun rides(part: SessionNumbers, waves: Int?): Boolean =
    (waves ?: 0) == 0 || (part.waves ?: 0) > 0

/** The sum of [value] over every element; null when one has none, or without elements. */
private fun List<SessionNumbers>.sumOrNull(value: (SessionNumbers) -> Double?): Double? {
    val values = mapNotNull(value)
    return if (values.isEmpty() || values.size < size) null else values.sum()
}

private fun averageHr(parts: List<SessionNumbers>): Double? {
    val measured = parts.mapNotNull { part ->
        val seconds = part.durationSeconds?.takeIf { it > 0.0 } ?: return@mapNotNull null
        part.averageHr?.takeIf { it > 0.0 }?.let { it to seconds }
    }
    if (measured.isEmpty()) return null
    return measured.sumOf { (hr, seconds) -> hr * seconds } / measured.sumOf { it.second }
}

/** Distance and speed give each part's moving time, which Garmin does not always send. */
private fun averageSpeed(parts: List<SessionNumbers>): Double? {
    var meters = 0.0
    var seconds = 0.0
    for (part in parts) {
        val distance = part.distanceMeters?.takeIf { it > 0.0 } ?: return null
        val speed = part.averageSpeedMps?.takeIf { it > 0.0 } ?: return null
        meters += distance
        seconds += distance / speed
    }
    return if (seconds > 0.0) meters / seconds else null
}
