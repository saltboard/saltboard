// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

/**
 * The most days of the long single requests ([SummaryPages], [WeighInSearch]; both ends included)
 * and the page sizes of the activity search. The bucketed ranges ([RangeCalls]) never ask for more
 * than [DefaultGarminRepository.BUCKET_DAYS].
 */
object GarminLimits {
    /** The most days `v2/dailysummaries` takes in one request. */
    const val DAILY_SUMMARIES_DAYS = 365

    /** The longest range a real call has confirmed. */
    const val WEIGHT_DAYS = 365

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
