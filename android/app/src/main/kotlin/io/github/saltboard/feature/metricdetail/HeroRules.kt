// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Medians
import io.github.saltboard.core.metric.Vo2Status
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2YearsChange
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.FitnessAge

/*
 * What the head of a metric's page says about a day: pure rules, unit-tested in HeroRulesTest. The
 * composables ([HeroRow], [DetailHero]) turn them into words.
 */

/**
 * The head of a metric with one value a day.
 *
 * @property value the number in the shown unit; null for "—".
 * @property weighIn the weigh-in [value] is from (Weight).
 * @property gap why there is no value; null while it loads.
 * @property qualifier Garmin's own word for the [value]; none without one, where [gap] says why.
 * @property usual the comparison with the usual, where neither [gap] nor [qualifier] says more.
 * @property parts what [value] is the sum of, for a metric in two parts.
 * @property soFar the day runs and its [value] does not count yet ([uncountedDay]): no comparison.
 */
internal data class DayHero(
    val value: Double?,
    val weighIn: HeroWeighIn?,
    val gap: HeroGap?,
    @StringRes val qualifier: Int?,
    val usual: Usual?,
    val parts: PartNumbers? = null,
    val soFar: Boolean = false,
)

/** The [DayHero] of the shown day, a weigh-in in [units]. */
internal fun MetricDetailUiState.dayHero(units: UnitSystem): DayHero {
    // Weight: the latest weigh-in on or before the selected day (LatestWeighIn).
    val weighIn = if (metric == DetailMetric.Weight) {
        MetricDetailMath.heroWeighIn(weighIns, date, metric.displayFactor(units))
    } else {
        null
    }
    val known = if (metric == DetailMetric.Weight) weighIn?.weight else history.primary[date]
    val dayLoaded = historyComplete && error == null
    val value = MetricEmptyRules.heroValue(metric, known, dayLoaded)
    val gap = heroGap(value)
    val qualifier = qualifierRes(metric, history.labels[date], value)
    val soFar = value != null && date == uncountedDay
    return DayHero(
        value = value,
        weighIn = weighIn,
        gap = gap,
        qualifier = qualifier,
        usual = value?.takeIf { gap == null && qualifier == null && !soFar }?.let { usual(it) },
        parts = dayParts(),
        soFar = soFar,
    )
}

/**
 * Why the head shows no [value]: for Weight what the search for a weigh-in found
 * ([weightHeroLine]), else the usual reason (docs/ux-empty-states.md section 6). Null with a value
 * and while it loads.
 */
internal fun MetricDetailUiState.heroGap(value: Double?): HeroGap? = when (weightHeroLine) {
    WeightHeroLine.None -> HeroGap.NoWeighIns

    WeightHeroLine.Failed -> HeroGap.WeighInsNotLoaded

    WeightHeroLine.Loading -> null

    else -> if (value != null || historyLoading) {
        null
    } else {
        MetricEmptyRules.heroGap(
            metric,
            date,
            today,
            offline = error is GarminException.Network,
            incomplete = historyIncomplete,
        )
    }
}

/** How a value stands to the person's usual. */
internal sealed interface Usual {
    /** The [change] against the [mean] of the days before. */
    data class Known(val change: Change, val mean: Double) : Usual

    /** Too few days yet for a usual. */
    data object Learning : Usual
}

/** [value] of the shown day against the usual; null for a metric that is not compared. */
internal fun MetricDetailUiState.usual(value: Double): Usual? {
    val baseline = MetricDetailMath.baseline(history.primary, date)
    val change = MetricDetailMath.changeVsUsual(metric, value, baseline)
    return when {
        change != null && baseline != null -> Usual.Known(change, baseline.mean)
        usesBaseline(metric) -> Usual.Learning
        else -> null
    }
}

/** Whether the page says that the usual of [metric] is still being learned. */
internal fun usesBaseline(metric: DetailMetric) = metric !in setOf(
    DetailMetric.Hrv,
    DetailMetric.Sleep,
    DetailMetric.Stress,
    DetailMetric.Weight,
) &&
    !metric.isFitnessEstimate

/**
 * Garmin's own word where one exists (health.md: trust Garmin's classifications): the [label] of
 * the night, the band of a stress [value]. A word without its value says nothing: null.
 */
@StringRes
internal fun qualifierRes(metric: DetailMetric, label: String?, value: Double?): Int? = when {
    value == null -> null
    metric == DetailMetric.Hrv -> hrvRes(label) ?: R.string.hrv_building
    metric == DetailMetric.Sleep -> sleepRes(label)
    metric == DetailMetric.Stress -> stressRes(value)
    else -> null
}

@StringRes
private fun hrvRes(label: String?): Int? = when (label?.uppercase()) {
    "BALANCED" -> R.string.hrv_balanced
    "UNBALANCED" -> R.string.hrv_unbalanced
    "LOW" -> R.string.hrv_low
    "POOR" -> R.string.hrv_poor
    else -> null
}

@StringRes
private fun sleepRes(label: String?): Int? = when (label?.uppercase()) {
    "EXCELLENT" -> R.string.metric_sleep_excellent
    "GOOD" -> R.string.metric_sleep_good
    "FAIR" -> R.string.metric_sleep_fair
    "POOR" -> R.string.metric_sleep_poor
    else -> null
}

/** The stress bands (health.md): 0–25 rest, 26–50 low, 51–75 medium, 76–100 high. */
@StringRes
private fun stressRes(value: Double): Int = when {
    value <= 25 -> R.string.trends_stress_rest
    value <= 50 -> R.string.trends_stress_low
    value <= 75 -> R.string.trends_stress_medium
    else -> R.string.trends_stress_high
}

/** What stands in place of a fitness estimate. */
internal enum class FitnessGap {
    /** The history is on its way: "—". */
    Loading,

    /** Garmin could not be reached: "—" and "Offline", as for the daily metrics. */
    Offline,

    /** Days of the history could not be loaded, so nobody knows: "—" and "not loaded". */
    NotLoaded,

    /** Garmin has none: only the sentence that says so. */
    None,
}

/** The [FitnessGap] of the state, for a head without [fitnessHero]. */
internal val MetricDetailUiState.fitnessGap: FitnessGap
    get() = when {
        historyLoading -> FitnessGap.Loading
        error is GarminException.Network -> FitnessGap.Offline
        historyIncomplete -> FitnessGap.NotLoaded
        else -> FitnessGap.None
    }

/** The numbers in the head of the two fitness estimates. */
internal sealed interface FitnessHeroModel

/**
 * The VO2max of the shown sport.
 *
 * @property recent the last 90 days against the 90 before.
 * @property years the first year against the latest one, on All.
 * @property showsLastChange whether the last step of 1 is named: next to the changes over the years
 *   it says little.
 */
internal data class Vo2Hero(
    val status: Vo2Status,
    val recent: Vo2Medians?,
    val years: Vo2YearsChange?,
    val showsLastChange: Boolean,
) : FitnessHeroModel

/** The fitness age, its [change] over the range and the ages Garmin sent with it. */
internal data class AgeHero(val age: Double, val change: Change?, val ages: GarminAges) :
    FitnessHeroModel

/** The actual and the achievable age of a [FitnessAge]; null where Garmin sent none. */
internal data class GarminAges(val actual: Int?, val achievable: Double?) {
    companion object {
        fun of(age: FitnessAge?) = GarminAges(
            actual = age?.chronologicalAge?.takeIf { it > 0 },
            achievable = age?.achievableFitnessAge?.takeIf { it > 0.0 },
        )
    }
}

/** The latest estimate on or before the shown day; null without one ([fitnessGap]). */
internal fun MetricDetailUiState.fitnessHero(): FitnessHeroModel? =
    if (metric == DetailMetric.Vo2Max) vo2Hero() else ageHero()

private fun MetricDetailUiState.vo2Hero(): Vo2Hero? {
    val estimates = MetricDetailMath.vo2Estimates(history, vo2Sport)
    val status = FitnessMath.vo2Status(estimates, date) ?: return null
    // Left out for an old estimate and until all these days were read.
    val compared = DateRange.lastDays(date, Vo2Trend.COMPARED_DAYS)
    val recent = if (status.stale || !Vo2History.isRead(this, compared)) {
        null
    } else {
        Vo2Trend.recentChange(estimates, date)
    }
    val years = if (showsAllVo2Years) {
        Vo2Trend.yearsChange(Vo2History.yearMedians(this))
    } else {
        null
    }
    return Vo2Hero(
        status = status,
        recent = recent,
        years = years,
        showsLastChange = !showsAllVo2Years || (recent == null && years == null),
    )
}

private fun MetricDetailUiState.ageHero(): AgeHero? {
    val (_, latest) = MetricDetailMath.latestOnOrBefore(history.primary, date) ?: return null
    val window = MetricDetailMath.window(date, range)
    return AgeHero(
        age = latest,
        change = FitnessMath.fitnessAgeChange(history.primary.filterKeys { it in window }),
        ages = GarminAges.of(shownFitnessAge()),
    )
}

/** Fitness age: Garmin's response of the newest sample on or before the shown day. */
internal fun MetricDetailUiState.shownFitnessAge(): FitnessAge? =
    MetricDetailMath.latestOnOrBefore(history.primary, date)?.let { (day, _) -> fitnessAges[day] }
