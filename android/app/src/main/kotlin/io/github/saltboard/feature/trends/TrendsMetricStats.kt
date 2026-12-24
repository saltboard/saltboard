// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.SleepRegularity
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.metric.toSummaryActivity
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.LatestWeighIn
import java.time.LocalDate

/*
 * The per-card statistics of [TrendsAggregator] (sleep, HRV, activities, VO2 max, weight). They are
 * extensions so that callers keep writing `TrendsAggregator.sleepStats(…)`.
 */

/**
 * Sleep of the shown period of [comparison]; [previousNights] are those of the period before,
 * null while they are loading.
 */
fun TrendsAggregator.sleepStats(
    comparison: PeriodComparison,
    nights: List<DailySleep>,
    previousNights: List<DailySleep>?,
): SleepStats {
    val days = comparison.range.days()
    val byDate = nights.byDate()
    val previous = previousNights?.byDate()
    val duration = TrendMath.perDay(days, byDate) { it.durationOrNull() }
    val score = TrendMath.perDay(days, byDate) { it.score?.toDouble() }
    val durations = comparison.nights(byDate, previous) { it.durationOrNull() }
    val scores = comparison.nights(byDate, previous) { it.score?.toDouble() }
    val longNights = (durations.current ?: 0.0) > TrendMath.LONG_NIGHT_SECONDS
    return SleepStats(
        durationPerNight = duration,
        scorePerNight = score,
        qualifierPerNight = days.map { byDate[it]?.scoreQualifier },
        meanDurationSeconds = TrendMath.mean(duration),
        meanScore = TrendMath.mean(score),
        shortNights = duration.count { it != null && it < TrendMath.SHORT_NIGHT_SECONDS },
        nights = duration.count { it != null },
        durationChange = durations.change(
            UsualBand.SLEEP_SECONDS,
            if (longNights) Polarity.Neutral else Polarity.HigherIsBetter,
        ),
        scoreChange = scores.change(5.0, Polarity.HigherIsBetter),
        usualTimes = SleepRegularity.usualTimes(
            days.mapNotNull { byDate[it] },
            SleepRegularity.minNights(days.size),
        ),
        changePending = durations.pending,
    )
}

/** The nights with data by the day they end on. */
private fun List<DailySleep>.byDate(): Map<LocalDate, DailySleep> = filter { it.hasData }
    .mapNotNull { night -> TrendMath.parseDate(night.calendarDate)?.let { it to night } }
    .toMap()

private fun DailySleep.durationOrNull(): Double? = sleepTimeSeconds?.toDouble()

/**
 * Days with a Garmin HRV status a [TrendsPeriod] needs before the status share is shown: 4 of
 * a week, 15 of a month (docs/health.md §2, HRV).
 */
fun TrendsAggregator.minStatusDays(period: TrendsPeriod): Int = when (period) {
    TrendsPeriod.Week -> 4
    TrendsPeriod.Month -> HrvStatusMath.MONTH_MIN_DAYS
}

/**
 * HRV of the shown period of [comparison]; the status share counts the [elapsed] days (those up
 * to today). [previous] are the summaries of the period before, null while they are loading.
 */
fun TrendsAggregator.hrvStats(
    period: TrendsPeriod,
    comparison: PeriodComparison,
    elapsed: List<LocalDate>,
    summaries: List<HrvSummary>,
    previous: List<HrvSummary>?,
): HrvStats {
    val days = comparison.range.days()
    val byDate = summaries.byDay()
    val nightly = TrendMath.perDay(days, byDate) { it.nightlyOrNull() }
    val compared = comparison.nights(byDate, previous?.byDay()) { it.nightlyOrNull() }
    val latest = days.asReversed().firstNotNullOfOrNull { d ->
        byDate[d]?.takeIf {
            it.lastNightAvg !=
                null
        }
    }
    val latestStatus = HrvStatusMath.known(latest?.status)
    val statusDays = elapsed.count { HrvStatusMath.known(byDate[it]?.status) != null }
    val statusShare = if (statusDays >= minStatusDays(period)) {
        HrvStatusMath.share(latestStatus, elapsed) { byDate[it]?.status }
    } else {
        null
    }
    return HrvStats(
        perNight = nightly,
        bandLow = TrendMath.perDay(days, byDate) { it.baseline?.balancedLow?.toDouble() },
        bandHigh = TrendMath.perDay(days, byDate) { it.baseline?.balancedUpper?.toDouble() },
        mean = TrendMath.mean(nightly),
        latestWeeklyAverage = latest?.weeklyAvg,
        latestStatus = latestStatus,
        statusShare = statusShare,
        // HRV is judged by Garmin's status, so the change is shown without a color.
        change = compared.change(3.0, Polarity.Neutral),
        changePending = compared.pending,
    )
}

private fun List<HrvSummary>.byDay(): Map<LocalDate, HrvSummary> =
    mapNotNull { s -> TrendMath.parseDate(s.calendarDate)?.let { it to s } }.toMap()

private fun HrvSummary.nightlyOrNull(): Double? = lastNightAvg?.takeIf { it > 0 }?.toDouble()

/**
 * Activities of the period ([shown]) and the change of their time against the [previous]
 * period's. Either list is null when it did not load (pending or failed): it is unknown, so
 * there is no change against or from it (#144).
 */
fun TrendsAggregator.activityStats(
    shown: List<ActivityListItem>?,
    previous: List<ActivityListItem>?,
    isComplete: Boolean,
): ActivityStats {
    val current = shown.orEmpty()
    val total = current.sumOf { it.duration ?: 0.0 }
    val byType = current
        .groupBy { ActivityGroup.fromTypeKey(it.typeKey) }
        .map { (group, items) ->
            ActivityTypeTotal(
                group,
                items.size,
                items.sumOf {
                    it.duration
                        ?: 0.0
                },
            )
        }
        .sortedWith(
            compareByDescending<ActivityTypeTotal> {
                it.seconds
            }.thenByDescending { it.count },
        )
    val previousTotal = previous?.sumOf { it.duration ?: 0.0 }
    return ActivityStats(
        count = current.size,
        totalSeconds = total,
        byType = byType,
        activeDays = current.mapNotNull {
            it.startLocalDateTime?.toLocalDate()
                ?: TrendMath.parseDate(it.startTimeLocal)
        }.toSet(),
        // Totals of a running period are not comparable with a full one.
        timeChange = if (isComplete && shown != null && previous != null) {
            TrendMath.change(total, previousTotal, 10.0, Polarity.Neutral, percent = true)
        } else {
            null
        },
        totals = ActivityTotals.of(current.map { it.toSummaryActivity() }),
    )
}

/**
 * VO2max: latest value of the period and its change vs the last value of the [previous]
 * period, or the first of the period when the previous one has none. [previous] is null when
 * it did not load (pending or failed): it is unknown, so there is no change (#144).
 */
fun TrendsAggregator.vo2MaxStats(
    days: List<LocalDate>,
    current: List<MaxMetDay>,
    previous: List<MaxMetDay>?,
): Vo2MaxStats? {
    fun List<MaxMetDay>.points() = mapNotNull { m ->
        val v = m.generic ?: return@mapNotNull null
        val value = v.vo2MaxPreciseValue ?: v.vo2MaxValue ?: return@mapNotNull null
        if (value <= 0.0) return@mapNotNull null
        (TrendMath.parseDate(v.calendarDate) ?: return@mapNotNull null) to value
    }.sortedBy { it.first }

    val points = current.points()
    val latest = points.lastOrNull() ?: return null
    val reference = previous?.let {
        it.points().lastOrNull()?.second ?: points.first().second.takeIf { points.size > 1 }
    }
    val byDate = points.toMap()
    return Vo2MaxStats(
        latest = latest.second,
        latestDate = latest.first,
        change = TrendMath.change(latest.second, reference, 1.0, Polarity.HigherIsBetter),
        points = days.map { byDate[it] },
    )
}

/**
 * Weight: latest + mean of the period's weigh-ins. The change compares the latest weigh-in with
 * the previous period's last weigh-in, else with [before] (the latest weigh-in before the
 * period, Garmin's `previousDateWeight`), and carries that weigh-in's day for "vs ‹date›".
 * Never with the period's own first weigh-in: that silently changed what "previous" meant.
 * Body fat ≤ 0 means the scale sent none (as on Today).
 */
fun TrendsAggregator.weightStats(
    current: List<WeightEntry>,
    previous: List<WeightEntry>,
    before: WeightEntry? = null,
): WeightStats? {
    fun WeightEntry.order() = date ?: timestampGMT ?: 0L
    val entries = current.filter { (it.weightKg ?: 0.0) > 0.0 }.sortedBy { it.order() }
    if (entries.isEmpty()) return null
    val kg = entries.map { it.weightKg!! }
    val reference = previous.filter { (it.weightKg ?: 0.0) > 0.0 }.maxByOrNull { it.order() }
        ?: before?.takeIf { (it.weightKg ?: 0.0) > 0.0 }
    return WeightStats(
        latestKg = kg.last(),
        meanKg = kg.average(),
        firstKg = kg.first(),
        count = kg.size,
        change = TrendMath.change(kg.last(), reference?.weightKg, 0.1, Polarity.Neutral),
        latestBodyFat = entries.last().bodyFat?.takeIf { it > 0.0 },
        referenceDate = reference?.localDate,
    )
}

/**
 * The latest weigh-in on or before the end of a period without weigh-ins (#143): from the
 * period's weight request (Garmin's `previousDateWeight`, about 31 days back) or else from the
 * backwards search; null while neither has it (the card appears when one answers).
 */
fun TrendsAggregator.earlierWeighIn(parts: TrendsParts, today: LocalDate): EarlierWeighIn? {
    val history = parts.current.weight?.valueOrNull
    // A period with weigh-ins shows its own card ([weightStats]), never this one.
    if (history == null || history.entries.any { LatestWeighIn.isReal(it) }) return null
    val end = minOf(parts.range.endInclusive, today)
    val entry = LatestWeighIn.of(history, end)
        ?: parts.weighInSearch?.valueOrNull?.takeIf { LatestWeighIn.isReal(it) }
    return entry?.let {
        // A real weigh-in has a day and a weight (LatestWeighIn.isReal).
        val day = it.localDate!!
        EarlierWeighIn(
            date = day,
            kg = it.weightKg!!,
            bodyFat = it.bodyFat?.takeIf { fat -> fat > 0.0 },
            outOfDate = WeighInAge.isOutOfDate(day, end),
        )
    }
}
