// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.DailySleep
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * When a person usually sleeps: the circular medians of the local [start] and [end] times and
 * [variationMinutes], the standard deviation of the sleep midpoint in minutes, rounded to 5.
 */
data class UsualSleepTimes(val start: LocalTime, val end: LocalTime, val variationMinutes: Int)

/**
 * Sleep regularity of a set of nights (docs/health.md §2, "Sleep timing"): usual bed and wake
 * times across midnight and how much the sleep midpoint varies. No direction and no judgement.
 * Shared by the Week/Month Sleep card and the Snapshot Sleep card; unit-tested in
 * SleepRegularityTest.
 */
object SleepRegularity {
    /** Nights a week (or 7-day window) needs before its usual times are shown. */
    const val WEEK_MIN_NIGHTS = 5

    /** Nights a month (or 30-day window) needs before its usual times are shown. */
    const val MONTH_MIN_NIGHTS = 15

    /** Nights a period of [periodDays] days needs: a week's rule up to 7 days, else a month's. */
    fun minNights(periodDays: Int): Int =
        if (periodDays <= WEEK_DAYS) WEEK_MIN_NIGHTS else MONTH_MIN_NIGHTS

    private const val WEEK_DAYS = 7
    private const val MINUTES_PER_DAY = 24 * 60
    private const val ROUND_MINUTES = 5

    /**
     * Usual sleep times of [nights]: circular medians of the local start and end times, and the
     * standard deviation of the sleep midpoint rounded to 5 minutes. Nights without both
     * timestamps are left out; null below [minNights] nights.
     */
    fun usualTimes(nights: List<DailySleep>, minNights: Int): UsualSleepTimes? {
        val spans = nights.mapNotNull { n ->
            val start = n.sleepStartTimestampLocal ?: return@mapNotNull null
            val end = n.sleepEndTimestampLocal ?: return@mapNotNull null
            (start to end).takeIf { end > start }
        }
        if (spans.size < minNights || spans.isEmpty()) return null
        val starts = spans.map { minuteOfDay(it.first) }
        val ends = spans.map { minuteOfDay(it.second) }
        val midpoints = spans.map { minuteOfDay(it.first + (it.second - it.first) / 2) }
        val spread = circularSd(midpoints)
        return UsualSleepTimes(
            start = timeOf(circularMedian(starts)),
            end = timeOf(circularMedian(ends)),
            variationMinutes = (spread / ROUND_MINUTES).roundToInt() * ROUND_MINUTES,
        )
    }

    /** Circular median of minutes of the day (0..1439), as a minute of the day. */
    fun circularMedian(minutes: List<Int>): Int {
        val sorted = unwrap(minutes).sorted()
        val mid = sorted.size / 2
        val median = if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
        return ((median.roundToInt() % MINUTES_PER_DAY) + MINUTES_PER_DAY) % MINUTES_PER_DAY
    }

    /** Standard deviation in minutes of minutes of the day, across midnight. */
    fun circularSd(minutes: List<Int>): Double {
        val values = unwrap(minutes)
        val mean = values.average()
        return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
    }

    /**
     * Minute of the day of a local timestamp (Garmin writes local wall-clock time as epoch millis).
     */
    private fun minuteOfDay(localMillis: Long): Int {
        val time = Instant.ofEpochMilli(localMillis).atOffset(ZoneOffset.UTC).toLocalTime()
        return time.hour * 60 + time.minute
    }

    private fun timeOf(minute: Int): LocalTime = LocalTime.of(minute / 60, minute % 60)

    /** Circular mean of minutes of the day (0..1439), so 23:50 and 00:10 average to midnight. */
    private fun circularMean(minutes: List<Int>): Double {
        val angles = minutes.map { it * 2 * PI / MINUTES_PER_DAY }
        val mean = atan2(angles.sumOf { sin(it) }, angles.sumOf { cos(it) })
        return ((mean * MINUTES_PER_DAY / (2 * PI)) + MINUTES_PER_DAY) % MINUTES_PER_DAY
    }

    /** [minutes] unwrapped around their circular mean: no jump at midnight. */
    private fun unwrap(minutes: List<Int>): List<Double> {
        val mean = circularMean(minutes)
        return minutes.map { m ->
            var d = m - mean
            while (d >= MINUTES_PER_DAY / 2) d -= MINUTES_PER_DAY
            while (d < -MINUTES_PER_DAY / 2) d += MINUTES_PER_DAY
            mean + d
        }
    }
}
