// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

/**
 * The person's usual range, drawn as the baseline band behind a chart (docs/ux-metric-detail.md
 * "Usual band", docs/health.md §2.1): their own mean ± a fixed threshold, or Garmin's own HRV
 * balanced range. Never a population norm. One rule for the metric detail and the Trends
 * cards.
 */
object UsualBand {
    /** Resting HR: the usual ± 3 bpm (health.md §2). */
    const val RESTING_HR_BPM = 3.0

    /** Sleep duration: the usual ± 20 min, in hours (health.md §2.1). */
    const val SLEEP_HOURS = 20 / 60.0

    /** [SLEEP_HOURS] in seconds, as Garmin gives a night. */
    const val SLEEP_SECONDS = SLEEP_HOURS * 3_600

    /** VO2max: the mean ± 1 ml/kg/min (health.md §2). */
    const val VO2MAX = 1.0

    /** A VO2max band needs this many estimates: one alone is the line itself, not a usual. */
    const val VO2MAX_MIN_ESTIMATES = 2

    /** [mean] ± [threshold]; null without a mean (a baseline that is not valid yet). */
    fun around(mean: Double?, threshold: Double): ClosedFloatingPointRange<Double>? =
        mean?.let { (it - threshold)..(it + threshold) }

    /**
     * Garmin's balanced range [low]..[high]; null when a bound is missing or the range is empty.
     */
    fun balanced(low: Double?, high: Double?): ClosedFloatingPointRange<Double>? =
        if (low != null && high != null && high > low) low..high else null

    /**
     * VO2max: the mean of [estimates] (the precise values in the shown range) ± [VO2MAX]; null
     * below [VO2MAX_MIN_ESTIMATES].
     */
    fun vo2Max(estimates: Collection<Double>): ClosedFloatingPointRange<Double>? =
        estimates.takeIf { it.size >= VO2MAX_MIN_ESTIMATES }?.let { around(it.average(), VO2MAX) }
}
