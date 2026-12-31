// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.runtime.Immutable
import io.github.saltboard.core.metric.ClockWindow
import io.github.saltboard.core.metric.NightMinutes
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.wholeParts
import io.github.saltboard.core.ui.chart.DayPoint
import java.time.LocalTime

/**
 * Calories of the day (docs/ux-home.md section 5.4). [total] is what the card shows;
 * [active] + [resting] add up to it exactly when both are present (the bar is drawn only then).
 */
data class CaloriesModel(val total: Int, val active: Int?, val resting: Int?) {
    val hasBar: Boolean get() = active != null && resting != null
}

/**
 * The steps card (docs/ux-home.md section 5.1). [count] and [distanceMeters] are counters: 0 when
 * the day loaded without data, null only when it did not load, so the card shows "—" with a reason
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

    /**
     * How many footprints the card's scene shows (docs/ux-home.md section 5.1): none without a step
     * or without data, one from the first step, one more at each full quarter of the goal, never
     * rounded up, so the last of the [ALL_FOOTPRINTS] is there only once the goal is met. Without
     * a goal there is nothing to measure by: [FOOTPRINTS_WITHOUT_GOAL], whatever the count.
     */
    val footprints: Int
        get() = when {
            count == null || count <= 0 -> 0
            goal == null || goal <= 0 -> FOOTPRINTS_WITHOUT_GOAL
            goalMet -> ALL_FOOTPRINTS
            else -> 1 + (count.toLong() * QUARTERS / goal).toInt()
        }

    private companion object {
        const val QUARTERS = 4
        const val ALL_FOOTPRINTS = 5
        const val FOOTPRINTS_WITHOUT_GOAL = 3
    }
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
    /**
     * When [level] was measured: how far the watch's data reaches. Null when Garmin does not say.
     */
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
    /**
     * Garmin's sleep need for the coming night in minutes (`nextSleepNeed.actual`), the evening
     * "Tonight" line.
     */
    val tonightNeedMinutes: Int? = null,
    /** Garmin's suggested bedtime for the coming night (`nextSleepNeed`), on the "Tonight" line. */
    val tonightBedtime: ClockWindow? = null,
) {
    /** The night in the whole minutes that every screen shows. */
    private val night: NightMinutes
        get() =
            NightMinutes.of(sleepSeconds, deepSeconds, lightSeconds, remSeconds, awakeSeconds)

    /** Minutes asleep, as the duration shown. */
    val sleepMinutes: Int get() = night.asleep

    /** The stages with any time in them, deep first. */
    val stages: List<StageMinutes>
        get() = night.run { listOf(deep, light, rem, awake) }
            .let { SleepStage.entries.zip(it, ::StageMinutes) }
            .filter { it.minutes > 0 }
}

data class HrvTile(
    val lastNight: Int?,
    val weeklyAvg: Int?,
    /** BALANCED, UNBALANCED, LOW, POOR; null/NONE = building baseline. */
    val status: String?,
    val balancedLow: Int?,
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
 * The vitals row above the fold: resting HR, HRV and stress tiles (docs/ux-home.md section 5.6).
 */
data class VitalsModel(
    val restingHr: Int?,
    val restingHrTrend: Trend?,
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

/**
 * A VO2max estimate of the shown day itself (docs/ux-home.md section 5.8): Garmin's whole number.
 */
data class NewVo2Model(val value: Int, val sport: Vo2Sport)
