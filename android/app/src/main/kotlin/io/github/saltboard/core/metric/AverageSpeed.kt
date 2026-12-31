// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary

/*
 * The one average speed (m/s) of an activity, behind every average pace, split and speed the app
 * shows, and the moving time (s) it counts (docs/health.md 5). The list and the details both give
 * the fields it needs, so both come to the same numbers; nothing else reads the raw fields.
 */

/** The average speed of an activity in a list; null without one. */
val ActivityListItem.averageSpeedMps: Double?
    get() = averageSpeedOf(distance, movingSeconds, averageSpeed)

/** The average speed of an activity from its details; null without one. */
val ActivitySummary.averageSpeedMps: Double?
    get() = averageSpeedOf(distance, movingSeconds, averageSpeed)

/**
 * The moving time of an activity in a list, never above its duration; null without a usable one.
 */
val ActivityListItem.movingSeconds: Double?
    get() = usableMovingTime(movingDuration, duration)

/** The moving time of an activity from its details, as [ActivityListItem.movingSeconds]. */
val ActivitySummary.movingSeconds: Double?
    get() = usableMovingTime(movingDuration, duration)

/**
 * The [distance] (m) over the [movingSeconds]. Where one of them is missing or zero, as on a
 * recording without movement, the given [averageSpeed], if positive.
 */
private fun averageSpeedOf(
    distance: Double?,
    movingSeconds: Double?,
    averageSpeed: Double?,
): Double? {
    val meters = distance?.takeIf { it > 0.0 }
    if (meters != null && movingSeconds != null) return meters / movingSeconds
    return averageSpeed?.takeIf { it > 0.0 }
}

/**
 * [moving] where it can be a part of the [duration]: positive and not longer. One that is longer
 * by no more than [ROUNDING_SECONDS] is the whole duration; a longer one is no moving time.
 */
private fun usableMovingTime(moving: Double?, duration: Double?): Double? {
    val seconds = moving?.takeIf { it > 0.0 } ?: return null
    return when {
        duration == null || seconds <= duration -> seconds
        seconds <= duration + ROUNDING_SECONDS -> duration.takeIf { it > 0.0 }
        else -> null
    }
}

/** The API can give the moving time in whole seconds beside a duration with decimals. */
private const val ROUNDING_SECONDS = 1.0
