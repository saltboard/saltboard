// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.BodyBatteryLevel
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.NightMinutes
import io.github.saltboard.core.metric.SleepCoachMath
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.loadPart
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Reads the Day card of a metric detail's day from Garmin's intraday answers, through the metric's
 * [MetricDetailViewModel.dayCall] (the same request and cache key as Today and prefetch). Hours on
 * the charts are local hours since the day's midnight in the [clock]'s zone; its today tells the
 * Sleep coach whether the night is tonight's.
 */
internal class DayCardLoader(
    private val metric: DetailMetric,
    private val repository: GarminRepository,
    private val clock: AppClock,
) {
    /** The Day card of [date]; an empty card for a metric without one. */
    suspend fun load(date: LocalDate, refresh: Boolean): DayCardData = when (metric) {
        DetailMetric.Sleep -> sleep(date, refresh)
        DetailMetric.HeartRate -> DayCardData(heartRate(date, refresh))
        DetailMetric.Hrv -> DayCardData(hrv(date, refresh))
        DetailMetric.BodyBattery -> DayCardData(bodyBattery(date, refresh))
        DetailMetric.Stress -> DayCardData(stress(date, refresh))
        else -> DayCardData(null)
    }

    /**
     * Sleep: the night's stage bar (only when the night has data) and the Sleep coach, which can
     * exist without a night (e.g. today's `nextSleepNeed` before the watch synced the night).
     */
    private suspend fun sleep(date: LocalDate, refresh: Boolean): DayCardData {
        val night = DayCalls.sleep.load(repository, date, refresh)
        val coach = SleepCoachMath.of(night, isToday = date == clock.today())
        val data = night?.takeIf { it.hasData } ?: return DayCardData(null, coach)

        // The "Local" timestamps are already shifted to local time: read them as UTC wall-clock.
        fun wallClock(ms: Long?) =
            ms?.let { Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalTime() }
        val chart = DayChart.SleepNight(
            minutes = NightMinutes.of(
                asleep = data.sleepTimeSeconds ?: 0,
                deep = data.deepSleepSeconds ?: 0,
                light = data.lightSleepSeconds ?: 0,
                rem = data.remSleepSeconds ?: 0,
                awake = data.awakeSleepSeconds ?: 0,
            ),
            bedtime = wallClock(data.sleepStartTimestampLocal),
            wake = wallClock(data.sleepEndTimestampLocal),
            needMinutes = data.sleepNeed?.actual?.takeIf { it > 0 },
        )
        return DayCardData(chart, coach)
    }

    /** Heart rate: the day's samples (no gaps, no other days) as an area line; null below 2. */
    private suspend fun heartRate(date: LocalDate, refresh: Boolean): DayChart? {
        val hours = hoursSinceMidnight(date)
        val points = DayCalls.heartRate.load(repository, date, refresh)
            ?.samples().orEmpty()
            .filter { it.value > 0 }
            .map { hours(it.timestampMs) to it.value }
            .filter { it.first in 0.0..HOURS_PER_DAY }
            .sortedBy { it.first }
        if (points.size < 2) return null
        return DayChart.Line(points.map { it.first }, points.map { it.second }, areaFill = true)
    }

    /** HRV: the overnight readings over their own range (from before midnight); null below 2. */
    private suspend fun hrv(date: LocalDate, refresh: Boolean): DayChart? {
        val localMidnight = date.atStartOfDay()
        val readings = DayCalls.hrv.load(repository, date, refresh)?.hrvReadings
        val points = readings.orEmpty().mapNotNull { r ->
            val time = parseLocal(r.readingTimeLocal) ?: return@mapNotNull null
            val value = r.hrvValue?.takeIf { it > 0 } ?: return@mapNotNull null
            Duration.between(localMidnight, time).toMinutes() / MINUTES_PER_HOUR to value.toDouble()
        }.sortedBy { it.first }
        if (points.size < 2) return null
        return DayChart.Line(points.map { it.first }, points.map { it.second }, fullDay = false)
    }

    /** Body Battery: the stepped level with its points and the day's events in the device zone. */
    private suspend fun bodyBattery(date: LocalDate, refresh: Boolean): DayChart? {
        val day = DayCalls.bodyBattery.load(repository, date, refresh) ?: return null
        val hours = hoursSinceMidnight(date)
        val points = day.samples()
            .map { hours(it.timestampMs) to it.value }
            .filter { it.first in 0.0..HOURS_PER_DAY }
            .sortedBy { it.first }
        if (points.isEmpty()) return null
        val events = day.bodyBatteryActivityEvent.orEmpty().mapNotNull { e ->
            val impact = e.bodyBatteryImpact ?: return@mapNotNull null
            val time = parseLocal(e.eventStartTimeGmt)
                ?.atOffset(ZoneOffset.UTC)
                ?.atZoneSameInstant(clock.zone)
                ?.toLocalTime()
            DayEvent(e.eventType ?: "", time, impact)
        }
        return DayChart.Line(
            points.map { it.first },
            points.map { it.second },
            stepped = true,
            points = true,
            events = events,
        )
    }

    /**
     * Body Battery of today, as Today shows it: from the two answers Today reads, and from the
     * cache alone, unless [refresh] asks Garmin for the summary first; when that fails, the cached
     * one stays. Null when the phone has no level of today.
     */
    suspend fun batteryNow(refresh: Boolean): BatteryNow? {
        val today = clock.today()
        if (refresh) loadPart { DayCalls.summary.load(repository, today, refresh = true) }
        val summary = repository.cachedOnly { DayCalls.summary.load(repository, today) }
        val day = repository.cachedOnly { DayCalls.bodyBattery.load(repository, today) }
        val level = summary
            ?.let { BodyBatteryLevel.of(it, day, today, clock.zone, clock.nowMillis()) }
            ?: return null
        return BatteryNow(
            date = today,
            level = level,
            high = summary.bodyBatteryHighestValue?.takeIf { it >= 0 },
            low = summary.bodyBatteryLowestValue?.takeIf { it >= 0 },
        )
    }

    /** Stress: the day's split into rest / low / medium / high; null when Garmin has none. */
    private suspend fun stress(date: LocalDate, refresh: Boolean): DayChart? {
        val s = DayCalls.summary.load(repository, date, refresh) ?: return null
        val parts = listOf(
            s.restStressPercentage,
            s.lowStressPercentage,
            s.mediumStressPercentage,
            s.highStressPercentage,
        )
        if (parts.all { it == null || it <= 0.0 }) return null
        return DayChart.StressSplit(
            parts[0] ?: 0.0,
            parts[1] ?: 0.0,
            parts[2] ?: 0.0,
            parts[3] ?: 0.0,
        )
    }

    /** Local hours since [date]'s midnight in the clock's zone of an instant in epoch millis. */
    private fun hoursSinceMidnight(date: LocalDate): (Long) -> Double {
        val midnight = date.atStartOfDay(clock.zone).toInstant().toEpochMilli()
        return { ms -> (ms - midnight) / MILLIS_PER_HOUR }
    }

    private companion object {
        const val HOURS_PER_DAY = 24.0
        const val MINUTES_PER_HOUR = 60.0
        const val MILLIS_PER_HOUR = 3_600_000.0

        fun parseLocal(text: String?): LocalDateTime? =
            text?.let { runCatching { LocalDateTime.parse(it.replace(' ', 'T')) }.getOrNull() }
    }
}
