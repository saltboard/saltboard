// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.ComparableDays
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.stats.comparableDays
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.DailySummaryV2
import java.time.LocalDate
import kotlin.math.abs

/*
 * What Trends compares with the period before (docs/health.md section 2, "Comparisons use
 * completed days"). Pure Kotlin, tested in TrendsComparisonTest.
 */

/**
 * The days a comparison names: [range] of the shown period, of which [worn] count. A day without a
 * value in one of the two periods is left out of both.
 */
data class ComparedDays(val range: DateRange, val worn: Int = range.dayCount) {
    val whole: Boolean get() = worn == range.dayCount
}

/**
 * One metric of the shown period ([current]) and of the period before it ([previous]), both over
 * the same comparable days ([days] of the shown period); null where too few of those days have a
 * value. [waiting]: the period before is still loading.
 */
data class Compared(
    val current: Double?,
    val previous: Double?,
    val days: ComparedDays?,
    private val waiting: Boolean = false,
) {
    /** A change will show once the period before has loaded: its line keeps its place. */
    val pending: Boolean get() = waiting && current != null

    /** The change of [metric], from the two numbers as they are shown ([MetricChange]). */
    fun change(metric: DetailMetric): ChangeRow? = MetricChange.of(
        metric,
        current?.let { MetricChange.shown(metric, it) },
        previous?.let { MetricChange.shown(metric, it) },
    )
}

/**
 * Compares the values of [range] with those of [previous], the period before it, as of [today].
 * The values of the period before are null while they are loading.
 */
class PeriodComparison(
    val range: DateRange,
    private val previous: DateRange,
    val today: LocalDate,
) {
    /**
     * A metric that grows or moves during the day (steps, intensity minutes, resting heart rate,
     * stress, the day's highest Body Battery): completed days only. [summary] turns the values,
     * one per compared day, into the compared number.
     */
    fun <T> days(
        shown: Map<LocalDate, T>,
        before: Map<LocalDate, T>?,
        summary: (List<Double?>) -> Double? = TrendMath::mean,
        value: (T) -> Double?,
    ): Compared = compare(comparableDays(range, previous, today), shown, before, summary, value)

    /**
     * A metric of the night that ends on the day (sleep, HRV): final once the watch has sent it, so
     * today counts as soon as it has a value.
     */
    fun <T> nights(
        shown: Map<LocalDate, T>,
        before: Map<LocalDate, T>?,
        value: (T) -> Double?,
    ): Compared {
        val todayIsFinal = shown[today]?.let(value) != null
        val days = comparableDays(range, previous, today, todayIsFinal)
        return compare(days, shown, before, TrendMath::mean, value)
    }

    private fun <T> compare(
        days: ComparableDays?,
        shown: Map<LocalDate, T>,
        before: Map<LocalDate, T>?,
        summary: (List<Double?>) -> Double?,
        value: (T) -> Double?,
    ): Compared {
        val waiting = before == null
        if (days == null) return Compared(null, null, null, waiting)
        val now = TrendMath.perDay(days.current.days(), shown, value)
        val then = before?.let { TrendMath.perDay(days.previous.days(), it, value) }
        val recent = if (then == null) now else now.whereKnown(then)
        val earlier = then?.whereKnown(now)
        val named = ComparedDays(days.current, recent.count { it != null })
        if (!recent.isEnough() || earlier?.isEnough() == false) {
            return Compared(null, null, named, waiting)
        }
        return Compared(summary(recent), earlier?.let(summary), named, waiting)
    }

    /**
     * These values without the days whose counterpart in [other] has none, so a Monday is not
     * compared with a whole week. A day without a counterpart, at the end of the longer of two
     * months, stays.
     */
    private fun List<Double?>.whereKnown(other: List<Double?>): List<Double?> =
        mapIndexed { i, value -> value.takeIf { i > other.lastIndex || other[i] != null } }

    /**
     * At least half of the days, as everywhere two times are compared (docs/health.md section 2).
     */
    private fun List<Double?>.isEnough(): Boolean = 2 * count { it != null } >= size
}

/**
 * The daily summaries behind a page of Trends: those of the shown period ([shown]), of the
 * period before it ([before], null while loading) and of the 28-day [baseline].
 */
internal class PeriodDays(
    private val comparison: PeriodComparison,
    private val shown: Map<LocalDate, DailySummaryV2>,
    private val before: Map<LocalDate, DailySummaryV2>?,
    private val baseline: List<DailySummaryV2>,
    /** The baseline is still loading. */
    val baselinePending: Boolean,
) {
    private val days = comparison.range.days()

    /** One value per day of the shown period, today included; null where there is none. */
    fun perDay(value: (DailySummaryV2) -> Double?): List<Double?> =
        TrendMath.perDay(days, shown, value)

    /**
     * A [value] that holds until the next one, for every day of the period: the day's own, else the
     * latest before it, which can lie in the baseline. Days to come have the latest; days before
     * the first one have none.
     */
    fun holding(value: (DailySummaryV2) -> Double?): List<Double?> {
        var latest = baseline.sortedBy { it.calendarDate.orEmpty() }.mapNotNull(value).lastOrNull()
        return days.map { day ->
            latest = shown[day]?.let(value) ?: latest
            latest
        }
    }

    /** The values of [perDay] on the completed days. */
    fun <T : Any> completed(perDay: List<T?>): List<T?> =
        perDay.filterIndexed { i, _ -> days[i].isBefore(comparison.today) }

    /** The value of [perDay] on today; null in a period that is over. */
    fun <T : Any> today(perDay: List<T?>): T? =
        days.indexOf(comparison.today).takeIf { it >= 0 }?.let { perDay[it] }

    /** The average of [perDay] over the completed days, or today's own number ([Headline]). */
    fun headline(perDay: List<Double?>): Headline? {
        val known = completed(perDay).filterNotNull()
        if (known.isNotEmpty()) return Headline(known.average(), known.size, soFar = false)
        return today(perDay)?.let { Headline(it, days = 1, soFar = true) }
    }

    /** The person's usual [value]: the baseline's mean, null with too few valid days. */
    fun usual(value: (DailySummaryV2) -> Double?): Double? = TrendMath.baseline(baseline.map(value))

    /** [PeriodComparison.days] of [value]. */
    fun compared(
        summary: (List<Double?>) -> Double? = TrendMath::mean,
        value: (DailySummaryV2) -> Double?,
    ): Compared = comparison.days(shown, before, summary, value)
}

// ---------------------------------------------------------------- "Compared with the week before"

/**
 * What the comparison card can name, in its order, with the detail a row opens; the activity time
 * has none and opens the list. Distance and active calories are not here: they move with the steps
 * and would only say the same again.
 */
enum class ComparedKind(val metric: DetailMetric?) {
    Steps(DetailMetric.Steps),
    Intensity(DetailMetric.Intensity),
    ActivityTime(null),
    Sleep(DetailMetric.Sleep),
    RestingHr(DetailMetric.HeartRate),
    Hrv(DetailMetric.Hrv),
    BodyBattery(DetailMetric.BodyBattery),
    Stress(DetailMetric.Stress),
}

/**
 * One row of the card: [recent] over the [days] of the shown period against [before], the same days
 * of the period before it, both as they are shown.
 */
data class ComparedRow(
    val kind: ComparedKind,
    val recent: Double,
    val before: Double,
    val change: Change,
    val days: ComparedDays,
)

/**
 * The comparison card: [rows] are the metrics that changed, at most [MAX_ROWS] of them, those that
 * changed most against their own threshold. Empty when every compared metric is about the same.
 */
data class PeriodChanges(val rows: List<ComparedRow>, val days: ComparedDays) {
    companion object {
        const val MAX_ROWS = 3

        /** Threshold of the activity time, in percent (docs/health.md section 2). */
        private const val TIME_THRESHOLD = 10.0

        /**
         * The card of the [compared] metrics; null without one that has a value in both periods.
         * [days] are the completed days of the shown period, of which the card names as many as
         * every metric has.
         */
        fun of(compared: Map<ComparedKind, Compared>, days: DateRange): PeriodChanges? {
            val rows = compared.mapNotNull { (kind, value) -> row(kind, value) }
            if (rows.isEmpty()) return null
            val changed = rows.filter { it.change.direction != Direction.Same }
                .sortedByDescending { strength(it) }
                .take(MAX_ROWS)
                .sortedBy { it.kind }
            val fewest = rows.map { it.days }.filter { it.range == days }.minByOrNull { it.worn }
            return PeriodChanges(changed, fewest ?: ComparedDays(days))
        }

        private fun row(kind: ComparedKind, compared: Compared): ComparedRow? {
            val days = compared.days ?: return null
            if (kind.metric == null) return timeRow(kind, compared, days)
            return compared.change(kind.metric)
                ?.let { ComparedRow(kind, it.recent, it.before, it.change, days) }
        }

        /** The activity time in full minutes, as it is shown. */
        private fun timeRow(kind: ComparedKind, time: Compared, days: ComparedDays): ComparedRow? {
            val recent = time.current?.let(MetricChange::fullMinutes) ?: return null
            val before = time.previous?.let(MetricChange::fullMinutes) ?: return null
            return TrendMath
                .change(recent, before, TIME_THRESHOLD, Polarity.Neutral, percent = true)
                ?.let { ComparedRow(kind, recent, before, it, days) }
        }

        /** How many times its threshold a metric has moved, so percent, minutes and bpm compare. */
        private fun strength(row: ComparedRow): Double {
            val metric = row.kind.metric
            val threshold = when {
                metric == null -> TIME_THRESHOLD
                metric == DetailMetric.Sleep -> UsualBand.SLEEP_SECONDS
                else -> metric.threshold
            }
            return abs(row.change.delta) / threshold
        }
    }
}
