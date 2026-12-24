// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.arrange

import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.TodayCard

/**
 * Which cards stay empty with this watch, so that nobody searches for them on Today. Only what the
 * phone has saved is looked at; the page asks Garmin for nothing.
 */
internal object CardsWithoutData {
    /**
     * The cards without a value on any of the [days] the watch was worn, or in any of the [nights].
     * Nothing is said without such a day or when they are not on the phone (null). The vitals are
     * never named: their HRV is not in the daily summaries.
     */
    fun of(days: List<DailySummaryV2>?, nights: List<DailySleep>?): Set<TodayCard> {
        val worn = days.orEmpty().filter { it.hasWellnessData }
        if (worn.isEmpty()) return emptySet()
        val missing = VALUES.filterValues { has -> worn.none(has) }.keys
        val noNight = nights != null && nights.none { it.hasData }
        return if (noNight) missing + TodayCard.Sleep else missing
    }

    private val VALUES: Map<TodayCard, (DailySummaryV2) -> Boolean> = mapOf(
        TodayCard.BodyBattery to { day -> day.hasBodyBattery },
        TodayCard.ChangeAndStress to { day ->
            day.hasBodyBattery || (day.stress?.avgLevel ?: -1) >= 0
        },
        TodayCard.HeartRate to { day ->
            (day.heartRate?.maxValue ?: day.heartRate?.restingValue ?: 0) > 0
        },
        TodayCard.Spo2 to { day -> (day.pulseOx?.avgValue ?: 0.0) > 0 },
    )

    private val DailySummaryV2.hasBodyBattery: Boolean
        get() = bodyBattery?.latestValue != null || bodyBattery?.maxValue != null
}
