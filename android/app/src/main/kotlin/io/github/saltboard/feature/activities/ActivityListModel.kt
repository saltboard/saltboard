// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import java.time.YearMonth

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
