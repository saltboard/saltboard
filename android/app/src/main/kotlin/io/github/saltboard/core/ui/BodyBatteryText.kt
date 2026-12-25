// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import java.time.LocalTime

/*
 * The words around a Body Battery level, the same on Today and in its detail.
 */

/**
 * When the level was measured, at [hours] since midnight: "now" while it is fresh
 * ([FreshnessLabel.OLD_DATA_MINUTES] before [now]), else its time; "end of day" on a day that is
 * over. Null when Garmin does not say, as an undated level must not read as the present one.
 */
@Composable
fun bodyBatteryTime(hours: Double?, isToday: Boolean, now: LocalTime): String? {
    if (!isToday && (hours == null || hours >= DAY_END_HOURS)) {
        return stringResource(R.string.today_end_of_day)
    }
    if (hours == null) return null
    val age = now.toSecondOfDay() / SECONDS_PER_HOUR - hours
    if (isToday && age * MINUTES_PER_HOUR <= FreshnessLabel.OLD_DATA_MINUTES) {
        return stringResource(R.string.today_now)
    }
    return stringResource(R.string.today_at_time, Format.hourOfDay(hours, is24HourClock()))
}

/** The day's Body Battery range for screen readers, "highest 88, lowest 31"; null without both. */
@Composable
fun spokenBodyBatteryRange(high: Int?, low: Int?): String? = if (high != null && low != null) {
    stringResource(R.string.today_bb_high_low_spoken, Format.integer(high), Format.integer(low))
} else {
    null
}

/** A last reading after this hour is the level at the end of the day. */
private const val DAY_END_HOURS = 23.5
private const val SECONDS_PER_HOUR = 3_600.0
private const val MINUTES_PER_HOUR = 60
