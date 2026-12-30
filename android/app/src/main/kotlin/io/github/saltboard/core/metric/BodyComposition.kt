// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.WeightEntry
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/*
 * Body composition from a bioimpedance scale (docs/ux-metric-detail.md "Weight"): the daily
 * readings, the 14-day trend line and the fat-mass / muscle change between two groups of weigh-ins.
 * Used by the Weight detail screen; unit-tested in BodyCompositionTest.
 */

/** What the Weight detail chart shows (§E.3 metric switch). */
enum class CompositionMetric { Weight, BodyFat, Muscle, BodyWater }

/**
 * One day's reading: the last weigh-in of [date] with a weight (docs/ux-metric-detail.md
 * "Weight", with Garmin's manual as the source). [fatPercent],
 * [muscleKg] and [waterPercent] are null when the scale did not measure them (manual entries) or
 * the value is implausible.
 */
data class CompositionReading(
    val date: LocalDate,
    val weightKg: Double,
    val fatPercent: Double? = null,
    val muscleKg: Double? = null,
    val waterPercent: Double? = null,
) {
    /** Fat mass in kg (weight × body fat %), null without body fat. */
    val fatMassKg: Double? get() = fatPercent?.let { weightKg * it / 100.0 }
}

/**
 * Which way a composition mass moved; inside ±[BodyCompositionMath.MASS_THRESHOLD_KG] it is
 * [SAME].
 */
enum class MassDirection { UP, DOWN, SAME }

/** A change in kg or lb (later group − earlier group) and its [direction]. */
data class MassChange(val deltaKg: Double, val direction: MassDirection)

/**
 * The change between the mean of the first and the last [BodyCompositionMath.GROUP_SIZE] weigh-ins
 * with body fat. [from] is the first weigh-in of the earlier group, [to] the last of the later one.
 * [muscle] is null unless every weigh-in of both groups has muscle mass.
 */
data class CompositionChange(
    val from: LocalDate,
    val to: LocalDate,
    val fatMass: MassChange,
    val muscle: MassChange?,
    val weight: MassChange,
) {
    /** Weight about the same while fat mass went down and muscle up (the recomposition line). */
    val isRecomposition: Boolean
        get() = weight.direction == MassDirection.SAME &&
            fatMass.direction == MassDirection.DOWN &&
            muscle?.direction == MassDirection.UP
}

/** A point of the average line: the mean [value] (kg, lb or %) of the days that end on [date]. */
data class DailyAverage(val date: LocalDate, val value: Double)

object BodyCompositionMath {
    /**
     * Days averaged by the trend line (the reading's own day and the 13 before), and the most days
     * between two averages that it joins.
     */
    const val TREND_DAYS = 14

    /** Weigh-ins the trend window needs before a trend point is drawn. */
    const val TREND_MIN_WEIGH_INS = 3

    /** Weigh-ins in each compared group. */
    const val GROUP_SIZE = 3

    /** Days the two groups' mean dates must be apart (BIA change needs weeks, §E.1 C1/C5). */
    const val MIN_GROUP_GAP_DAYS = 28

    /** "About the same" band for fat mass, muscle and weight changes, in kg. */
    const val MASS_THRESHOLD_KG = 0.5

    /** Plausible body fat range in percent; values outside are scale errors and dropped. */
    val FAT_PERCENT_RANGE = 2.0..75.0

    /**
     * Plausible body water range in percent of the weight; values outside (Garmin sends 0 when the
     * scale measured none) are scale errors and dropped. Not a healthy range: body water has no
     * target or judgement (docs/health.md).
     */
    val WATER_PERCENT_RANGE = 20.0..85.0

    /**
     * Daily readings from Garmin weigh-ins, oldest first: per local day the last weigh-in with a
     * weight; its body fat when in [FAT_PERCENT_RANGE], its muscle mass (grams → kg) when above 0
     * and below the weight, its body water when in [WATER_PERCENT_RANGE].
     */
    fun readings(entries: List<WeightEntry>): List<CompositionReading> = entries
        .filter { (it.weightKg ?: 0.0) > 0.0 && it.localDate != null }
        .sortedBy { it.date ?: it.timestampGMT ?: 0L }
        .associateBy { it.localDate!! }
        .map { (day, e) ->
            val kg = e.weightKg!!
            CompositionReading(
                date = day,
                weightKg = kg,
                fatPercent = e.bodyFat?.takeIf { it in FAT_PERCENT_RANGE },
                muscleKg = e.muscleMass?.div(1000.0)?.takeIf { it > 0.0 && it < kg },
                waterPercent = e.bodyWater?.takeIf { it in WATER_PERCENT_RANGE },
            )
        }
        .sortedBy { it.date }

    /** The value of [metric] in [reading] (kg or %), null when not measured. */
    fun value(reading: CompositionReading, metric: CompositionMetric): Double? = when (metric) {
        CompositionMetric.Weight -> reading.weightKg
        CompositionMetric.BodyFat -> reading.fatPercent
        CompositionMetric.Muscle -> reading.muscleKg
        CompositionMetric.BodyWater -> reading.waterPercent
    }

    /**
     * The trend line of [values] (one value per weigh-in day): on each weigh-in day the mean of the
     * values in the [TREND_DAYS] days ending that day, when at least [TREND_MIN_WEIGH_INS] fall in
     * them; other days get no point, so sparse weighers see dots without an invented line.
     */
    fun trend(values: Map<LocalDate, Double>): Map<LocalDate, Double> {
        val days = values.keys.sorted()
        return days.mapNotNull { day ->
            val start = day.minusDays(TREND_DAYS - 1L)
            val inWindow = days.filter { !it.isBefore(start) && !it.isAfter(day) }
            if (inWindow.size < TREND_MIN_WEIGH_INS) {
                null
            } else {
                day to inWindow.map { values.getValue(it) }.average()
            }
        }.toMap()
    }

    /**
     * The average line that [window] shows of [values] (one value per weigh-in day): the averages
     * of [trend] on its days, in stretches whose neighbours are at most [TREND_DAYS] days apart,
     * oldest first. An average without such a neighbour is left out, because alone it is no line;
     * without any stretch there is no line. The values before [window] count in its first averages.
     */
    fun trendLine(values: Map<LocalDate, Double>, window: DateRange): List<List<DailyAverage>> {
        val stretches = mutableListOf<MutableList<DailyAverage>>()
        trend(values).filterKeys { it in window }.toSortedMap().forEach { (day, mean) ->
            val average = DailyAverage(day, mean)
            val before = stretches.lastOrNull()?.last()?.date
            if (before != null && ChronoUnit.DAYS.between(before, day) <= TREND_DAYS) {
                stretches.last() += average
            } else {
                stretches += mutableListOf(average)
            }
        }
        return stretches.filter { it.size >= 2 }
    }

    /**
     * The change between the first and the last [GROUP_SIZE] readings with body fat in [readings]
     * (§E.3), or null when there are fewer than 2 × [GROUP_SIZE] of them or the groups' mean dates
     * are under [MIN_GROUP_GAP_DAYS] apart. [threshold] is the "about the same" band in the
     * readings' unit (0.5 kg, or its pounds).
     */
    fun change(
        readings: List<CompositionReading>,
        threshold: Double = MASS_THRESHOLD_KG,
    ): CompositionChange? {
        val withFat = readings.filter { it.fatPercent != null }.sortedBy { it.date }
        if (withFat.size < 2 * GROUP_SIZE) return null
        val early = withFat.take(GROUP_SIZE)
        val late = withFat.takeLast(GROUP_SIZE)
        if (meanEpochDay(late) - meanEpochDay(early) < MIN_GROUP_GAP_DAYS) return null
        fun delta(pick: (CompositionReading) -> Double?): MassChange? {
            val a = early.map(pick)
            val b = late.map(pick)
            if (a.any { it == null } || b.any { it == null }) return null
            return massChange(b.filterNotNull().average() - a.filterNotNull().average(), threshold)
        }
        return CompositionChange(
            from = early.first().date,
            to = late.last().date,
            fatMass = delta { it.fatMassKg }!!,
            muscle = delta { it.muscleKg },
            weight = delta { it.weightKg }!!,
        )
    }

    /** [deltaKg] with its direction; exactly at [threshold] counts as a change. */
    fun massChange(deltaKg: Double, threshold: Double = MASS_THRESHOLD_KG): MassChange = MassChange(
        deltaKg,
        when {
            abs(deltaKg) < threshold -> MassDirection.SAME
            deltaKg > 0 -> MassDirection.UP
            else -> MassDirection.DOWN
        },
    )

    private fun meanEpochDay(group: List<CompositionReading>): Double =
        group.map { it.date.toEpochDay().toDouble() }.average()
}
