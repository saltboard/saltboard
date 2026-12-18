// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.CompositionChange
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.CompositionReading
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.LatestWeighIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/*
 * Pure logic of the metric detail screen (docs/ux-metric-detail.md), unit-tested in MetricDetailModelTest:
 * metric configuration, ranges, aligned fetch chunks, the history series (1Y = weekly means), min/avg/max,
 * the 28-day baseline and the hero change.
 */

/**
 * The Weight hero's weigh-in ([MetricDetailMath.heroWeighIn]): its own day, [weight] and [muscle]
 * in the shown unit (kg or lb), body fat and body water in percent (null when the scale did not
 * measure them), and whether it is out of date for the selected day ([WeighInAge]: muted, with the
 * history icon).
 */
data class HeroWeighIn(
    val date: LocalDate,
    val weight: Double,
    val bodyFatPercent: Double?,
    val muscle: Double?,
    val outOfDate: Boolean,
    val bodyWaterPercent: Double? = null,
)

/**
 * Where the Weight hero's backwards search ([io.github.saltboard.data.repository.WeighInSearch])
 * stands: it runs only when the loaded days hold no weigh-in on or before the selected day.
 */
enum class WeighInSearchState {
    /** Not running and nothing to report: not needed, not started yet, or it found a weigh-in. */
    Idle,

    /** Running: only the hero waits for it. */
    Searching,

    /**
     * No weigh-in in its look-back
     * ([io.github.saltboard.data.repository.WeighInSearch.LOOK_BACK_YEARS] years).
     */
    None,

    /** It failed and nothing for the hero is cached; Retry runs only the search again. */
    Failed,
}

/** What the Weight hero shows under its value ([MetricDetailMath.weightHeroLine]). */
enum class WeightHeroLine {
    /** The weigh-in's date line and its composition line. */
    WeighIn,

    /** The weigh-in is not known yet: a placeholder as tall as the date line. */
    Loading,

    /** "No weigh-ins in the last 5 years", with the "Add a weigh-in" hint below the hero. */
    None,

    /** "Couldn't load weigh-ins" with Retry; never [None], the account may have weigh-ins. */
    Failed,

    /** The usual reason under a `—` hero ([MetricEmptyRules.heroGap]). */
    Gap,
}

/** Accumulated history of one metric, by calendar date. */
data class HistoryData(
    val primary: Map<LocalDate, Double> = emptyMap(),
    /** Second series: HRV 7-day average, lowest SpO2, Body Battery low, sleep score. */
    val secondary: Map<LocalDate, Double> = emptyMap(),
    /** Garmin's word for the day: HRV status, sleep score qualifier. */
    val labels: Map<LocalDate, String> = emptyMap(),
    /** Garmin's band per day (HRV balanced range). */
    val bandLow: Map<LocalDate, Double> = emptyMap(),
    val bandHigh: Map<LocalDate, Double> = emptyMap(),
    /** Goal per day (steps goal, sleep need in hours). */
    val goal: Map<LocalDate, Double> = emptyMap(),
    /** The number Garmin itself shows for the day, when it differs from [primary] (VO2max: integer value). */
    val display: Map<LocalDate, Double> = emptyMap(),
    /** The number Garmin shows for [secondary] (VO2max: the cycling integer value). */
    val secondaryDisplay: Map<LocalDate, Double> = emptyMap(),
    /** Weight: body fat in percent of the day's last weigh-in (never unit-converted). */
    val bodyFat: Map<LocalDate, Double> = emptyMap(),
    /** Weight: muscle mass of the day's last weigh-in, in kg (converted with the weight). */
    val muscle: Map<LocalDate, Double> = emptyMap(),
    /** Weight: body water in percent of the day's last weigh-in (never unit-converted). */
    val bodyWater: Map<LocalDate, Double> = emptyMap(),
    /**
     * Body Battery: the overnight charge of the night ending on the day (the wake-up day), in
     * points; a night without one is missing (#48).
     */
    val charge: Map<LocalDate, Double> = emptyMap(),
) {
    operator fun plus(other: HistoryData) = HistoryData(
        primary + other.primary,
        secondary + other.secondary,
        labels + other.labels,
        bandLow + other.bandLow,
        bandHigh + other.bandHigh,
        goal + other.goal,
        display + other.display,
        secondaryDisplay + other.secondaryDisplay,
        bodyFat + other.bodyFat,
        muscle + other.muscle,
        bodyWater + other.bodyWater,
        charge + other.charge,
    )
}

/**
 * Factor from the value the history stores to the one shown in [units] (docs/ux-units.md 4):
 * distance is stored in km (shown in km or mi), weight in kg (kg or lb); every other metric has no
 * unit to convert (1.0).
 */
fun DetailMetric.displayFactor(units: UnitSystem): Double = when (this) {
    DetailMetric.Distance -> units.distance(1000.0)
    DetailMetric.Weight -> units.weight(1.0)
    else -> 1.0
}

/**
 * Every value of the history times [factor] (labels, body fat and body water percent unchanged);
 * the same instance for 1.0.
 */
fun HistoryData.scaled(factor: Double): HistoryData {
    if (factor == 1.0) return this
    fun Map<LocalDate, Double>.times() = mapValues { it.value * factor }
    return copy(
        primary = primary.times(),
        secondary = secondary.times(),
        bandLow = bandLow.times(),
        bandHigh = bandHigh.times(),
        goal = goal.times(),
        display = display.times(),
        muscle = muscle.times(),
    )
}

/**
 * The state with its history in [units]: the hero, change, chart axes, tooltips and min/avg/max
 * all read the converted values, so the screen never converts on its own.
 */
fun MetricDetailUiState.inUnits(units: UnitSystem): MetricDetailUiState {
    val factor = metric.displayFactor(units)
    return if (factor == 1.0) this else copy(history = history.scaled(factor))
}

/**
 * A sparse level series on a day axis (VO2max estimates, fitness-age samples): [points] are (day index from the
 * window start, value) inside the window, oldest first. [carryFrom] is where the dashed "no new estimate since"
 * segment starts (index, value), drawn to the window end; null when the last point is the window's last day.
 */
data class LevelSeries(
    val points: List<Pair<Int, Double>>,
    val carryFrom: Pair<Int, Double>?,
    /** True when the window has no point of its own and only an older value is carried across it. */
    val onlyCarried: Boolean,
)

data class RangeStats(val min: Double, val avg: Double, val max: Double, val validDays: Int)

/** Baseline: 28-day mean before the selected day; valid with at least 14 values. */
data class Baseline(val mean: Double, val validDays: Int)

/** One plotted bar/point: a day, or (1Y) an ISO week ending on [end]. */
data class HistoryPoint(
    val start: LocalDate,
    val end: LocalDate,
    val value: Double?,
    val secondary: Double?,
    val low: Double?,
)

object MetricDetailMath {
    /** Days shown for [range] ending on [date]. */
    fun window(date: LocalDate, range: DetailRange): DateRange =
        DateRange.lastDays(date, range.days)

    /**
     * Days to fetch: the window plus the 28 baseline days before the selected date. VO2max fetches one extra
     * 28-day block before the window instead: the value before the range starts its line and its change.
     */
    fun fetchWindow(date: LocalDate, range: DetailRange, metric: DetailMetric? = null): DateRange {
        val shown = window(date, range)
        if (metric ==
            DetailMetric.Vo2Max
        ) {
            return DateRange(shown.start.minusDays(TrendMath.BASELINE_DAYS.toLong()), date)
        }
        val baselineStart = date.minusDays(TrendMath.BASELINE_DAYS.toLong())
        return DateRange(
            if (baselineStart.isBefore(shown.start)) baselineStart else shown.start,
            date,
        )
    }

    /**
     * The resolved dates of [window] for the History card header (docs/ux-metric-detail.md): `4 Nov – 3 Dec` up
     * to 90 days, `Dec 2025 – Dec 2026` for 1Y and All. With [monthsOnly] (weekly samples) short ranges read
     * `Sep – Dec`. The year is added to short ranges that cross a year boundary.
     */
    fun rangeLabel(
        window: DateRange,
        range: DetailRange,
        monthsOnly: Boolean = false,
        locale: Locale = Format.locale(),
    ): String {
        val skeleton = when {
            range.isLong -> DateSkeleton.MONTH_YEAR_SHORT
            monthsOnly -> DateSkeleton.MONTH_SHORT
            window.start.year != window.endInclusive.year -> DateSkeleton.DAY_MONTH_YEAR
            else -> DateSkeleton.DAY_MONTH
        }
        return Format.dateRange(window.start, window.endInclusive, skeleton, locale)
    }

    /** Day index of [date] in [window] (0 = its first day). */
    fun dayIndex(window: DateRange, date: LocalDate): Int =
        ChronoUnit.DAYS.between(window.start, date).toInt()

    /**
     * The [values] of a sparse level metric inside [window] plus its dashed carry-forward
     * (ux-fitness-metrics.md section 3): from the last value in the window, or from the latest value before the
     * window when it has none, to the window end. Null when there is nothing on or before the window end.
     */
    fun levelSeries(values: Map<LocalDate, Double>, window: DateRange): LevelSeries? {
        val inside = values.filterKeys { it in window }.toSortedMap()
        val last = window.endInclusive
        if (inside.isEmpty()) {
            val older = latestOnOrBefore(values, window.start.minusDays(1)) ?: return null
            return LevelSeries(emptyList(), 0 to older.second, onlyCarried = true)
        }
        val points = inside.map { (d, v) -> dayIndex(window, d) to v }
        val (lastDate, lastValue) = inside.entries.last().toPair()
        val carry = if (lastDate == last) null else dayIndex(window, lastDate) to lastValue
        return LevelSeries(points, carry, onlyCarried = false)
    }

    /**
     * X labels of a day-axis chart over [window]: every 7th day counted back from the end (≤ 30 days), month
     * starts (90 days), quarter starts (1Y) or year starts (All).
     */
    fun dayAxisLabels(
        window: DateRange,
        range: DetailRange,
        locale: Locale = Format.locale(),
    ): List<ChartLabel> {
        val days = window.days()
        return days.mapIndexedNotNull { i, d ->
            val text = when (range) {
                DetailRange.D7, DetailRange.D30 -> if ((days.size - 1 - i) % 7 ==
                    0
                ) {
                    Format.digits(d.dayOfMonth.toLong())
                } else {
                    null
                }

                DetailRange.D90 -> if (d.dayOfMonth ==
                    1
                ) {
                    d.month.getDisplayName(TextStyle.SHORT, locale)
                } else {
                    null
                }

                DetailRange.Y1 -> if (d.dayOfMonth == 1 &&
                    (d.monthValue - 1) % 3 == 0
                ) {
                    d.month.getDisplayName(TextStyle.SHORT, locale)
                } else {
                    null
                }

                DetailRange.All -> if (d.dayOfYear == 1) Format.digits(d.year.toLong()) else null
            }
            text?.let { ChartLabel(i.toDouble(), it) }
        }
    }

    /**
     * Fetch chunks covering [window], aligned to fixed blocks of [chunkDays] (epoch-day multiples) so that
     * the same request (and cache key) is reused when the date or range changes. Newest first; clipped to [today].
     */
    fun chunks(window: DateRange, chunkDays: Int, today: LocalDate): List<DateRange> {
        val first = Math.floorDiv(window.start.toEpochDay(), chunkDays.toLong())
        val last = Math.floorDiv(window.endInclusive.toEpochDay(), chunkDays.toLong())
        return (last downTo first).mapNotNull { block ->
            val start = LocalDate.ofEpochDay(block * chunkDays)
            DateRange(start, start.plusDays(chunkDays - 1L)).clipTo(today)
        }
    }

    /** Min / mean / max of the values that exist (missing days are gaps, not zeros). */
    fun stats(values: List<Double?>): RangeStats? {
        val valid = values.filterNotNull()
        if (valid.isEmpty()) return null
        return RangeStats(valid.min(), valid.average(), valid.max(), valid.size)
    }

    /** 28-day mean of the days before [date]; null below 14 valid days (health.md: baseline validity). */
    fun baseline(values: Map<LocalDate, Double>, date: LocalDate): Baseline? {
        val days = (1..TrendMath.BASELINE_DAYS).mapNotNull { values[date.minusDays(it.toLong())] }
        val mean = TrendMath.baseline(days) ?: return null
        return Baseline(mean, days.size)
    }

    /**
     * Ranges on which sleep and VO2max draw their usual band: the trend ranges (90D, 1Y), where a
     * usual range reads over weeks and months. Resting HR and HRV draw theirs on every range.
     */
    val TREND_BAND_RANGES = setOf(DetailRange.D90, DetailRange.Y1)

    /**
     * The usual band behind the History chart (docs/ux-metric-detail.md "Usual band"), or null:
     * resting HR the 28-day usual ± 3 bpm and HRV Garmin's balanced range of the latest night on
     * or before [date], on every range; on [TREND_BAND_RANGES] also sleep, the 28-day usual
     * ± 20 min, and VO2max, the mean of the estimates in [vo2] within the shown range ± 1.
     * Resting HR and sleep need a valid baseline ([baseline]).
     */
    fun usualBand(
        metric: DetailMetric,
        history: HistoryData,
        date: LocalDate,
        range: DetailRange,
        vo2: Map<LocalDate, Double> = history.primary,
    ): ClosedFloatingPointRange<Double>? {
        val trend = range in TREND_BAND_RANGES
        return when (metric) {
            DetailMetric.HeartRate ->
                UsualBand.around(baseline(history.primary, date)?.mean, UsualBand.RESTING_HR_BPM)

            DetailMetric.Hrv -> latestOnOrBefore(history.bandLow, date)?.let { (day, low) ->
                UsualBand.balanced(low, history.bandHigh[day])
            }

            DetailMetric.Sleep -> if (trend) {
                UsualBand.around(baseline(history.primary, date)?.mean, UsualBand.SLEEP_HOURS)
            } else {
                null
            }

            DetailMetric.Vo2Max -> if (trend) {
                val shown = window(date, range)
                UsualBand.vo2Max(vo2.filterKeys { it in shown }.values)
            } else {
                null
            }

            else -> null
        }
    }

    /** The fixed reference line of the Sleep chart: 7 h, the adult guideline (docs/health.md). */
    const val SLEEP_GUIDE_HOURS = TrendMath.SHORT_NIGHT_SECONDS / 3600.0

    /**
     * True when the Sleep History chart is a line over the usual band (the [TREND_BAND_RANGES]):
     * on a 0–12 h bar axis the ± 20 min band is a thin strip hidden behind the bars, while a
     * line on an axis fitted to the nights shows it, like every other banded chart (#131, #135).
     * The shorter ranges keep one bar per night.
     */
    fun sleepAsLine(range: DetailRange): Boolean = range in TREND_BAND_RANGES

    /**
     * Garmin's sleep need of the selected night (hours) as the Sleep chart's dotted line, only on
     * the bar ranges: one night's need drawn across 90 nights or a year would read as a constant
     * target (#135). Null when Garmin sent none for the night.
     */
    fun sleepNeedLine(history: HistoryData, date: LocalDate, range: DetailRange): Double? =
        if (sleepAsLine(range)) null else history.goal[date]

    /**
     * Three whole-hour gridlines for the Sleep line chart covering [values] (the nights, the 7 h
     * line and the band), at least 2 h apart in total, so the axis never repeats a rounded label.
     */
    fun sleepHourTicks(values: List<Double>): List<Double> {
        val low = kotlin.math.floor(values.minOrNull() ?: SLEEP_GUIDE_HOURS)
        val high = kotlin.math.ceil(values.maxOrNull() ?: SLEEP_GUIDE_HOURS)
        val step = kotlin.math.ceil(((high - low) / 2.0).coerceAtLeast(1.0))
        return listOf(low, low + step, low + 2 * step)
    }

    /** Change of the day's value vs the baseline, with the metric's threshold and polarity. */
    fun changeVsUsual(metric: DetailMetric, value: Double?, baseline: Baseline?): Change? =
        TrendMath.change(
            value,
            baseline?.mean,
            metric.threshold,
            metric.polarity,
            percent = metric.percentChange,
        )

    /**
     * The plotted series for [range] ending on [date]: one point per day, or for 1Y one point per ISO week
     * (mean of the valid days, or the total for [DetailMetric.weeklyTotal]). Weeks are clipped to the window.
     */
    fun series(
        metric: DetailMetric,
        data: HistoryData,
        date: LocalDate,
        range: DetailRange,
    ): List<HistoryPoint> {
        val days = window(date, range).days()
        if (!range.isLong) {
            return days.map { d ->
                HistoryPoint(d, d, data.primary[d], data.secondary[d], data.secondary[d])
            }
        }
        return days.groupBy { it.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) }
            .entries
            .sortedBy { it.key.toEpochDay() }
            .map { (_, weekDays) ->
                val values = weekDays.map { data.primary[it] }
                val secondary = weekDays.map { data.secondary[it] }
                val value = if (metric.weeklyTotal) {
                    TrendMath.sum(
                        values,
                    )
                } else {
                    TrendMath.mean(values)
                }
                HistoryPoint(
                    weekDays.first(),
                    weekDays.last(),
                    value,
                    TrendMath.mean(secondary),
                    TrendMath.mean(secondary),
                )
            }
    }

    /** Index of the point containing [date], for the highlighted bar. */
    fun indexOf(points: List<HistoryPoint>, date: LocalDate): Int? =
        points.indexOfFirst { !date.isBefore(it.start) && !date.isAfter(it.end) }.takeIf { it >= 0 }

    /**
     * The loaded VO2max estimates of [sport], oldest first, with Garmin's integer
     * ([HistoryData.display] for running, [HistoryData.secondaryDisplay] for cycling), as
     * [FitnessMath.vo2Estimates] reads them.
     */
    fun vo2Estimates(history: HistoryData, sport: Vo2Sport): List<Vo2Estimate> {
        val cycling = sport == Vo2Sport.Cycling
        val values = if (cycling) history.secondary else history.primary
        val shown = if (cycling) history.secondaryDisplay else history.display
        return values.toSortedMap().map { (date, precise) ->
            Vo2Estimate(date, precise, FitnessMath.roundHalfUp(shown[date] ?: precise), sport)
        }
    }

    /** Latest value on or before [date] (weight: the last weigh-in). */
    fun latestOnOrBefore(
        values: Map<LocalDate, Double>,
        date: LocalDate,
    ): Pair<LocalDate, Double>? =
        values.filterKeys { !it.isAfter(date) }.maxByOrNull { it.key }?.toPair()

    /**
     * The weigh-in the Weight hero shows: the latest on or before [date] among the loaded
     * [weighIns] (with the weigh-in Garmin names before each chunk and the one the backwards search
     * found), picked by [LatestWeighIn]. The hero labels its own day ("Last weigh-in 14 Jan"), never
     * the selected day, so an older weigh-in never reads as that day's. [factor] converts kg to the
     * shown unit.
     */
    fun heroWeighIn(
        weighIns: List<WeightEntry>,
        date: LocalDate,
        factor: Double = 1.0,
    ): HeroWeighIn? {
        val entry = LatestWeighIn.of(weighIns, date) ?: return null
        val day = entry.localDate!!
        val reading = BodyCompositionMath.readings(listOf(entry)).firstOrNull()
        return HeroWeighIn(
            date = day,
            weight = entry.weightKg!! * factor,
            bodyFatPercent = reading?.fatPercent,
            muscle = reading?.muscleKg?.times(factor),
            outOfDate = WeighInAge.isOutOfDate(day, date),
            bodyWaterPercent = reading?.waterPercent,
        )
    }

    /**
     * The Weight hero's line under its value (docs/ux-metric-detail.md "Weight"): the [weighIn]
     * when there is one; a placeholder while the history or the [search] runs; the search's failure
     * on any day; "No weigh-ins in the last 5 years" only on today ([isToday]), where "the last 5
     * years" are the search's look-back; otherwise the usual gap.
     */
    fun weightHeroLine(
        weighIn: HeroWeighIn?,
        search: WeighInSearchState,
        historyLoading: Boolean,
        isToday: Boolean,
    ): WeightHeroLine = when {
        weighIn != null -> WeightHeroLine.WeighIn
        historyLoading || search == WeighInSearchState.Searching -> WeightHeroLine.Loading
        search == WeighInSearchState.Failed -> WeightHeroLine.Failed
        search == WeighInSearchState.None && isToday -> WeightHeroLine.None
        else -> WeightHeroLine.Gap
    }

    /** The daily values of [metric] (Weight detail metric switch, ux-metric-detail.md "Weight"). */
    fun compositionValues(history: HistoryData, metric: CompositionMetric): Map<LocalDate, Double> =
        when (metric) {
            CompositionMetric.Weight -> history.primary
            CompositionMetric.BodyFat -> history.bodyFat
            CompositionMetric.Muscle -> history.muscle
            CompositionMetric.BodyWater -> history.bodyWater
        }

    /**
     * The switch's choices: Weight plus Body fat / Muscle / Body water when loaded; empty when
     * weight is all there is (no switch).
     */
    fun compositionMetrics(history: HistoryData): List<CompositionMetric> = buildList {
        add(CompositionMetric.Weight)
        if (history.bodyFat.isNotEmpty()) add(CompositionMetric.BodyFat)
        if (history.muscle.isNotEmpty()) add(CompositionMetric.Muscle)
        if (history.bodyWater.isNotEmpty()) add(CompositionMetric.BodyWater)
    }.takeIf { it.size > 1 } ?: emptyList()

    /**
     * The Body Battery switch's choices: Daily range and Overnight charge once a loaded day has a
     * charge; empty (no switch) for a watch that reports none.
     */
    fun bodyBatteryViews(history: HistoryData): List<BodyBatteryView> =
        if (history.charge.isEmpty()) emptyList() else BodyBatteryView.entries.toList()

    /** Daily composition readings inside [window], in the history's units (kg or lb). */
    fun compositionReadings(history: HistoryData, window: DateRange): List<CompositionReading> =
        history.primary.filterKeys { it in window }.toSortedMap().map { (day, weight) ->
            CompositionReading(day, weight, history.bodyFat[day], history.muscle[day])
        }

    /**
     * The composition change card of [range] ending on [date] (§E.3): only for 30D and longer;
     * null when [BodyCompositionMath.change] finds too few weigh-ins. [threshold] is 0.5 kg in the
     * history's units.
     */
    fun compositionChange(
        history: HistoryData,
        date: LocalDate,
        range: DetailRange,
        threshold: Double = BodyCompositionMath.MASS_THRESHOLD_KG,
    ): CompositionChange? {
        if (range.days < DetailRange.D30.days) return null
        val readings = compositionReadings(history, window(date, range))
        return BodyCompositionMath.change(readings, threshold)
    }

    /** The day the "Show day" button opens for a point: its last day, never after today. */
    fun dayOf(point: HistoryPoint, today: LocalDate): LocalDate =
        if (point.end.isAfter(today)) today else point.end
}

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
}

/**
 * The empty and zero rules of the metric detail screen (docs/ux-empty-states.md section 6):
 * counters show 0 for a day Garmin answered for, measurements show "—" with a [HeroGap], and a
 * metric without any value in a year gets a neutral "why is it empty" card.
 */
object MetricEmptyRules {
    /**
     * Counters may show 0 (docs/ux-empty-states.md section 2); every other metric is a measurement.
     */
    private val COUNTERS = setOf(
        DetailMetric.Steps,
        DetailMetric.Intensity,
        DetailMetric.ActiveKcal,
        DetailMetric.Distance,
    )

    /** Night metrics: their missing value reads "No reading for this night". */
    private val NIGHT_METRICS = setOf(DetailMetric.Hrv, DetailMetric.Sleep)

    /** Metrics with a "Why is ‹metric› empty?" card; the rest come from any Garmin watch. */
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

    /** Why the hero of [metric] on [date] shows "—"; [offline] when Garmin could not be reached. */
    fun heroGap(
        metric: DetailMetric,
        date: LocalDate,
        today: LocalDate,
        offline: Boolean,
    ): HeroGap = when {
        offline -> HeroGap.Offline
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
