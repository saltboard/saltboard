// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.time

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The app's one source of the current date, time and time zone. Every class that needs "now"
 * takes it, so a test can move the clock (past midnight, into a 429 cool-down) the same way
 * everywhere. The app uses [SystemAppClock], created once in `AppContainer`; composables read
 * `LocalAppClock`.
 */
interface AppClock {
    /** The phone's time zone, read on every call: the user may change it while the app runs. */
    val zone: ZoneId

    /** Today's date in the clock's [zone]. */
    fun today(): LocalDate

    /** Now, in epoch milliseconds. */
    fun nowMillis(): Long
}

/** The wall-clock time now in the clock's [AppClock.zone]. */
fun AppClock.localTime(): LocalTime = Instant.ofEpochMilli(nowMillis()).atZone(zone).toLocalTime()

/** The phone's clock: the only place that reads the system date and time. */
object SystemAppClock : AppClock {
    override val zone: ZoneId get() = ZoneId.systemDefault()

    override fun today(): LocalDate = LocalDate.now(zone)

    override fun nowMillis(): Long = System.currentTimeMillis()
}
