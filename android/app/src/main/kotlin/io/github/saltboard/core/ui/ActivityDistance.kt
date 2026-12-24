// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem

/**
 * Distance for a row: swims in meters, everything else in [units]; null when there is no distance.
 * No known field of the list response says that a pool is measured in yards (docs/ux-units.md 1).
 */
fun rowDistance(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric): Measure? =
    rowDistance(item.typeKey, item.distance, units)

/** [rowDistance] of an activity of [typeKey] over [meters]. */
fun rowDistance(typeKey: String, meters: Double?, units: UnitSystem): Measure? {
    val known = meters?.takeIf { it > 0.0 } ?: return null
    return if ("swim" in typeKey.lowercase()) {
        Format.lengthMeasure(known)
    } else {
        Format.distanceMeasure(known, units)
    }
}
