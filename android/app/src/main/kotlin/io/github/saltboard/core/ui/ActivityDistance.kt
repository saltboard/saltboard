// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.core.metric.isOpenWater
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.core.units.Units
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRuns

/** Distance for a row: [rowDistance] of the [item] in [units]; null when there is no distance. */
fun rowDistance(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric): Measure? =
    rowDistance(item.typeKey, item.distance, units)

/**
 * The distance of an activity of [typeKey] over [meters], for a row: a swim as [swimDistance] says,
 * everything else in km or mi. The list does not know a pool's unit, so a swim in a pool stays in
 * meters there (docs/ux-units.md 1).
 */
fun rowDistance(typeKey: String, meters: Double?, units: UnitSystem): Measure? {
    val known = meters?.takeIf { it > 0.0 } ?: return null
    if ("swim" !in typeKey.lowercase()) return Format.distanceMeasure(known, units)
    val unit = ActivityRuns.swimUnit(typeKey, null, units)
    return swimDistance(known, unit, isOpenWater(typeKey), digits = 1)
}

/**
 * How a swim, or a lap of it, says how far it was: whole meters or yards ([unit], from
 * [ActivityRuns.swimUnit]). In [openWater] a swimmer who reads yards counts miles from one mile on,
 * as races do ("1.2 mi", never "2,112 yd"), with [digits] decimals; a pool never leaves its yards.
 */
fun swimDistance(meters: Double, unit: LengthUnit, openWater: Boolean, digits: Int): Measure {
    val miles = openWater && unit == LengthUnit.Yards && meters >= Units.METERS_PER_MILE
    return if (miles) {
        Format.longDistanceMeasure(meters, UnitSystem.Imperial, digits)
    } else {
        Format.lengthMeasure(meters, unit)
    }
}
