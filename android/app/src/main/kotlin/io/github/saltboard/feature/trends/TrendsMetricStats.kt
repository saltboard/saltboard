// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.ShortNights
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.components.WeightModel
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.LatestWeighIn
import java.time.LocalDate

/*
 * The per-card statistics of [TrendsAggregator] that do not come from the daily summaries: sleep,
 * HRV, activities and weight.
 */

/** The nights of a page of Trends and what they are compared with. */
internal class NightsCompared(comparison: PeriodComparison, parts: TrendsParts) {
    val sleep: Map<LocalDate, DailySleep> =
        parts.current.sleep?.valueOrNull.orEmpty().nightsByDate()

    /** Null while the period before is loading, and when it failed. */
    val sleepBefore: Map<LocalDate, DailySleep>? =
        parts.previous.sleep?.valueOrNull?.nightsByDate()

    val hrv: Map<LocalDate, HrvSummary> = parts.current.hrv?.valueOrNull.orEmpty().byDay()

    val sleepCompared: Compared =
        comparison.nights(sleep, sleepBefore.orEmpty()) { it.durationOrNull() }

    val hrvCompared: Compared =
        comparison.nights(hrv, parts.previous.hrv?.valueOrNull.orEmpty().byDay()) {
            it.nightlyOrNull()
        }
}

/** Sleep of the shown period of [comparison]; [before] are the nights of the period before. */
fun TrendsAggregator.sleepStats(
    comparison: PeriodComparison,
    nights: Map<LocalDate, DailySleep>,
    before: Map<LocalDate, DailySleep>?,
): SleepStats {
    val days = comparison.range.days()
    val duration = TrendMath.perDay(days, nights) { it.durationOrNull() }
    return SleepStats(
        durationPerNight = duration,
        meanDurationSeconds = TrendMath.mean(duration),
        meanScore = TrendMath.mean(TrendMath.perDay(days, nights) { it.score?.toDouble() }),
        shortNights = duration.count { it != null && it < TrendMath.SHORT_NIGHT_SECONDS },
        nights = duration.count { it != null },
        lastNights = lastShortNights(comparison, nights, before),
    )
}

/**
 * The rule of several short nights on the last seven nights up to today, which can begin in the
 * period before; only for the running period, and unknown (null) while those are not there.
 */
private fun lastShortNights(
    comparison: PeriodComparison,
    nights: Map<LocalDate, DailySleep>,
    before: Map<LocalDate, DailySleep>?,
): Int? {
    if (comparison.today !in comparison.range) return null
    val last = DateRange.lastDays(comparison.today, ShortNights.NIGHTS)
    if (before == null && last.start.isBefore(comparison.range.start)) return null
    val all = before.orEmpty() + nights
    return ShortNights.ofLastNights(last.days().mapNotNull { all[it]?.sleepTimeSeconds })
}

/** The nights with data by the day they end on. */
private fun List<DailySleep>.nightsByDate(): Map<LocalDate, DailySleep> = filter { it.hasData }
    .mapNotNull { night -> TrendMath.parseDate(night.calendarDate)?.let { it to night } }
    .toMap()

private fun DailySleep.durationOrNull(): Double? = sleepTimeSeconds?.toDouble()

/** HRV of the shown [days]: Garmin's 7-day average with its word, and the nightly values. */
fun TrendsAggregator.hrvStats(
    days: List<LocalDate>,
    summaries: Map<LocalDate, HrvSummary>,
): HrvStats {
    val nightly = TrendMath.perDay(days, summaries) { it.nightlyOrNull() }
    val newest = days.asReversed().mapNotNull { summaries[it] }
    val latest = newest.firstOrNull { it.lastNightAvg != null }
    return HrvStats(
        perNight = nightly,
        mean = TrendMath.mean(nightly),
        weeklyAverage = latest?.weeklyAvg,
        status = HrvStatusMath.known(latest?.status),
        balanced = newest.firstNotNullOfOrNull {
            UsualBand.balanced(
                it.baseline?.balancedLow?.toDouble(),
                it.baseline?.balancedUpper?.toDouble(),
            )
        },
    )
}

private fun List<HrvSummary>.byDay(): Map<LocalDate, HrvSummary> =
    mapNotNull { s -> TrendMath.parseDate(s.calendarDate)?.let { it to s } }.toMap()

private fun HrvSummary.nightlyOrNull(): Double? = lastNightAvg?.takeIf { it > 0 }?.toDouble()

/** The activities of the shown [days]; null ([shown] pending or failed) counts as none. */
fun TrendsAggregator.activityStats(
    days: List<LocalDate>,
    shown: List<ActivityListItem>?,
): ActivityStats {
    val current = shown.orEmpty()
    val byDay = current.groupBy {
        it.startLocalDateTime?.toLocalDate() ?: TrendMath.parseDate(it.startTimeLocal)
    }
    fun seconds(items: List<ActivityListItem>) = items.sumOf { it.duration ?: 0.0 }
    val byType = current
        .groupBy { ActivityGroup.fromTypeKey(it.typeKey) }
        .map { (group, items) -> ActivityTypeTotal(group, items.size, seconds(items)) }
        .sortedWith(
            compareByDescending<ActivityTypeTotal> {
                it.seconds
            }.thenByDescending { it.count },
        )
    return ActivityStats(
        count = current.size,
        totalSeconds = seconds(current),
        byType = byType,
        secondsPerDay = days.map { day -> byDay[day]?.let(::seconds) },
        activeDays = byDay.keys.filterNotNull().toSet(),
    )
}

/**
 * The latest weigh-in of the period in [history], up to its last day [end]; null without one: a
 * weigh-in of another time does not belong to the period (Me and the detail show it).
 */
fun TrendsAggregator.weighIn(history: WeightHistory?, end: LocalDate): WeightModel? {
    val entry = LatestWeighIn.of(history?.entries.orEmpty(), end) ?: return null
    // A real weigh-in has a day and a weight (LatestWeighIn.isReal).
    val day = entry.localDate!!
    return WeightModel(
        kg = entry.weightKg!!,
        bodyFatPercent = entry.bodyFat?.takeIf { it > 0.0 },
        date = day,
        outOfDate = WeighInAge.isOutOfDate(day, end),
    )
}
