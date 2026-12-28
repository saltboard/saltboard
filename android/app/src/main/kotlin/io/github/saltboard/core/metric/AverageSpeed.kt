// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary

/*
 * The one average speed (m/s) of an activity, behind every average pace, split and speed the app
 * shows (docs/health.md 5). The list and the details both give the distance and the moving time, so
 * both come to the same number; nothing else reads the raw speed fields.
 */

/** The average speed of an activity in a list; null without one. */
val ActivityListItem.averageSpeedMps: Double?
    get() = averageSpeedOf(distance, movingDuration, averageMovingSpeed = null, averageSpeed)

/** The average speed of an activity from its details; null without one. */
val ActivitySummary.averageSpeedMps: Double?
    get() = averageSpeedOf(distance, movingDuration, averageMovingSpeed, averageSpeed)

/**
 * The [distance] (m) over the [movingDuration] (s). Where one of them is missing or zero, as on a
 * recording without movement, the first positive one of [averageMovingSpeed], which only the
 * details have, and [averageSpeed].
 */
private fun averageSpeedOf(
    distance: Double?,
    movingDuration: Double?,
    averageMovingSpeed: Double?,
    averageSpeed: Double?,
): Double? {
    val meters = distance.positive()
    val seconds = movingDuration.positive()
    if (meters != null && seconds != null) return meters / seconds
    return averageMovingSpeed.positive() ?: averageSpeed.positive()
}

private fun Double?.positive(): Double? = this?.takeIf { it > 0.0 }
