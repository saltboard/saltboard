// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.ClockWindow
import io.github.saltboard.core.metric.SleepCoachMath
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.metric.toSummaryActivity
import io.github.saltboard.core.ui.Format
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

/**
 * One card of the screen: loading, hidden (no data), failed (show inline retry) or shown
 * (android/docs/architecture.md section 3 "Per-card loading").
 */
sealed interface Section<out T> {
    /**
     * A part the card reads has not arrived yet: above the fold the card's own skeleton, below
     * the fold nothing until it loads.
     */
    data object Loading : Section<Nothing>

    data object Hidden : Section<Nothing>
    data class Failed(val error: GarminException) : Section<Nothing>
    data class Shown<T>(val value: T) : Section<T>

    val valueOrNull: T? get() = (this as? Shown<T>)?.value
}

/**
 * Calories of the day for the hero's stacked bar (docs/ux-home.md section 5.2). [total] is what the row shows;
 * [active] + [resting] add up to it exactly when both are present (the bar is drawn only then).
 */
data class CaloriesModel(val total: Int, val active: Int?, val resting: Int?) {
    val hasBar: Boolean get() = active != null && resting != null
}

/**
 * The hero card (docs/ux-home.md sections 5.1–5.2). Counters ([steps], [intensityMinutes],
 * [distanceMeters], [calories]) are 0 when the day loaded without data and null only when the day
 * did not load, so the card shows "—" with a reason (docs/ux-empty-states.md section 2).
 * [bodyBattery] is a measurement: null means no reading, never 0.
 */
data class HeroModel(
    val steps: Int?,
    /** The day's step goal, else the latest goal of the 28-day context; null hides "of 10,000". */
    val stepGoal: Int?,
    val stepsTrend: Trend?,
    val intensityMinutes: Int?,
    val intensityGoal: Int,
    /** True when [intensityMinutes] is the ISO-week total (Monday .. the day); false = the day only. */
    val intensityIsWeekly: Boolean,
    val bodyBattery: Int?,
    val distanceMeters: Double?,
    val activeKcal: Int?,
    /** Today's calories (active + resting); null when Garmin has no total. */
    val calories: CaloriesModel? = null,
    /** Body Battery high and low of the day, the ring's sub-line. */
    val bodyBatteryHigh: Int? = null,
    val bodyBatteryLow: Int? = null,
)

data class SleepModel(
    val score: Int?,
    /** EXCELLENT, GOOD, FAIR, POOR (Garmin's qualifier). */
    val qualifier: String?,
    val scoreTrend: Trend?,
    val sleepSeconds: Int,
    val deepSeconds: Int,
    val lightSeconds: Int,
    val remSeconds: Int,
    val awakeSeconds: Int,
    /** Wall-clock bedtime and wake time (from Garmin's `*Local` timestamps). */
    val bedtime: LocalTime? = null,
    val wake: LocalTime? = null,
    /** Garmin's sleep need for this night in minutes (`sleepNeed.actual`); null = not shown. */
    val needMinutes: Int? = null,
    /** Garmin's sleep need for the coming night in minutes (`nextSleepNeed.actual`), the evening "Tonight" line. */
    val tonightNeedMinutes: Int? = null,
    /** Garmin's suggested bedtime for the coming night (`nextSleepNeed`), on the "Tonight" line. */
    val tonightBedtime: ClockWindow? = null,
) {
    /** Minutes asleep, rounded like the duration shown. */
    val sleepMinutes: Int get() = (sleepSeconds / 60.0).roundToInt()

    /** True when the night met Garmin's sleep need; null without a need. */
    val needMet: Boolean? get() = needMinutes?.let { sleepMinutes >= it }

    /** Minutes short of Garmin's sleep need (0 when met); null without a need. */
    val needShortMinutes: Int? get() = needMinutes?.let { (it - sleepMinutes).coerceAtLeast(0) }
}

data class HrvTile(
    val lastNight: Int?,
    val weeklyAvg: Int?,
    /** BALANCED, UNBALANCED, LOW, POOR; null/NONE = building baseline. */
    val status: String?,
    val balancedLow: Int?,
    val balancedUpper: Int?,
)

data class BodyBatteryTile(
    val high: Int?,
    val low: Int?,
    val charged: Int?,
    val drained: Int?,
    val highTrend: Trend?,
)

enum class StressBand { Rest, Low, Medium, High }

data class StressTile(
    val average: Int,
    val band: StressBand,
    val trend: Trend?,
    val restPercent: Double?,
    val lowPercent: Double?,
    val mediumPercent: Double?,
    val highPercent: Double?,
)

/** The vitals row above the fold: resting HR, HRV and stress tiles (docs/ux-home.md section 5.4). */
data class VitalsModel(
    val restingHr: Int?,
    val restingHrTrend: Trend?,
    val restingHr7DayAvg: Int?,
    val hrv: HrvTile?,
    val stress: StressTile?,
    /** A request behind the tiles failed: a missing value reads "Not loaded", not "No reading". */
    val failed: Boolean = false,
)

/** Below the fold: Body Battery charged / drained / high–low and the stress proportions. */
data class BodyBatteryStressModel(val bodyBattery: BodyBatteryTile?, val stress: StressTile?)

/** Below the fold: SpO2 average and lowest of the day (percent). */
data class MoreVitalsModel(val spo2Average: Int, val spo2Lowest: Int?)

data class HeartRateModel(
    /** Local hours since midnight of the day (0..24). */
    val hours: List<Double>,
    val bpm: List<Double>,
    val min: Int?,
    val max: Int?,
    val resting: Int?,
)

data class ActivityRowModel(
    val id: Long,
    val name: String?,
    val typeKey: String,
    val group: ActivityGroup,
    val start: LocalDateTime?,
    val durationSeconds: Double?,
    val distanceMeters: Double?,
    val averageHr: Int?,
)

/**
 * The start of an activity row: `07:12` / `7:12 AM`, with the weekday (`Sun 7:12 AM`) when the
 * list spans several days ([showDay]); [is24Hour] comes from `is24HourClock()`.
 */
internal fun activityRowTime(start: LocalDateTime, showDay: Boolean, is24Hour: Boolean): String =
    if (showDay) {
        Format.weekdayTime(start, is24Hour)
    } else {
        Format.timeOfDay(start.toLocalTime(), is24Hour)
    }

internal fun LocalTime.minuteOnly(): LocalTime = withSecond(0).withNano(0)

/**
 * Today's Weight card (docs/ux-home.md §5.6): the latest weigh-in on or before the shown day
 * ([LatestWeighIn]), taken on [date]. [time] is its local clock time, set only when it is from the
 * shown day and that day has two or more weigh-ins, so the card says which one it shows.
 */
data class WeightModel(
    val kg: Double,
    val bodyFatPercent: Double?,
    val bmi: Double?,
    val date: LocalDate,
    val time: LocalTime? = null,
    /**
     * Taken before the shown day: the card says "Last weigh-in ‹date›" and mutes the value, so it
     * never reads as that day's weigh-in.
     */
    val earlier: Boolean = false,
    /** Out of date for the shown day ([WeighInAge]): the history icon marks the date line. */
    val outOfDate: Boolean = false,
)
