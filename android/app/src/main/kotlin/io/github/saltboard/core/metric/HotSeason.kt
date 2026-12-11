// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import java.time.LocalDate
import java.time.Month
import kotlin.math.abs

/**
 * The hot season (docs/health.md R8 and §2, hot-season note): the Personal API has no weather, so
 * heat is told by the month only. Shared by the Week/Month Resting HR and Sleep cards, the
 * Snapshot cards and the activity heat note; unit-tested in HotSeasonTest.
 */
object HotSeason {
    /** May–September, the Gulf summer. */
    val MONTHS = Month.MAY..Month.SEPTEMBER

    /** The note shows when the two shares of hot-season days differ by this much or more. */
    const val SHARE_DIFFERENCE = 0.5

    /**
     * The hot-season note: the shares of hot-season days in [days] and in the days it is
     * compared with ([compared]) differ by 50 percentage points or more, so heat may explain part
     * of a change in resting heart rate or sleep. False when either list is empty.
     */
    fun noteShown(days: Collection<LocalDate>, compared: Collection<LocalDate>): Boolean {
        if (days.isEmpty() || compared.isEmpty()) return false
        return abs(share(days) - share(compared)) >= SHARE_DIFFERENCE
    }

    private fun share(days: Collection<LocalDate>): Double =
        days.count { it.month in MONTHS }.toDouble() / days.size
}
