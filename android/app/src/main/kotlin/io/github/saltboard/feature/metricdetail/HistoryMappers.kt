// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.DayCalories
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Garmin's history answers as the metric detail's [HistoryData], one function per history source
 * (the daily summaries, HRV, sleep, VO2max, weight). Pure, so the mappings are unit-tested.
 */
object HistoryMappers {
    private fun date(text: String?): LocalDate? = text?.take(10)?.let {
        runCatching { LocalDate.parse(it) }.getOrNull()
    }

    fun fromDailySummaries(metric: DetailMetric, days: List<DailySummaryV2>): HistoryData {
        val primary = mutableMapOf<LocalDate, Double>()
        val firstPart = mutableMapOf<LocalDate, Double>()
        val secondary = mutableMapOf<LocalDate, Double>()
        val goal = mutableMapOf<LocalDate, Double>()
        val charge = mutableMapOf<LocalDate, Double>()
        val latest = mutableMapOf<LocalDate, Double>()
        days.forEach { d ->
            val day = date(d.calendarDate) ?: return@forEach
            val value: Double? = when (metric) {
                DetailMetric.HeartRate -> d.heartRate?.restingValue?.takeIf {
                    it > 0
                }?.toDouble()

                DetailMetric.BodyBattery -> d.bodyBattery?.maxValue?.toDouble()

                DetailMetric.Stress -> d.stress?.avgLevel?.takeIf { it >= 0 }?.toDouble()

                DetailMetric.Spo2 -> d.pulseOx?.avgValue?.takeIf { it > 0 }

                DetailMetric.Steps -> d.movement?.steps?.value?.takeIf { it > 0 }

                DetailMetric.Intensity -> d.intensityMinutes?.total?.toDouble()

                // The whole number of Today's card.
                DetailMetric.Calories -> d.calories?.let {
                    DayCalories.of(it.burnedActive, it.burnedTotal)?.total?.toDouble()
                }

                DetailMetric.Distance -> d.movement?.steps?.distanceInMeters?.takeIf {
                    it > 0
                }?.div(1000.0)

                else -> null
            }
            if (value != null) primary[day] = value
            firstPart(metric, d)?.let { firstPart[day] = it }
            val second: Double? = when (metric) {
                DetailMetric.BodyBattery -> d.bodyBattery?.minValue?.toDouble()
                DetailMetric.Spo2 -> d.pulseOx?.minValue?.takeIf { it > 0 }
                else -> null
            }
            if (second != null) secondary[day] = second
            if (metric == DetailMetric.BodyBattery) {
                d.bodyBattery?.overnightCharge?.let { charge[day] = it.toDouble() }
                d.bodyBattery?.latestValue?.takeIf { it >= 0 }?.let { latest[day] = it.toDouble() }
            }
            if (metric ==
                DetailMetric.Steps
            ) {
                d.movement?.steps?.goal?.takeIf { it > 0 }?.let {
                    goal[day] =
                        it
                }
            }
        }
        return HistoryData(
            primary = primary,
            firstPart = firstPart,
            secondary = secondary,
            goal = goal,
            charge = charge,
            latest = latest,
        )
    }

    /** [HistoryData.firstPart]; the moderate minutes only where the vigorous ones are known too. */
    private fun firstPart(metric: DetailMetric, day: DailySummaryV2): Double? = when (metric) {
        DetailMetric.Calories -> day.calories?.burnedActive

        DetailMetric.Intensity ->
            day.intensityMinutes?.takeIf { it.vigorous != null }?.moderate?.toDouble()

        else -> null
    }

    fun fromHrv(summaries: List<HrvSummary>): HistoryData {
        val data = HistoryData()
        val primary = mutableMapOf<LocalDate, Double>()
        val secondary = mutableMapOf<LocalDate, Double>()
        val labels = mutableMapOf<LocalDate, String>()
        val low = mutableMapOf<LocalDate, Double>()
        val high = mutableMapOf<LocalDate, Double>()
        summaries.forEach { s ->
            val day = date(s.calendarDate) ?: return@forEach
            s.lastNightAvg?.takeIf { it > 0 }?.let { primary[day] = it.toDouble() }
            s.weeklyAvg?.takeIf { it > 0 }?.let { secondary[day] = it.toDouble() }
            s.status?.takeIf { it.isNotBlank() && it != "NONE" }?.let { labels[day] = it }
            s.baseline?.balancedLow?.let { low[day] = it.toDouble() }
            s.baseline?.balancedUpper?.let { high[day] = it.toDouble() }
        }
        return data.copy(
            primary = primary,
            secondary = secondary,
            labels = labels,
            bandLow = low,
            bandHigh = high,
        )
    }

    /**
     * Sleep: primary = hours asleep, secondary = score, labels = Garmin qualifier, goal = sleep
     * need (hours).
     */
    fun fromSleep(nights: List<DailySleep>): HistoryData {
        val primary = mutableMapOf<LocalDate, Double>()
        val secondary = mutableMapOf<LocalDate, Double>()
        val labels = mutableMapOf<LocalDate, String>()
        val goal = mutableMapOf<LocalDate, Double>()
        val byDay = mutableMapOf<LocalDate, DailySleep>()
        nights.filter { it.hasData }.forEach { n ->
            val day = date(n.calendarDate) ?: return@forEach
            byDay[day] = n
            primary[day] = (n.sleepTimeSeconds ?: 0) / 3600.0
            n.score?.let { secondary[day] = it.toDouble() }
            n.scoreQualifier?.let { labels[day] = it }
            n.sleepNeed?.actual?.takeIf { it > 0 }?.let { goal[day] = it / 60.0 }
        }
        return HistoryData(
            primary = primary,
            secondary = secondary,
            labels = labels,
            goal = goal,
            nights = byDay,
        )
    }

    /**
     * VO2max: primary = running (`generic`) precise value, secondary = cycling precise value,
     * display / secondaryDisplay = Garmin's running / cycling integer, labels = the sport.
     */
    fun fromMaxMet(days: List<MaxMetDay>): HistoryData {
        val running = FitnessMath.vo2Estimates(days, Vo2Sport.Running)
        val cycling = FitnessMath.vo2Estimates(days, Vo2Sport.Cycling)
        val sports = days.mapNotNull { d ->
            val g = d.generic ?: return@mapNotNull null
            val day = date(g.calendarDate) ?: return@mapNotNull null
            g.sport?.let { day to it }
        }.toMap()
        return HistoryData(
            primary = running.associate { it.date to it.precise },
            secondary = cycling.associate { it.date to it.precise },
            labels = sports,
            display = running.associate { it.date to it.rounded.toDouble() },
            secondaryDisplay = cycling.associate { it.date to it.rounded.toDouble() },
        )
    }

    /**
     * Weight in kg, the last weigh-in of each day, with that weigh-in's body fat (%), muscle mass
     * (kg) and body water (%) when the scale measured them (ux-metric-detail.md "Weight").
     */
    fun fromWeighIns(entries: List<WeightEntry>): HistoryData {
        val primary = mutableMapOf<LocalDate, Double>()
        entries.sortedBy { it.date ?: it.timestampGMT ?: 0L }.forEach { e ->
            val kg = e.weightKg?.takeIf { it > 0 } ?: return@forEach
            val day = date(e.calendarDate)
                ?: (e.date ?: e.timestampGMT)?.let {
                    Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC).toLocalDate()
                }
                ?: return@forEach
            primary[day] = kg
        }
        val readings = BodyCompositionMath.readings(entries)
        return HistoryData(
            primary = primary,
            bodyFat = readings.mapNotNull { r -> r.fatPercent?.let { r.date to it } }.toMap(),
            muscle = readings.mapNotNull { r -> r.muscleKg?.let { r.date to it } }.toMap(),
            bodyWater = readings.mapNotNull { r -> r.waterPercent?.let { r.date to it } }.toMap(),
        )
    }
}
