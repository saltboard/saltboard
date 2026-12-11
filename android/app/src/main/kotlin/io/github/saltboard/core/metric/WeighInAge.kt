// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import java.time.LocalDate

/**
 * When a weigh-in is out of date (docs/ux-metric-detail.md "Weight"): one rule for the Weight
 * detail hero and the Snapshot Weight card. An out-of-date weigh-in is still shown, muted and
 * marked, with no comparisons, because comparing it would describe the past as now.
 */
object WeighInAge {
    /** A weigh-in more than this many days before the shown day is out of date. */
    const val WEIGHT_HINT_DAYS = 30L

    /** True when [weighIn] lies more than [WEIGHT_HINT_DAYS] days before [day]. */
    fun isOutOfDate(weighIn: LocalDate, day: LocalDate): Boolean =
        weighIn.isBefore(day.minusDays(WEIGHT_HINT_DAYS))
}
