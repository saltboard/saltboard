// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

/**
 * A loaded value and when its live (not yet final) data was fetched from Garmin; null = all final.
 * [fetchedAtMillis] is the oldest fetch time of every response used, final or not (null = none
 * reported): screens whose data has no day of its own in the cache policy (an activity) judge
 * freshness from it.
 */
data class Fetched<out T>(
    val value: T,
    val updatedAtMillis: Long?,
    val fetchedAtMillis: Long? = null,
)
