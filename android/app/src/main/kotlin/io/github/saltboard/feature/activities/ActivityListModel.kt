// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.normalizedTypeKey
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

/** Garmin's rowing keys without version suffix: on the water (`rowing_v2`) and the machine. */
private val ROWING_KEYS = setOf("rowing", "indoor_rowing")

/**
 * A pace as time per a fixed distance in meters: [seconds] per [meters] (`3:31 /100 m` for swims,
 * the rowing split `2:05 /500 m`).
 */
internal data class MetersPace(val seconds: Double, val meters: Long)

/**
 * The meters a row's pace is shown per, in both unit systems: 100 for swims (the pool sets the
 * unit), 500 for rowing on the water and on the machine (the split rowers and Garmin Connect read,
 * #214). Null for other types.
 */
private fun paceMeters(typeKey: String): Long? {
    val key = normalizedTypeKey(typeKey)
    return when {
        "swim" in key -> 100L
        key in ROWING_KEYS -> 500L
        else -> null
    }
}

/** The [MetersPace] of a swim or a rowing session; null for other types and without a speed. */
internal fun metersPace(item: ActivityListItem): MetersPace? {
    val meters = paceMeters(item.typeKey) ?: return null
    return item.averageSpeed?.takeIf { it > 0.0 }?.let { MetersPace(meters / it, meters) }
}

/**
 * The one trailing number of a row, by type, in [units]: a [MetersPace] for swims (`/100 m`) and
 * rowing (`/500 m`), pace for runs and walks, max speed for water sports
 * ([ActivityGroup.WaterSports]) and average speed for rides, otherwise average HR (indoor cardio
 * machines, and a swim or rowing session without a speed). Null when not available.
 */
fun keyMetric(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric): String? {
    val key = item.typeKey.lowercase()
    val speed = item.averageSpeed?.takeIf { it > 0.0 }
    val meters = paceMeters(key)
    return when {
        meters != null -> speed?.let {
            Bidi.isolate("${paceClock(meters / it)} ${Format.perMetersSymbol(meters)}")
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
