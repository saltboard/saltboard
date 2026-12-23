// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import io.github.saltboard.core.ui.chart.ChartPart
import io.github.saltboard.core.ui.chart.ChartPause
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.repository.SessionLoad
import java.time.ZoneOffset

/** The heart rate of one session: parallel lists of the time (Unix epoch s) and bpm. */
data class PartHeartRate(
    val epochSeconds: List<Double> = emptyList(),
    val bpm: List<Double> = emptyList(),
) {
    val isEmpty: Boolean get() = bpm.size < 2

    companion object {
        /** The details' heart rate, else the FIT file's; nothing without either. */
        fun of(session: SessionLoad.Ready?): PartHeartRate {
            val details = session?.details
                ?.xy(ActivityDetails.KEY_TIMESTAMP, ActivityDetails.KEY_HEART_RATE).orEmpty()
                .filter { (_, bpm) -> bpm > 0.0 }
                .sortedBy { (millis, _) -> millis }
            if (details.size >= 2) {
                return PartHeartRate(details.map { it.first / 1_000 }, details.map { it.second })
            }
            val streams = session?.fit?.streams ?: return PartHeartRate()
            val points = streams.seconds.zip(streams.heartRate).mapNotNull { (second, bpm) ->
                bpm?.takeIf { it > 0 }?.let { second.toDouble() to it.toDouble() }
            }
            return PartHeartRate(
                points.map { streams.startEpochSeconds + it.first },
                points.map { it.second },
            )
        }
    }
}

/**
 * The heart rate over the clock time: the [parts] (x in minutes from the first start), the
 * [pauses] between them and the [length] of the axis (minutes).
 */
data class JoinedHeartRate(
    val parts: List<ChartPart>,
    val pauses: List<ChartPause>,
    val length: Double,
)

/**
 * [parts] on one time axis, true to scale, except that a break is never drawn longer than the
 * longest part: sessions joined by hand can be hours apart. Null without heart rate, or without
 * the times to place it.
 */
fun joinedHeartRate(parts: List<JoinedPart>): JoinedHeartRate? {
    val timed = parts.withIndex().mapNotNull { (i, part) -> part.span?.let { Triple(i, part, it) } }
    if (timed.all { (_, part, _) -> part.heartRate.isEmpty }) return null
    val longest = timed.maxOf { (_, _, span) -> span.elapsedSeconds }
    val placed = mutableListOf<ChartPart>()
    val pauses = mutableListOf<ChartPause>()
    var end = 0.0
    timed.forEachIndexed { n, (index, part, span) ->
        val pause = if (n == 0) 0.0 else timed[n - 1].third.breakBefore(span)
        val from = end + pause.coerceAtMost(longest) / SECONDS_PER_MINUTE
        if (n > 0 && pause > 0.0) pauses += ChartPause(end..from, pause)
        val to = from + span.elapsedSeconds / SECONDS_PER_MINUTE
        val start = span.start.toEpochSecond(ZoneOffset.UTC)
        val x = part.heartRate.epochSeconds.map { from + (it - start) / SECONDS_PER_MINUTE }
        val inside = x.indices.filter { x[it] in from..to }
        placed += ChartPart(
            index = index,
            range = from..to,
            x = inside.map { x[it] },
            y = inside.map { part.heartRate.bpm[it] },
        )
        end = to
    }
    return JoinedHeartRate(placed, pauses, end).takeIf { placed.any { it.y.isNotEmpty() } }
}

private const val SECONDS_PER_MINUTE = 60.0
