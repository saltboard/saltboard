// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.LengthPace
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import java.time.YearMonth
import kotlin.math.roundToLong

/*
 * Pure display logic of the Activities list (design.md 4 "Activity rows"), unit-tested on the JVM.
 */

/** The rows of one calendar month, newest first. [month] is null for items without a start time. */
data class MonthSection(val month: YearMonth?, val rows: List<SessionRow>)

/**
 * Groups newest-first rows into month sections, keeping their order. Joined sessions stand in the
 * month of their newest activity, like every row.
 */
fun groupByMonth(rows: List<SessionRow>): List<MonthSection> {
    val sections = mutableListOf<MonthSection>()
    var current: YearMonth? = null
    var bucket = mutableListOf<SessionRow>()
    var started = false
    for (row in rows) {
        val month = row.first.startLocalDateTime?.let(YearMonth::from)
        if (started && month != current) {
            sections += MonthSection(current, bucket)
            bucket = mutableListOf()
        }
        current = month
        started = true
        bucket += row
    }
    if (started) sections += MonthSection(current, bucket)
    return sections
}

/** Seconds -> `m:ss`, rounding whole seconds first. */
internal fun paceClock(seconds: Double): String = Format.minutesSeconds(seconds.roundToLong())

/**
 * The [LengthPace] of a swim or a rowing session ([PaceLength.of]); null for other types and
 * without a speed.
 */
internal fun lengthPace(item: ActivityListItem): LengthPace? =
    PaceLength.of(item.typeKey)?.let { LengthPace.of(item.averageSpeed, it) }

/**
 * The one trailing value of a row: [text] as drawn, and what TalkBack reads instead, a
 * [LengthPace], a [Measure] or a heart rate in words (`spokenKeyMetric`).
 */
internal sealed interface RowMetric {
    val text: String

    /** `3:31 /100 m`, `2:05 /500 m`. */
    data class PerLength(val pace: LengthPace) : RowMetric {
        override val text: String
            get() = Bidi.isolate(
                "${paceClock(pace.seconds)} ${Format.paceLengthSymbol(pace.length)}",
            )
    }

    /** `5:32 /km`, `21.4 km/h`. */
    data class Value(val measure: Measure) : RowMetric {
        override val text: String get() = measure.text
    }

    /** `154 bpm`. */
    data class HeartRate(val bpm: Double) : RowMetric {
        override val text: String get() = Format.bpm(bpm)
    }
}

/**
 * The one trailing value of a row, by type, in [units]: a [LengthPace] for swims (`/100 m`) and
 * rowing (`/500 m`), pace for runs and walks, max speed for water sports
 * ([ActivityGroup.WaterSports]) and average speed for rides, otherwise average HR (indoor cardio
 * machines, and a swim or rowing session without a speed). Null when not available.
 */
internal fun rowMetric(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric): RowMetric? {
    val key = item.typeKey.lowercase()
    val measure = when {
        PaceLength.of(key) != null -> null
        ActivityGroup.fromTypeKey(key) == ActivityGroup.WaterSports -> item.maxSpeed.speed(units)
        RIDE_KEYS.any { it in key } -> item.averageSpeed.speed(units)
        FOOT_KEYS.any { it in key } -> item.averageSpeed?.let { Format.paceMeasure(it, units) }
        else -> null
    }
    return lengthPace(item)?.let(RowMetric::PerLength)
        ?: measure?.let(RowMetric::Value)
        ?: item.averageHR?.takeIf { it > 0.0 }?.let(RowMetric::HeartRate)
}

/** Parts of Garmin's type keys whose rows show a speed, and those that show a pace. */
private val RIDE_KEYS = listOf("cycl", "bik", "ride")
private val FOOT_KEYS = listOf("run", "walk", "hik")

/** A speed (m/s) in [units]; null for a missing or non-positive one. */
private fun Double?.speed(units: UnitSystem): Measure? =
    this?.takeIf { it > 0.0 }?.let { Format.speedMeasure(it, units) }

/**
 * Distance for a row: swims in meters, everything else in [units]; null when there is no distance.
 * No known field of the list response says that a pool is measured in yards (docs/ux-units.md 1).
 */
fun rowDistance(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric): Measure? {
    val meters = item.distance?.takeIf { it > 0.0 } ?: return null
    return if ("swim" in item.typeKey.lowercase()) {
        Format.lengthMeasure(meters)
    } else {
        Format.distanceMeasure(meters, units)
    }
}
