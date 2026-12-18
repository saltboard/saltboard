// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

/**
 * Maximum number of days per request (both ends included). Documented limits where Garmin states
 * them; otherwise the largest range a real call has confirmed: weight 1 year, HRV/maxmet 28 days.
 */
object GarminLimits {
    const val DAILY_SUMMARIES_DAYS = 365
    const val STEPS_DAYS = 28
    const val STRESS_DAYS = 28
    const val HYDRATION_DAYS = 31
    const val SLEEP_SUMMARIES_DAYS = 31
    const val BODY_BATTERY_DAYS = 31
    const val HRV_DAYS = 28
    const val MAXMET_DAYS = 28
    const val WEIGHT_DAYS = 365

    /** 28 days verified (`wellness_activities_28d`); 31 is untested. */
    const val WELLNESS_ACTIVITIES_DAYS = 28

    /** Page size of the activity search. */
    const val ACTIVITY_PAGE = 20

    /** Safety cap when paging through all activities of a period. */
    const val ACTIVITY_MAX_PER_PERIOD = 1000

    /** Page size of sweeps through whole periods and the activity index. */
    const val ACTIVITY_SWEEP_PAGE = 100

    /**
     * The largest activity-search page verified against Garmin (`limit=40`,
     * `fixtures/personal-api/index.json`). Sweeps ask for [ACTIVITY_SWEEP_PAGE] rows, but a page
     * with at least this many rows is never taken as the last one: if Garmin capped `limit`
     * silently, stopping at the first "short" page would lose activities.
     */
    const val ACTIVITY_VERIFIED_PAGE = 40

    /**
     * True when a search page of [rows] rows (asked for [requested]) is the last one. Costs one
     * extra (empty) request only when the real last page has between [ACTIVITY_VERIFIED_PAGE] and
     * [requested] - 1 rows.
     */
    fun isLastActivityPage(rows: Int, requested: Int): Boolean =
        rows < minOf(requested, ACTIVITY_VERIFIED_PAGE)
}
