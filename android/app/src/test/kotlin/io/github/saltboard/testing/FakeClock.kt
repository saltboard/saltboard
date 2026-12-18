// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.time.AppClock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * An [AppClock] for tests: today, now and the zone are whatever the test says, read on every call,
 * so a test moves the clock by changing what [todayAt], [millisAt] or [zoneAt] return (a `var`,
 * or the test scheduler's virtual time).
 */
class FakeClock(
    private val todayAt: () -> LocalDate = { DEFAULT_TODAY },
    private val millisAt: () -> Long = { 0L },
    private val zoneAt: () -> ZoneId = { ZoneOffset.UTC },
) : AppClock {
    /** A clock that stands still at [today] and [nowMillis] in [zone]. */
    constructor(
        today: LocalDate,
        nowMillis: Long = 0L,
        zone: ZoneId = ZoneOffset.UTC,
    ) : this({ today }, { nowMillis }, { zone })

    override val zone: ZoneId get() = zoneAt()

    override fun today(): LocalDate = todayAt()

    override fun nowMillis(): Long = millisAt()

    private companion object {
        val DEFAULT_TODAY: LocalDate = LocalDate.of(2026, 12, 2)
    }
}
