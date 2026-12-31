// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HotSeason
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.metric.ShortNights
import io.github.saltboard.core.metric.SleepRegularity
import io.github.saltboard.core.metric.UsualSleepTimes
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate

/**
 * What the History card says in words under the numbers of 7D and 30D
 * (docs/ux-metric-detail.md "Facts of the range"). Every property is null when there is too little
 * to say it.
 *
 * @property change the last [days] full days (nights for a metric of the night) against as many
 *   before them; the intensity minutes as sums, everything else as averages.
 * @property nights [change] counts nights, the last one included.
 * @property score the average sleep score of the same nights.
 * @property shortNights how many of the last seven nights were short, when that rule speaks
 *   ([ShortNights], the sentence of Today).
 * @property usualTimes when the person usually sleeps, over the nights of the range.
 * @property hrvShare how often Garmin's latest HRV status held in the range.
 * @property hotSeason one side of [change] has many more hot-season days ([HotSeason]).
 */
data class RangeFacts(
    val days: Int,
    val nights: Boolean,
    val change: ChangeRow? = null,
    val score: ScoreChange? = null,
    val shortNights: Int? = null,
    val usualTimes: UsualSleepTimes? = null,
    val hrvShare: HrvStatusShare? = null,
    val hotSeason: Boolean = false,
) {
    val isEmpty: Boolean
        get() = change == null && score == null && shortNights == null && usualTimes == null &&
            hrvShare == null

    companion object {
        /** The range itself and the days before it. */
        const val WINDOWS = 2

        /**
         * Ranges of a week and a month: a longer one is a trend of its own, which the chart shows.
         */
        fun shownFor(range: DetailRange): Boolean = range.days <= DetailRange.D30.days

        /**
         * The weigh-ins compare single readings, and the fitness estimates have rules of their own.
         */
        fun compares(metric: DetailMetric, range: DetailRange): Boolean =
            shownFor(range) && metric != DetailMetric.Weight && !metric.isFitnessEstimate

        /**
         * The facts of the range and the day of [state]. [charge]: its history is the overnight
         * charge of Body Battery. [compared]: every day before the range is in the history too;
         * without them nothing is said about a change.
         */
        fun of(
            state: MetricDetailUiState,
            charge: Boolean,
            compared: Boolean = MetricDetailMath.isComparedRead(state),
        ): RangeFacts? {
            val range = state.range
            if (!shownFor(range)) return null
            val metric = state.metric
            val date = state.date
            val history = state.history
            val nights = charge || metric == DetailMetric.Sleep || metric == DetailMetric.Hrv
            // A day that is not over would read as a fall; a night is over once it has a value.
            val open = state.isToday && !(nights && history.primary[date] != null)
            val last = DateRange.lastDays(if (open) date.minusDays(1) else date, range.days)
            val before = DateRange.lastDays(last.start.minusDays(1), range.days)
            val change = if (compared) change(metric, history, last, before) else null
            val warm = metric == DetailMetric.Sleep || metric == DetailMetric.HeartRate
            val shown = MetricDetailMath.window(date, range).days()
            return RangeFacts(
                days = range.days,
                nights = nights,
                change = change,
                score = if (metric == DetailMetric.Sleep) {
                    score(history, last, before.takeIf { compared })
                } else {
                    null
                },
                shortNights = ShortNights.ofLastNights(
                    DateRange.lastDays(date, ShortNights.NIGHTS).days()
                        .mapNotNull { history.nights[it]?.sleepTimeSeconds },
                ),
                usualTimes = if (metric == DetailMetric.Sleep) {
                    SleepRegularity.usualTimes(
                        shown.mapNotNull { history.nights[it] },
                        SleepRegularity.minNights(range.days),
                    )
                } else {
                    null
                },
                hrvShare = if (metric == DetailMetric.Hrv) hrvShare(history, shown) else null,
                hotSeason = warm && change != null &&
                    HotSeason.noteShown(last.days(), before.days()),
            ).takeUnless { it.isEmpty }
        }

        /** The mean of [days], or null when fewer than half of them have a value. */
        private fun mean(values: Map<LocalDate, Double>, days: DateRange): Double? =
            TrendMath.baseline(days.days().map { values[it] }, (days.dayCount + 1) / 2)

        private fun change(
            metric: DetailMetric,
            history: HistoryData,
            last: DateRange,
            before: DateRange,
        ): ChangeRow? {
            val factor = when (metric) {
                DetailMetric.Sleep -> SECONDS_PER_HOUR
                DetailMetric.Intensity -> last.dayCount.toDouble()
                else -> 1.0
            }
            fun of(days: DateRange) =
                mean(history.primary, days)?.let { MetricChange.shown(metric, it * factor) }
            return MetricChange.of(metric, of(last), of(before))
        }

        private fun score(history: HistoryData, last: DateRange, before: DateRange?): ScoreChange? {
            val recent = mean(history.secondary, last)?.let(MetricChange::whole) ?: return null
            val earlier = before?.let { mean(history.secondary, it) }?.let(MetricChange::whole)
            return ScoreChange(
                recent,
                earlier,
                TrendMath.change(recent, earlier, SCORE_THRESHOLD, Polarity.Neutral),
            )
        }

        /** The latest status of the shown days and on how many of them it held. */
        private fun hrvShare(history: HistoryData, shown: List<LocalDate>): HrvStatusShare? {
            val known = shown.filter { HrvStatusMath.known(history.labels[it]) != null }
            val aWeek = shown.size <= WEEK
            val least = if (aWeek) WEEK_MIN_STATUS_DAYS else HrvStatusMath.MONTH_MIN_DAYS
            if (known.size < least) return null
            return HrvStatusMath.share(history.labels[known.last()], known) { history.labels[it] }
        }

        private const val SECONDS_PER_HOUR = 3_600.0

        /** Points the sleep score must move (docs/health.md section 2). */
        private const val SCORE_THRESHOLD = 5.0
        private const val WEEK = 7

        /** Days with a status that a week needs before the share is shown. */
        private const val WEEK_MIN_STATUS_DAYS = 4
    }
}

/** The average sleep score, [before] it and the [change] when there is one to compare with. */
data class ScoreChange(val recent: Double, val before: Double?, val change: Change?)
