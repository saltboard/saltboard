// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.MetersPace
import io.github.saltboard.core.metric.paceMeters
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import java.time.YearMonth
import kotlin.math.roundToLong

/*
 * Pure display logic of the Activities list (design.md 4 "Activity rows"), unit-tested on the JVM.
 */

/** Activities of one calendar month, newest first. [month] is null for items without a start time. */
data class MonthSection(val month: YearMonth?, val items: List<ActivityListItem>)

/** Groups a newest-first list into month sections, keeping the list order. */
fun groupByMonth(items: List<ActivityListItem>): List<MonthSection> {
    val sections = mutableListOf<MonthSection>()
    var current: YearMonth? = null
    var bucket = mutableListOf<ActivityListItem>()
    var started = false
    for (item in items) {
        val month = item.startLocalDateTime?.let(YearMonth::from)
        if (started && month != current) {
            sections += MonthSection(current, bucket)
            bucket = mutableListOf()
        }
        current = month
        started = true
        bucket += item
    }
    if (started) sections += MonthSection(current, bucket)
    return sections
}

/** Seconds -> `m:ss`, rounding whole seconds first. */
internal fun paceClock(seconds: Double): String = Format.minutesSeconds(seconds.roundToLong())

/**
 * The [MetersPace] of a swim or a rowing session ([paceMeters]); null for other types and without
 * a speed.
 */
internal fun metersPace(item: ActivityListItem): MetersPace? =
    paceMeters(item.typeKey)?.let { MetersPace.of(item.averageSpeed, it) }

/**
 * The one trailing number of a row, by type, in [units]: a [MetersPace] for swims (`/100 m`) and
 * rowing (`/500 m`), pace for runs and walks, max speed for water sports
 * ([ActivityGroup.WaterSports]) and average speed for rides, otherwise average HR (indoor cardio
 * machines, and a swim or rowing session without a speed). Null when not available.
 */
fun keyMetric(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric): String? {
    val key = item.typeKey.lowercase()
    val speed = item.averageSpeed?.takeIf { it > 0.0 }
    return when {
        paceMeters(key) != null -> metersPace(item)?.let {
            Bidi.isolate("${paceClock(it.seconds)} ${Format.perMetersSymbol(it.meters)}")
        }

        ActivityGroup.fromTypeKey(key) == ActivityGroup.WaterSports ->
            item.maxSpeed?.takeIf { it > 0.0 }?.let { Format.speed(it, units) }

        "cycl" in key || "bik" in key || "ride" in key -> speed?.let { Format.speed(it, units) }

        "run" in key || "walk" in key || "hik" in key -> speed?.let { Format.pace(it, units) }

        else -> null
    } ?: item.averageHR?.takeIf { it > 0.0 }?.let { Format.bpm(it) }
}

/**
 * Distance for a row: swims in meters (the pool's unit), everything else in [units]; null when
 * there is no distance.
 */
fun rowDistance(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric): String? {
    val meters = item.distance?.takeIf { it > 0.0 } ?: return null
    return if ("swim" in item.typeKey.lowercase()) {
        Format.metersMeasure(meters).text
    } else {
        Format.distance(meters, units)
    }
}
