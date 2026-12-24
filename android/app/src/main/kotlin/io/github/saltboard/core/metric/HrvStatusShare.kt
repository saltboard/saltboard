// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import java.time.LocalDate

/**
 * Garmin's HRV [status] held on [days] of the [of] days of a period ("Balanced on 24 of 30
 * days").
 */
data class HrvStatusShare(val status: String, val days: Int, val of: Int)

/**
 * Garmin's HRV status over a period (docs/health.md §2, HRV): Saltboard shows Garmin's own status
 * and how often it held, never an HRV judgement of its own. Used by the Trends HRV card;
 * unit-tested in HrvStatusShareTest.
 */
object HrvStatusMath {
    /** Garmin's word for an HRV inside the person's own range. */
    const val BALANCED = "BALANCED"

    /** Days with a status that a share over a month or four weeks needs. */
    const val MONTH_MIN_DAYS = 15

    /** Garmin's status code, or null without one ("NONE" or blank: no baseline yet). */
    fun known(status: String?): String? = status?.takeIf { it.isNotBlank() && it != "NONE" }

    /**
     * How many of [days] had [status] by [statusOn]; null when [status] is not a [known] one.
     */
    fun share(
        status: String?,
        days: List<LocalDate>,
        statusOn: (LocalDate) -> String?,
    ): HrvStatusShare? {
        val current = known(status) ?: return null
        return HrvStatusShare(current, days.count { statusOn(it) == current }, days.size)
    }
}
