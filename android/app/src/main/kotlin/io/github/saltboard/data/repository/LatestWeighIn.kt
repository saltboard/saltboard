// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import java.time.LocalDate

/**
 * The one rule for "the latest weigh-in" (docs/ux-metric-detail.md "Weight"): the Weight detail
 * hero picks it here, from the weigh-ins of a range plus Garmin's `previousDateWeight`
 * ([WeightHistory.previous]), and so does every other screen that shows it (the Snapshot Weight
 * card), so they never disagree.
 */
object LatestWeighIn {
    /**
     * True for a real weigh-in: a weight above 0 and a day. Garmin can send `previousDateWeight`
     * as a placeholder whose fields are null or 0; that is no weigh-in.
     */
    fun isReal(entry: WeightEntry?): Boolean =
        entry != null && (entry.weightKg ?: 0.0) > 0.0 && entry.localDate != null

    /** Oldest first: by the weigh-in's own local day, then its time ([WeightEntry.date]). */
    val ORDER: Comparator<WeightEntry> =
        compareBy<WeightEntry> { it.localDate }.thenBy { it.date ?: 0L }

    /**
     * The latest real weigh-in among [entries] on or before [day] (by its own local day, then its
     * time), or null when there is none.
     */
    fun of(entries: Iterable<WeightEntry>, day: LocalDate): WeightEntry? = entries
        .filter { isReal(it) && !it.localDate!!.isAfter(day) }
        .maxWithOrNull(ORDER)

    /** The latest real weigh-in of [history] on or before [day]: its entries, else its previous. */
    fun of(history: WeightHistory, day: LocalDate): WeightEntry? =
        of(history.entries + listOfNotNull(history.previous), day)
}
