// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.units

/**
 * The user's "Time format" setting (docs/ux-units.md 6): how every time of day is written.
 * [System] follows the phone's 12/24-hour setting live; the other two override it for this app.
 *
 * @property key the value stored in the preferences; never rename it.
 */
enum class ClockFormat(val key: String) {
    /** The phone's own 12/24-hour setting (the default). */
    System("system"),

    /** Always 12-hour with an AM/PM marker: `1:05 PM`. */
    TwelveHour("12h"),

    /** Always 24-hour: `13:05`. */
    TwentyFourHour("24h"),
    ;

    /**
     * Whether times are written in 24-hour form, given the phone's setting [systemIs24Hour]
     * (`DateFormat.is24HourFormat`, read at use time so a system change applies at once).
     */
    fun is24Hour(systemIs24Hour: Boolean): Boolean = when (this) {
        System -> systemIs24Hour
        TwelveHour -> false
        TwentyFourHour -> true
    }

    companion object {
        /** The stored [key] back as a format; null for a missing or unknown key. */
        fun fromKey(key: String?): ClockFormat? = entries.firstOrNull { it.key == key }
    }
}
