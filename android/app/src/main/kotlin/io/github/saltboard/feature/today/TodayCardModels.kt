// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.runtime.Immutable
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ClockWindow
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.ui.chart.DayPoint
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.repository.LatestWeighIn
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * One card of the screen: loading, hidden (no data), failed (show inline retry) or shown
 * (android/docs/architecture.md section 3 "Per-card loading").
 */
sealed interface Section<out T> {
    /** A part the card reads has not arrived yet: the card's own skeleton in its place. */
    data object Loading : Section<Nothing>

    data object Hidden : Section<Nothing>
    data class Failed(val error: GarminException) : Section<Nothing>
    data class Shown<T>(val value: T) : Section<T>

    val valueOrNull: T? get() = (this as? Shown<T>)?.value
}

/**
 * Calories of the day (docs/ux-home.md section 5.4). [total] is what the card shows;
 * [active] + [resting] add up to it exactly when both are present (the bar is drawn only then).
 */
data class CaloriesModel(val total: Int, val active: Int?, val resting: Int?) {
    val hasBar: Boolean get() = active != null && resting != null
}

/**
 * The steps card (docs/ux-home.md section 5.1). [count] and [distanceMeters] are counters: 0 when the
 * day loaded without data, null only when it did not load, so the card shows "—" with a reason
 * (docs/ux-empty-states.md section 2).
 */
data class StepsModel(
    val count: Int?,
    /** The day's step goal, else the latest goal of the 28-day context; null: no goal, no bar. */
    val goal: Int?,
    val distanceMeters: Double?,
) {
    /** The goal exists and is reached. */
    val goalMet: Boolean get() = goal != null && count != null && count >= goal
}

/** The intensity tile (docs/ux-home.md section 5.3); [minutes] is a counter as in [StepsModel]. */
data class IntensityModel(
    val minutes: Int?,
    val goal: Int,
    /** True when [minutes] is the ISO-week total (Monday .. the day); false = the day only. */
    val isWeekly: Boolean,
) {
    val goalMet: Boolean get() = minutes != null && minutes >= goal
}

/**
 * Body Battery of the day (docs/ux-home.md sections 5.3 and 5.7). A measurement: null means no
 * reading, never 0. Times are local hours since midnight of the day (0..24).
 */
@Immutable
data class BodyBatteryModel(
    /** Garmin's latest level of the day. */
    val level: Int? = null,
    /** When [level] was measured: how far the watch's data reaches. Null when Garmin does not say. */
    val levelAt: Double? = null,
    val high: Int? = null,
    /** When the level was at [high]; null when none of the few points Garmin sends is that high. */
    val highAt: Double? = null,
    val low: Int? = null,
    val lowAt: Double? = null,
    val charged: Int? = null,
    val drained: Int? = null,
    /** The day's points up to [levelAt], ascending; empty with fewer than two. */
    val curve: List<DayPoint> = emptyList(),
) {
    /** The day has figures for the "change" tile. */
    val hasChange: Boolean get() = charged != null || drained != null || high != null || low != null
}

/** One stage of a night as the sleep card shows it, in whole [minutes]. */
data class StageMinutes(val stage: SleepStage, val minutes: Int)

enum class SleepStage { Deep, Light, Rem, Awake }

@Immutable
data class SleepModel(
    val score: Int?,
    /** EXCELLENT, GOOD, FAIR, POOR (Garmin's qualifier). */
    val qualifier: String?,
    val sleepSeconds: Int,
    val deepSeconds: Int,
    val lightSeconds: Int,
    val remSeconds: Int,
    val awakeSeconds: Int,
    /** Wall-clock bedtime and wake time (from Garmin's `*Local` timestamps). */
    val bedtime: LocalTime? = null,
    val wake: LocalTime? = null,
    /** Garmin's sleep need for the coming night in minutes (`nextSleepNeed.actual`), the evening "Tonight" line. */
    val tonightNeedMinutes: Int? = null,
    /** Garmin's suggested bedtime for the coming night (`nextSleepNeed`), on the "Tonight" line. */
    val tonightBedtime: ClockWindow? = null,
) {
    /** Minutes asleep, rounded like the duration shown. */
    val sleepMinutes: Int get() = (sleepSeconds / 60.0).roundToInt()

    /**
     * The stages with any time in them, deep first. The three of sleep are rounded so that they add
     * up to [sleepMinutes] ([wholeParts]); awake time is not part of it.
     */
    val stages: List<StageMinutes>
        get() {
            val asleep = listOf(deepSeconds, lightSeconds, remSeconds).map { it / 60.0 }
            val minutes = wholeParts(asleep, sleepMinutes) + (awakeSeconds / 60.0).roundToInt()
            return SleepStage.entries.zip(minutes, ::StageMinutes).filter { it.minutes > 0 }
        }
}

data class HrvTile(
    val lastNight: Int?,
    val weeklyAvg: Int?,
    /** BALANCED, UNBALANCED, LOW, POOR; null/NONE = building baseline. */
    val status: String?,
    val balancedLow: Int?,
    val balancedUpper: Int?,
)

enum class StressBand { Rest, Low, Medium, High }

data class StressTile(
    val average: Int,
    val band: StressBand,
    val restPercent: Double?,
    val lowPercent: Double?,
    val mediumPercent: Double?,
    val highPercent: Double?,
) {
    /**
     * Rest, low, medium, high and "not measured" (watch off the wrist, during an activity) in whole
     * percent that add up to 100; null without a split.
     */
    val split: List<Int>?
        get() {
            val rest = restPercent ?: return null
            val known = listOf(rest, lowPercent ?: 0.0, mediumPercent ?: 0.0, highPercent ?: 0.0)
            return wholeParts(known + (100.0 - known.sum()).coerceAtLeast(0.0), 100)
        }
}

/**
 * [parts] rounded to whole numbers that add up to [total], so what a card shows can be summed: each
 * is rounded down, then the largest remainders get what is missing. Parts that do not make [total]
 * anyway are only rounded.
 */
internal fun wholeParts(parts: List<Double>, total: Int): List<Int> {
    if (abs(parts.sum() - total) >= 1) return parts.map { it.roundToInt() }
    val floors = parts.map { it.toInt() }
    val missing = (total - floors.sum()).coerceAtLeast(0)
    val raised = parts.indices.sortedByDescending { parts[it] - floors[it] }.take(missing).toSet()
    return floors.mapIndexed { i, floor -> if (i in raised) floor + 1 else floor }
}

/** The vitals row above the fold: resting HR, HRV and stress tiles (docs/ux-home.md section 5.6). */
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
data class BodyBatteryStressModel(val bodyBattery: BodyBatteryModel?, val stress: StressTile?)

/** Blood oxygen of the day: average and lowest (percent). */
data class Spo2Model(val average: Int, val lowest: Int?)

@Immutable
data class HeartRateModel(
    /** Local hours since midnight of the day (0..24). */
    val hours: List<Double>,
    val bpm: List<Double>,
    val min: Int?,
    val max: Int?,
    val resting: Int?,
)

@Immutable
data class ActivityRowModel(
    val id: Long,
    val name: String?,
    val typeKey: String,
    val group: ActivityGroup,
    val start: LocalDateTime?,
    val durationSeconds: Double?,
    val distanceMeters: Double?,
    val averageHr: Int?,
    val averageSpeedMps: Double? = null,
    val maxSpeedMps: Double? = null,
)

internal fun LocalTime.minuteOnly(): LocalTime = withSecond(0).withNano(0)

/**
 * Today's Weight card (docs/ux-home.md §5.8): the latest weigh-in on or before the shown day
 * ([LatestWeighIn]), taken on [date]. [time] is its local clock time, set only when it is from the
 * shown day and that day has two or more weigh-ins, so the card says which one it shows.
 */
@Immutable
data class WeightModel(
    val kg: Double,
    val bodyFatPercent: Double?,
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
