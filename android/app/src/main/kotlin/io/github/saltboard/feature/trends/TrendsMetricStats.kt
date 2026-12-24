// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.stats.TrendMath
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

    val hrv: Map<LocalDate, HrvSummary> = parts.current.hrv?.valueOrNull.orEmpty().byDay()

    val sleepCompared: Compared =
        comparison.nights(sleep, parts.previous.sleep?.valueOrNull.orEmpty().nightsByDate()) {
            it.durationOrNull()
        }

    val hrvCompared: Compared =
        comparison.nights(hrv, parts.previous.hrv?.valueOrNull.orEmpty().byDay()) {
            it.nightlyOrNull()
        }
}

/** Sleep of the shown [days]. */
fun TrendsAggregator.sleepStats(
    days: List<LocalDate>,
    nights: Map<LocalDate, DailySleep>,
): SleepStats {
    val duration = TrendMath.perDay(days, nights) { it.durationOrNull() }
    return SleepStats(
        durationPerNight = duration,
        meanDurationSeconds = TrendMath.mean(duration),
        meanScore = TrendMath.mean(TrendMath.perDay(days, nights) { it.score?.toDouble() }),
        shortNights = duration.count { it != null && it < TrendMath.SHORT_NIGHT_SECONDS },
        nights = duration.count { it != null },
    )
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
