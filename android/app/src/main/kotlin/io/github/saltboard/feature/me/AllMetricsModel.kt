// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.DayCalories
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.theme.topic
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import java.time.LocalDate

/**
 * The latest [value] of a metric that is on the phone and the day it is from. Distances are in
 * meters, sleep in hours, a weight in kg.
 */
data class MetricReading(val value: Double, val date: LocalDate)

/** Today's own [summary] of [date], which can be the last day that was read. */
data class DatedSummary(val summary: DailySummary, val date: LocalDate)

/**
 * The list of all metrics (docs/ux-me.md section 8). Pure Kotlin; unit-tested in AllMetricsTest.
 */
object AllMetrics {
    /** The topics in the order of the list. */
    private val TOPICS = listOf(
        Topic.Activity,
        Topic.Fitness,
        Topic.Heart,
        Topic.Sleep,
        Topic.Energy,
        Topic.Body,
    )

    /** Every metric with a detail, by topic; without [showWeight] the weight is left out. */
    fun groups(showWeight: Boolean): List<Pair<Topic, List<DetailMetric>>> {
        val shown = DetailMetric.entries.filter { showWeight || it != DetailMetric.Weight }
        return TOPICS.map { topic -> topic to shown.filter { it.topic == topic } }
            .filter { (_, metrics) -> metrics.isNotEmpty() }
    }

    /**
     * The latest reading of each metric that [parts] have one of. Those of the day of [summary] are
     * its own, the number that Today shows: the days of [parts] can be fetched earlier, and the two
     * screens must not show two numbers.
     */
    fun readings(parts: MeParts, summary: DatedSummary? = null): Map<DetailMetric, MetricReading> =
        DetailMetric.entries.mapNotNull { metric ->
            val own = summary?.takeIf { it.summary.includesWellnessData != false }?.let { day ->
                ofSummary(metric, day.summary)?.let { MetricReading(it, day.date) }
            }
            listOfNotNull(own, reading(metric, parts)).maxByOrNull { it.date }?.let { metric to it }
        }.toMap()

    private fun ofSummary(metric: DetailMetric, day: DailySummary): Double? = when (metric) {
        DetailMetric.HeartRate -> day.restingHeartRate?.takeIf { it > 0 }?.toDouble()

        DetailMetric.BodyBattery -> day.bodyBatteryMostRecentValue?.takeIf { it >= 0 }?.toDouble()

        DetailMetric.Stress -> day.averageStressLevel?.takeIf { it >= 0 }?.toDouble()

        DetailMetric.Spo2 -> day.averageSpo2?.takeIf { it > 0 }

        DetailMetric.Steps -> day.totalSteps?.toDouble()

        DetailMetric.Intensity -> day.intensityMinutes?.toDouble()

        DetailMetric.Calories -> DayCalories.of(
            day.activeKilocalories,
            day.bmrKilocalories,
            day.totalKilocalories,
        )?.total?.toDouble()

        DetailMetric.Distance -> day.totalDistanceMeters?.toDouble()

        DetailMetric.Sleep,
        DetailMetric.Hrv,
        DetailMetric.Vo2Max,
        DetailMetric.FitnessAge,
        DetailMetric.Weight,
        -> null
    }

    private fun reading(metric: DetailMetric, parts: MeParts): MetricReading? = when (metric) {
        DetailMetric.Sleep -> parts.nights?.valueOrNull.orEmpty().latest({ it.calendarDate }) {
            it.sleepTimeSeconds?.takeIf { s -> s > 0 }?.let { s -> s / SECONDS_PER_HOUR }
        }

        DetailMetric.Hrv -> parts.hrv?.valueOrNull.orEmpty().latest({ it.calendarDate }) {
            it.lastNightAvg?.takeIf { ms -> ms > 0 }?.toDouble()
        }

        DetailMetric.Vo2Max -> parts.vo2?.valueOrNull?.let { vo2(it, parts.today) }

        DetailMetric.FitnessAge -> parts.fitnessAge?.valueOrNull?.let { (age, date) ->
            FitnessMath.fitnessAgeTile(age)?.let { MetricReading(it.age, date) }
        }

        DetailMetric.Weight ->
            parts.weighIn?.valueOrNull
                ?.let { MeModelBuilder.weight(it, parts.today) }
                ?.let { MetricReading(it.kg, it.date) }

        else -> parts.days?.valueOrNull.orEmpty().filter { it.hasWellnessData }
            .latest({ it.calendarDate }) { ofDay(metric, it) }
    }

    /** The sport Me shows, else the newest estimate of either. */
    private fun vo2(read: Vo2Read, today: LocalDate): MetricReading? {
        val latest = MeModelBuilder.vo2(read, today)?.latest
            ?: Vo2Sport.entries.mapNotNull { FitnessMath.vo2Estimates(read.days, it).lastOrNull() }
                .maxByOrNull { it.date }
        return latest?.let { MetricReading(it.rounded.toDouble(), it.date) }
    }

    private fun ofDay(metric: DetailMetric, day: DailySummaryV2): Double? = when (metric) {
        DetailMetric.HeartRate -> day.heartRate?.restingValue?.takeIf { it > 0 }?.toDouble()

        DetailMetric.BodyBattery -> day.bodyBattery?.latestValue?.toDouble()

        DetailMetric.Stress -> day.stress?.avgLevel?.takeIf { it >= 0 }?.toDouble()

        DetailMetric.Spo2 -> day.pulseOx?.avgValue?.takeIf { it > 0 }

        DetailMetric.Steps -> day.movement?.steps?.value

        DetailMetric.Intensity -> day.intensityMinutes?.total?.toDouble()

        DetailMetric.Calories -> day.calories?.let {
            DayCalories.of(it.burnedActive, it.burnedTotal)?.total?.toDouble()
        }

        DetailMetric.Distance -> day.movement?.steps?.distanceInMeters

        DetailMetric.Sleep,
        DetailMetric.Hrv,
        DetailMetric.Vo2Max,
        DetailMetric.FitnessAge,
        DetailMetric.Weight,
        -> null
    }

    private fun <T> List<T>.latest(date: (T) -> String?, value: (T) -> Double?): MetricReading? =
        mapNotNull { item ->
            val day = TrendMath.parseDate(date(item)) ?: return@mapNotNull null
            value(item)?.let { MetricReading(it, day) }
        }.maxByOrNull { it.date }

    private const val SECONDS_PER_HOUR = 3_600.0
}
