// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.saltboard.core.units.ClockFormat

/**
 * The user's "Time format" setting (docs/ux-units.md 6), provided at the root of the composition
 * from the preferences next to [LocalUnitSystem].
 */
val LocalClockFormat = compositionLocalOf { ClockFormat.System }

/**
 * Whether the phone itself is set to 24-hour time, provided at the root by
 * [rememberSystemIs24Hour] so it is re-read whenever the app comes back to the foreground.
 */
val LocalSystemIs24Hour = compositionLocalOf { true }

/**
 * Whether times of day are written in 24-hour form: the [LocalClockFormat] choice resolved
 * against the phone's setting ([ClockFormat.is24Hour]). Pass it to [Format.timeOfDay],
 * [Format.timeWindow] and the other clock formatters; never hard-code `HH:mm`.
 */
@Composable
@ReadOnlyComposable
fun is24HourClock(): Boolean = LocalClockFormat.current.is24Hour(LocalSystemIs24Hour.current)

/**
 * The phone's 12/24-hour setting (`DateFormat.is24HourFormat`), read again on every resume and
 * configuration change, so switching it in the system settings applies as soon as the user
 * returns, without a restart.
 */
@Composable
fun rememberSystemIs24Hour(): Boolean {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    var value by remember(configuration) { mutableStateOf(DateFormat.is24HourFormat(context)) }
    LifecycleResumeEffect(context) {
        value = DateFormat.is24HourFormat(context)
        onPauseOrDispose { }
    }
    return value
}
