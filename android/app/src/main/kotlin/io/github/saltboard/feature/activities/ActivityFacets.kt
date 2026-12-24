// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.SummaryActivity
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.IndexedActivity
import java.time.LocalDate

/*
 * Filter options built from the user's own history (the local activity index), unit-tested on the JVM:
 * only types and years they have activities for, sorted by count, with counts for the chosen period.
 */

/** A Garmin type he did, e.g. `wakesurfing` → "Wakesurf · 142" (name: `core.ui.activityTypeLabel`). */
data class TypeOption(val type: String, val count: Int)

/** A type group, offered when it spans more than one of his types (or is selected, e.g. from Trends). */
data class GroupOption(val group: ActivityGroup, val count: Int)

data class YearOption(val year: Int, val count: Int)

/**
 * Everything the filter UI shows that depends on the index.
 *
 * @property types types with ≥ [RARE_BELOW] activities in the period (plus selected ones), most frequent first.
 * @property moreTypes rarer types (1–2 activities in the period), shown under "More".
 * @property years years he has data for (newest first), with counts for the selected types.
 * @property summary totals of the whole filtered set (docs/ux-activity-summaries.md); null
 *   while the index is still being built and does not reach back to the start of the period yet,
 *   because the totals would be wrong.
 */
data class ActivityFacets(
    val groups: List<GroupOption>,
    val types: List<TypeOption>,
    val moreTypes: List<TypeOption>,
    val years: List<YearOption>,
    val summary: ActivityTotals?,
    val complete: Boolean,
)

/** Types with fewer activities than this (in the period) go under "More". */
const val RARE_BELOW = 3

/** Activities of [entries] within [range] (all when null). Entries without a date only count without a period. */
fun inRange(entries: List<IndexedActivity>, range: DateRange?): List<IndexedActivity> = if (range ==
    null
) {
    entries
} else {
    entries.filter { e -> e.localDate?.let { it in range } ?: false }
}

fun buildFacets(
    entries: List<IndexedActivity>,
    complete: Boolean,
    filter: ActivityFilter,
    today: LocalDate,
): ActivityFacets {
    val range = filter.range(today)
    val inPeriod = inRange(entries, range)

    // Types: counts in the period; zero-count types are hidden unless selected.
    val typeCounts = inPeriod.groupingBy { it.type }.eachCount()
    val allTypes = (typeCounts.keys + filter.types)
        .map { TypeOption(it, typeCounts[it] ?: 0) }
        .filter { it.count > 0 || it.type in filter.types }
        .sortedWith(compareByDescending<TypeOption> { it.count }.thenBy { it.type })
    val (common, rare) = allTypes.partition { it.count >= RARE_BELOW || it.type in filter.types }

    // Groups: only those that bundle several of his types (a one-type group would duplicate its type chip).
    val typesPerGroup = entries.map {
        it.type
    }.distinct().groupingBy { ActivityGroup.fromTypeKey(it) }.eachCount()
    val groupCounts = inPeriod.groupingBy { ActivityGroup.fromTypeKey(it.type) }.eachCount()
    val groups = ActivityGroup.entries
        .filter { g ->
            g in filter.groups ||
                ((groupCounts[g] ?: 0) > 0 && (typesPerGroup[g] ?: 0) > 1)
        }
        .map { GroupOption(it, groupCounts[it] ?: 0) }
        .sortedWith(compareByDescending<GroupOption> { it.count }.thenBy { it.group.ordinal })

    // Years: every year with data, counted for the selected types; zero years hidden unless selected.
    val selectedYear = (filter.period as? ActivityPeriod.Year)?.year
    val yearCounts = entries.filter { filter.matchesType(it.type) }
        .mapNotNull { it.localDate?.year }
        .groupingBy { it }.eachCount()
    val years = (entries.mapNotNull { it.localDate?.year }.toSet() + listOfNotNull(selectedYear))
        .map { YearOption(it, yearCounts[it] ?: 0) }
        .filter { it.count > 0 || it.year == selectedYear }
        .sortedByDescending { it.year }

    val matching = inPeriod.filter { filter.matchesType(it.type) }
    val covered = complete || (range != null && readBackTo(entries, range.start))
    val summary = if (covered) ActivityTotals.of(matching.map { it.toSummaryActivity() }) else null
    return ActivityFacets(groups, common, rare, years, summary, complete)
}

/**
 * Whether an index that is still being built holds every activity from [day] on: it is read newest
 * first, so it does once an older one is in it. A day in between, as the start of an activity
 * abroad can lie on the day before.
 */
private fun readBackTo(entries: List<IndexedActivity>, day: LocalDate): Boolean =
    entries.any { it.localDate?.isBefore(day.minusDays(1)) == true }

/** This index entry as a [SummaryActivity]. */
fun IndexedActivity.toSummaryActivity(): SummaryActivity = SummaryActivity(
    typeKey = type,
    durationS = durationS,
    distanceM = distanceM,
    activeKcal = activeKcal,
)

/** What to send to the search for a filter: a date range (null = open-ended), or nothing because nothing matches. */
sealed interface RequestRange {
    data class Range(val range: DateRange?) : RequestRange
    data object None : RequestRange
}

/**
 * The date range to send to the search for [filter], narrowed with a complete index: it starts at the oldest
 * matching activity, so a seasonal type (wakesurf) does not page through years of walks. Returns
 * [RequestRange.None] when the index proves nothing matches.
 */
fun requestRange(
    filter: ActivityFilter,
    entries: List<IndexedActivity>?,
    complete: Boolean,
    today: LocalDate,
): RequestRange {
    val base = filter.range(today)
    if (!filter.hasTypes || entries == null || !complete) return RequestRange.Range(base)
    val matching = inRange(entries, base).filter { filter.matchesType(it.type) }
    if (matching.isEmpty()) return RequestRange.None
    if (matching.any { it.localDate == null }) return RequestRange.Range(base)
    val oldest = matching.mapNotNull { it.localDate }.min()
    val earliestOverall = entries.mapNotNull { it.localDate }.minOrNull()
    return when {
        base != null -> RequestRange.Range(
            if (oldest.isAfter(base.start)) DateRange(oldest, base.endInclusive) else base,
        )

        // Open end: one day past today, so an activity started "tomorrow" in another time zone still shows.
        earliestOverall != null && oldest.isAfter(
            earliestOverall,
        ) -> RequestRange.Range(DateRange(oldest, maxOf(today.plusDays(1), oldest)))

        else -> RequestRange.Range(null)
    }
}
