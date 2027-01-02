// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import java.time.LocalDate

/** Why the metric detail hero shows "—" (docs/ux-empty-states.md section 6). */
enum class HeroGap {
    /** Today, nothing synced for it yet: "Not synced yet". */
    NotSyncedYet,

    /** A past day without a value: "No reading for this day". */
    NoReadingDay,

    /** A past night without a value (HRV, sleep): "No reading for this night". */
    NoReadingNight,

    /** Offline without a cache: "Offline". */
    Offline,

    /** Garmin did not answer for the history, so nothing is known about the day: "not loaded". */
    NotLoaded,

    /**
     * Weight, today: "No weigh-ins in the last 5 years" (the search's look-back), never "none at
     * all".
     */
    NoWeighIns,

    /**
     * Weight: the search for an older weigh-in failed, with its own Retry: "Couldn't load
     * weigh-ins".
     */
    WeighInsNotLoaded,
}

/**
 * The empty and zero rules of the metric detail screen (docs/ux-empty-states.md section 6):
 * counters show 0 for a day Garmin answered for, measurements show "—" with a [HeroGap], and a
 * metric without any value in a year gets a neutral "why is it empty" card.
 */
object MetricEmptyRules {
    /**
     * Counters may show 0 (docs/ux-empty-states.md section 2); every other metric is a measurement.
     * The calories are none of them: a body always uses energy, so a missing value is unknown.
     */
    private val COUNTERS = setOf(
        DetailMetric.Steps,
        DetailMetric.Intensity,
        DetailMetric.Distance,
    )

    /** Night metrics: their missing value reads "No reading for this night". */
    private val NIGHT_METRICS = setOf(DetailMetric.Hrv, DetailMetric.Sleep)

    /** Metrics with a "Why is ‹metric› empty?" card: those a watch or a scale may not measure. */
    val WHY_EMPTY_METRICS = setOf(
        DetailMetric.Hrv,
        DetailMetric.Spo2,
        DetailMetric.Sleep,
        DetailMetric.Weight,
        DetailMetric.Vo2Max,
        DetailMetric.FitnessAge,
    )

    fun isCounter(metric: DetailMetric): Boolean = metric in COUNTERS

    /**
     * The hero's value: Garmin's [value], else 0 for a counter whose history for the day loaded
     * ([dayLoaded]: no request in flight, nothing failed), else null ("—").
     */
    fun heroValue(metric: DetailMetric, value: Double?, dayLoaded: Boolean): Double? =
        value ?: if (isCounter(metric) && dayLoaded) 0.0 else null

    /**
     * Why the hero of [metric] on [date] shows "—"; [offline] when Garmin could not be reached,
     * [incomplete] when days of the history could not be loaded for another reason.
     */
    fun heroGap(
        metric: DetailMetric,
        date: LocalDate,
        today: LocalDate,
        offline: Boolean,
        incomplete: Boolean,
    ): HeroGap = when {
        offline -> HeroGap.Offline
        incomplete -> HeroGap.NotLoaded
        !date.isBefore(today) -> HeroGap.NotSyncedYet
        metric in NIGHT_METRICS -> HeroGap.NoReadingNight
        else -> HeroGap.NoReadingDay
    }

    /**
     * True when the "Why is ‹metric› empty?" card shows: the metric has one, the shown [range]
     * covers at least a year, it finished loading without failures, and it holds no value at all.
     */
    fun showWhyEmpty(
        metric: DetailMetric,
        range: DetailRange,
        loading: Boolean,
        failedChunks: Int,
        hasAnyValue: Boolean,
    ): Boolean = metric in WHY_EMPTY_METRICS && range.days >= DetailRange.Y1.days && !loading &&
        failedChunks == 0 && !hasAnyValue
}
