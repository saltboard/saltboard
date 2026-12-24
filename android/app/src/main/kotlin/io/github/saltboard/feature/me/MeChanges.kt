// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.runtime.Immutable
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.metric.Vo2Medians
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.WornDays
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.model.DailySummaryV2
import java.time.LocalDate
import kotlin.math.floor

/*
 * "Over the last months" and "Below the reference" (docs/ux-me.md section 5, rules: docs/health.md
 * section 2.4). Pure Kotlin; unit-tested in MeChangesTest.
 */

/** Where a metric stands against the time before, in the order of the card. */
enum class ChangeGroup {
    /** Only a metric with one better direction for everybody ([ChangeRules.isImproving]). */
    Improving,

    /** Higher than before, without a verdict. */
    Higher,

    /** Lower than before, without a verdict. */
    Lower,

    /** The change is smaller than the metric's threshold. */
    Steady,
}

/**
 * One metric over the last weeks ([recent]) and [before], both rounded as they are shown, so the
 * [change] is what a reader gets from the two numbers. Sleep in seconds, intensity minutes a week.
 */
@Immutable
data class ChangeRow(
    val metric: DetailMetric,
    val recent: Double,
    val before: Double,
    val change: Change,
) {
    /** The range of the detail that shows the days this row speaks of. */
    val range: DetailRange
        get() = if (metric.isFitnessEstimate) DetailRange.D90 else DetailRange.D30
}

/**
 * The card "Over the last months".
 *
 * @property groups the rows by [ChangeGroup]; a group without rows is not there.
 * @property hrv on how many days Garmin called the HRV balanced: Garmin's word, without a change.
 * @property partial a request behind the card failed, so rows may be missing.
 */
@Immutable
data class MeChanges(
    val groups: Map<ChangeGroup, List<ChangeRow>>,
    val hrv: HrvStatusShare?,
    val partial: Boolean,
)

/** [value] of [metric] lies below the reference for adults: minutes a week or seconds a night. */
@Immutable
data class BelowReference(val metric: DetailMetric, val value: Double)

/** The thresholds, windows and least days of docs/health.md section 2.4. */
object ChangeRules {
    const val DAYS_A_WEEK = 7

    /** The days before the last [TrendMath.BASELINE_DAYS] that they are compared with. */
    const val BEFORE_DAYS = 90

    /** Days or nights with a value that the days before need: half of them. */
    const val BEFORE_MIN_DAYS = 45

    /** The full weeks (Monday to Sunday) of the intensity minutes, and those before them. */
    const val WEEKS = 4
    const val WEEKS_BEFORE = 12

    /** Worn days the weeks need: as many as three of the four, and eight of the twelve. */
    const val WEEKS_MIN_DAYS = 3 * DAYS_A_WEEK
    const val WEEKS_BEFORE_MIN_DAYS = 8 * DAYS_A_WEEK

    /** The references are for adults. */
    const val ADULT_YEARS = 18

    /**
     * The mean of [recent] against that of [before], each with at least so many values
     * ([minRecent], [minBefore]) and rounded by [shown] first. Null with too few, and for a
     * percentage of nothing.
     */
    internal fun compare(
        metric: DetailMetric,
        recent: List<Double?>,
        before: List<Double?>,
        minRecent: Int = TrendMath.BASELINE_MIN_VALID_DAYS,
        minBefore: Int = BEFORE_MIN_DAYS,
        shown: (Double) -> Double = ::whole,
    ): ChangeRow? {
        val now = TrendMath.baseline(recent, minRecent)?.let(shown) ?: return null
        val then = TrendMath.baseline(before, minBefore)?.let(shown) ?: return null
        val threshold =
            if (metric == DetailMetric.Sleep) UsualBand.SLEEP_SECONDS else metric.threshold
        val change = if (metric.percentChange) {
            TrendMath.change(now, then, threshold, Polarity.Neutral, percent = true)
        } else {
            // Decimals do not add up in binary: exactly at the threshold must count.
            TrendMath.change(tenths(now - then), 0.0, threshold, Polarity.Neutral)
        }
        return change?.let { ChangeRow(metric, now, then, it) }
    }

    /**
     * Whether [row] is an improvement: VO2max up, fitness age down, and intensity minutes up from
     * under the reference of the WHO ([everyHalfUp]: in both halves of the last weeks, so that one
     * strong week alone is higher, not better). For steps, sleep and resting heart rate the better
     * direction depends on the person, so they never are.
     */
    internal fun isImproving(row: ChangeRow, everyHalfUp: Boolean): Boolean = when (row.metric) {
        DetailMetric.Vo2Max -> row.change.direction == Direction.Up

        DetailMetric.FitnessAge -> row.change.direction == Direction.Down

        DetailMetric.Intensity ->
            row.change.direction == Direction.Up && everyHalfUp &&
                row.before < TrendMath.WHO_WEEKLY_INTENSITY_MINUTES

        else -> false
    }

    internal fun whole(value: Double): Double = floor(value + 0.5)

    internal fun tenths(value: Double): Double = whole(value * 10) / 10

    /** Seconds in whole minutes, as a duration shows them. */
    internal fun wholeMinutes(seconds: Double): Double = whole(seconds / 60) * 60
}

/** Builds [MeChanges] and the [BelowReference] rows on [today] from what has arrived. */
internal class MeChangesBuilder(private val parts: MeParts) {
    private val today = parts.today

    /** Every day on hand, the last weeks and the days before them. */
    private val days: Map<LocalDate, DailySummaryV2> =
        parts.daysBefore?.valueOrNull.orEmpty().plus(parts.days?.valueOrNull.orEmpty())
            .mapNotNull { day -> TrendMath.parseDate(day.calendarDate)?.let { it to day } }.toMap()

    private val worn: Set<String> =
        WornDays.of(days.values.toList()).mapNotNull { it.calendarDate }.toSet()

    private val nights: Map<LocalDate, Double> =
        parts.nightsBefore?.valueOrNull.orEmpty().plus(parts.nights?.valueOrNull.orEmpty())
            .mapNotNull { night ->
                val seconds = night.sleepTimeSeconds?.takeIf { it > 0 } ?: return@mapNotNull null
                TrendMath.parseDate(night.calendarDate)?.let { it to seconds.toDouble() }
            }.toMap()

    /** The last completed day, and the last night, which is over. */
    private val lastDays = DateRange.lastDays(today.minusDays(1), TrendMath.BASELINE_DAYS)
    private val lastNights = DateRange.lastDays(today, TrendMath.BASELINE_DAYS)

    /** Monday of the running week: the full weeks end the day before. */
    private val monday = DateRange.isoWeek(today).start
    private val weeks = DateRange.lastDays(
        monday.minusDays(1),
        ChangeRules.WEEKS * ChangeRules.DAYS_A_WEEK,
    )

    private fun before(range: DateRange, count: Int = ChangeRules.BEFORE_DAYS) =
        DateRange.lastDays(range.start.minusDays(1), count)

    private fun daily(range: DateRange, value: (DailySummaryV2) -> Double?): List<Double?> =
        range.days().map { days[it]?.let(value) }

    private fun DailySummaryV2.ifWorn(value: Double?): Double? =
        value.takeIf { calendarDate in worn }

    // ------------------------------------------------------------------ the changes

    /**
     * The card with VO2max from the strong card ([recentVo2]), so that both always say the same.
     * It waits for every request behind it, unless the last weeks have too few days to compare.
     */
    fun changes(recentVo2: Vo2Medians?): Section<MeChanges> {
        val needed = listOf(parts.days, parts.nights, parts.hrv, parts.vo2, parts.fitnessAge)
        val compared = listOf(parts.daysBefore, parts.nightsBefore)
        val waits = needed.any { it == null } || (!parts.isNew && compared.any { it == null })
        if (waits) return Section.Loading
        val rows = listOfNotNull(
            recentVo2?.let { ChangeRow(DetailMetric.Vo2Max, it.recent, it.before, it.change) },
            fitnessAge(),
            intensity(),
            steps(),
            sleep(),
            restingHr(),
        )
        val hrv = hrv()
        val error = (needed + compared).firstNotNullOfOrNull { it?.errorOrNull }
        return when {
            rows.isNotEmpty() || hrv != null ->
                Section.Shown(MeChanges(grouped(rows), hrv, partial = error != null))

            error != null -> Section.Failed(error)

            else -> Section.Hidden
        }
    }

    private fun grouped(rows: List<ChangeRow>): Map<ChangeGroup, List<ChangeRow>> {
        val byGroup = rows.groupBy { row ->
            when {
                row.change.direction == Direction.Same -> ChangeGroup.Steady
                ChangeRules.isImproving(row, everyHalfUp(row)) -> ChangeGroup.Improving
                row.change.direction == Direction.Up -> ChangeGroup.Higher
                else -> ChangeGroup.Lower
            }
        }
        return ChangeGroup.entries.mapNotNull { g -> byGroup[g]?.let { g to it } }.toMap()
    }

    /** Medians with one decimal and from as many values as those of VO2max ([Vo2Trend]). */
    private fun fitnessAge(): ChangeRow? {
        if (parts.fitnessAge?.valueOrNull?.age == null) return null
        fun half(end: LocalDate): Double? {
            val range = DateRange.lastDays(end, Vo2Trend.HALF_DAYS)
            val ages = parts.pastAges.filterKeys { it in range }.values.toList()
            return ages.takeIf { it.size >= Vo2Trend.MIN_ESTIMATES }?.let(TrendMath::median)
        }
        val recent = half(today) ?: return null
        val before = half(today.minusDays(Vo2Trend.HALF_DAYS.toLong())) ?: return null
        return ChangeRules.compare(DetailMetric.FitnessAge, listOf(recent), listOf(before), 1, 1) {
            ChangeRules.tenths(it)
        }
    }

    private fun steps(): ChangeRow? {
        val value = { day: DailySummaryV2 -> day.ifWorn(day.movement?.steps?.value) }
        return ChangeRules.compare(
            DetailMetric.Steps,
            daily(lastDays, value),
            daily(before(lastDays), value),
        )
    }

    private fun restingHr(): ChangeRow? = ChangeRules.compare(
        DetailMetric.HeartRate,
        daily(lastDays, ::restingHrOf),
        daily(before(lastDays), ::restingHrOf),
    )

    private fun sleep(): ChangeRow? = ChangeRules.compare(
        DetailMetric.Sleep,
        lastNights.days().map { nights[it] },
        before(lastNights).days().map { nights[it] },
        shown = ChangeRules::wholeMinutes,
    )

    private fun intensityOf(day: DailySummaryV2): Double? =
        day.ifWorn(day.intensityMinutes?.total?.toDouble())

    private fun intensityBefore(): List<Double?> =
        daily(before(weeks, ChangeRules.WEEKS_BEFORE * ChangeRules.DAYS_A_WEEK), ::intensityOf)

    /** Minutes a week over the full weeks, from their worn days alone. */
    private fun intensity(): ChangeRow? = ChangeRules.compare(
        DetailMetric.Intensity,
        daily(weeks, ::intensityOf),
        intensityBefore(),
        ChangeRules.WEEKS_MIN_DAYS,
        ChangeRules.WEEKS_BEFORE_MIN_DAYS,
        ::aWeek,
    )

    private fun aWeek(aDay: Double): Double = ChangeRules.whole(aDay * ChangeRules.DAYS_A_WEEK)

    private fun everyHalfUp(row: ChangeRow): Boolean = daily(weeks, ::intensityOf)
        .chunked(weeks.dayCount / 2)
        .all { half -> TrendMath.mean(half)?.let { aWeek(it) > row.before } == true }

    /**
     * The days that Garmin called balanced among those with a status: a night without the watch is
     * no unbalanced one.
     */
    private fun hrv(): HrvStatusShare? {
        val statuses = parts.hrv?.valueOrNull.orEmpty().mapNotNull { day ->
            val status = HrvStatusMath.known(day.status) ?: return@mapNotNull null
            TrendMath.parseDate(day.calendarDate)?.takeIf { it in lastNights }?.let { it to status }
        }.toMap()
        if (statuses.size < HrvStatusMath.MONTH_MIN_DAYS) return null
        return HrvStatusMath.share(HrvStatusMath.BALANCED, statuses.keys.toList()) {
            statuses[it]
        }
    }

    // ------------------------------------------------------------------ the references

    /**
     * What lies below its reference for adults: at most two rows, and only from enough days. Empty
     * until every request it reads has ended, for a person under 18, and while the request that
     * tells the age has failed. Garmin may answer without an age: the rows name whom they are for.
     *
     * Intensity minutes that are improving are not here: one card would praise what the next one
     * finds too low.
     */
    fun belowReference(): List<BelowReference> {
        val read = listOf(parts.days, parts.nights, parts.daysBefore)
        val age = parts.fitnessAge?.valueOrNull
        if (read.any { it == null } || age == null) return emptyList()
        if (age.actualAge != null && age.actualAge < ChangeRules.ADULT_YEARS) return emptyList()
        val improving = intensity()?.let { ChangeRules.isImproving(it, everyHalfUp(it)) } == true
        val minutes = TrendMath.baseline(daily(weeks, ::intensityOf), ChangeRules.WEEKS_MIN_DAYS)
            ?.let(::aWeek)
            ?.takeIf { it < TrendMath.WHO_WEEKLY_INTENSITY_MINUTES && !improving }
        val sleep = TrendMath.baseline(lastNights.days().map { nights[it] })
            ?.let(ChangeRules::wholeMinutes)
            ?.takeIf { it < TrendMath.SHORT_NIGHT_SECONDS }
        return listOfNotNull(
            minutes?.let { BelowReference(DetailMetric.Intensity, it) },
            sleep?.let { BelowReference(DetailMetric.Sleep, it) },
        )
    }
}

/**
 * The last weeks of these parts have too few days for the person's usual, neither worn ones nor
 * ones with a resting heart rate, which some watches do not measure: nothing can be compared yet,
 * so nothing older is asked for and no card waits.
 */
internal val MeParts.isNew: Boolean
    get() = days?.valueOrNull?.let { read ->
        maxOf(WornDays.of(read).size, read.count { restingHrOf(it) != null }) <
            TrendMath.BASELINE_MIN_VALID_DAYS
    } == true

/** The resting heart rate of [day]; null without one. */
internal fun restingHrOf(day: DailySummaryV2): Double? =
    day.heartRate?.restingValue?.takeIf { it > 0 }?.toDouble()
