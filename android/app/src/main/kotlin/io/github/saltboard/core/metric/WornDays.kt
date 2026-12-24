// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.DailySummaryV2

/**
 * The days a comparison over weeks or months may count (docs/health.md section 2.4): the watch was
 * on the wrist. A watch in a drawer sends days, too, with no or a few steps, and they are no quiet
 * days of the person.
 */
object WornDays {
    /**
     * Of [days] those with watch data, steps and a heart rate, which only a wrist has. When not one
     * of them has a heart rate, the watch does not measure it: the steps alone then decide. Garmin
     * does not say how many hours a watch was worn.
     */
    fun of(days: List<DailySummaryV2>): List<DailySummaryV2> {
        val moved = days.filter { it.hasWellnessData && (it.movement?.steps?.value ?: 0.0) > 0 }
        return moved.filter(::hasHeartRate).ifEmpty { moved }
    }

    private fun hasHeartRate(day: DailySummaryV2): Boolean =
        day.heartRate?.let { it.restingValue ?: it.maxValue }?.let { it > 0 } == true
}
