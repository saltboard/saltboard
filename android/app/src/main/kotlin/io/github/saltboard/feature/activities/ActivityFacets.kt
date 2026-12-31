// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.sportTotals
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.IndexedActivity
import io.github.saltboard.data.activities.SportsInUse
import java.time.LocalDate
import java.time.YearMonth

/*
 * The chips, the filter options and the totals of the activity list, built from the user's own
 * history (the local activity index), unit-tested on the JVM: only sports, types and years they
 * have activities for, with the numbers of the chosen period.
 */

/**
 * A Garmin type he did, e.g. `wakesurfing` → "Wakesurf · 142" (name: `core.ui.activityTypeLabel`).
 */
data class TypeOption(val type: String, val count: Int)

/** A sport of the person's with its activities in the period. */
data class GroupOption(val group: ActivityGroup, val count: Int)

/** A sport with a chip of its own; [seconds] is its time in the period, null while not known. */
data class SportOption(val group: ActivityGroup, val seconds: Double?)

data class YearOption(val year: Int, val count: Int)

/**
 * Everything the list and its filters show that depends on the index.
 *
 * @property sports the chips: the sports with activities in the period, in the order of
 *   [SportsInUse], without those that are over ([past]). Their time adds up like every other total
 *   ([sportTotals]).
 * @property allSeconds the time of every activity of the period; null while not known.
 * @property past sports that are over ([SportsInUse]) and have activities in the period (or are
 *   selected); they wait in the sheet behind "More sports".
 * @property groups sports that bundle several of the person's types (or are selected), as in
 *   [sports] but with their number.
 * @property types types with at least [RARE_BELOW] activities in the period (and selected ones),
 *   most frequent first.
 * @property moreTypes rarer types (1 or 2 activities in the period), shown under "More".
 * @property years years with data (newest first), with counts for the selected types.
 * @property months the totals of the activities the list shows in a month.
 * @property summary totals of the whole filtered set (docs/ux-activities.md section 5).
 *
 * While the index is still being built, every time and total that needs a day which has not been
 * read yet is left out, because it would be wrong.
 */
data class ActivityFacets(
    val sports: List<SportOption>,
    val allSeconds: Double?,
    val past: List<GroupOption>,
    val groups: List<GroupOption>,
    val types: List<TypeOption>,
    val moreTypes: List<TypeOption>,
    val years: List<YearOption>,
    val months: Map<YearMonth, ActivityTotals>,
    val summary: ActivityTotals?,
    val complete: Boolean,
)

/** Types with fewer activities than this (in the period) go under "More". */
const val RARE_BELOW = 3

/**
 * Activities of [entries] within [range] (all when null). Entries without a date only count without
 * a period.
 */
fun inRange(entries: List<IndexedActivity>, range: DateRange?): List<IndexedActivity> {
    if (range == null) return entries
    return entries.filter { e -> e.localDate?.let { it in range } ?: false }
}

/** The [ActivityFacets] of [entries], the index as far as it was read, for [filter]. */
fun buildFacets(
    entries: List<IndexedActivity>,
    complete: Boolean,
    filter: ActivityFilter,
    today: LocalDate,
): ActivityFacets = FacetsBuilder(entries, complete, filter, today).build()

private class FacetsBuilder(
    private val entries: List<IndexedActivity>,
    private val complete: Boolean,
    private val filter: ActivityFilter,
    private val today: LocalDate,
) {
    private val range = filter.range(today)
    private val inPeriod = inRange(entries, range)
    private val matching = inPeriod.filter { filter.matchesType(it.type) }
    private val oldestRead = entries.mapNotNull { it.localDate }.minOrNull()

    /** The period's totals are true: no activity of it is missing. */
    private val covered = complete || (range != null && readBackTo(range.start))

    private val totals = sportTotals(inPeriod.map { it.toSummaryActivity() })
    private val inUse = SportsInUse.of(entries, today)

    /** The sports that are over; a period that ended before then has every sport of its own. */
    private val over: Set<ActivityGroup> = inUse.past.map { it.group }.toSet()
        .takeUnless { range != null && range.endInclusive.isBefore(SportsInUse.from(today)) }
        .orEmpty()

    fun build(): ActivityFacets {
        val (common, rare) = types().partition {
            it.count >= RARE_BELOW || it.type in filter.types
        }
        return ActivityFacets(
            sports = sports(),
            allSeconds = secondsOf(inPeriod).takeIf { covered },
            past = past(),
            groups = groups(),
            types = common,
            moreTypes = rare,
            years = years(),
            months = months(),
            summary = if (covered) totalsOf(matching) else null,
            complete = complete,
        )
    }

    private fun sports(): List<SportOption> {
        val seconds = totals.associate { it.group to it.seconds }
        val chosen = filter.groups - seconds.keys
        return (seconds.keys + chosen).filter { it !in over }
            // Those of the last weeks first; the others keep their order, the longest first.
            .sortedBy { group ->
                inUse.now.indexOf(group).takeIf { it >= 0 } ?: Int.MAX_VALUE
            }
            .map { SportOption(it, (seconds[it] ?: 0.0).takeIf { covered }) }
    }

    /** The latest first; one without an activity in the period is hidden unless selected. */
    private fun past(): List<GroupOption> {
        val counts = totals.associate { it.group to it.count }
        return inUse.past.map { it.group }.filter { it in over }
            .filter { it in counts || it in filter.groups }
            .map { GroupOption(it, counts[it] ?: 0) }
    }

    /** Counts in the period; types without an activity in it are hidden unless selected. */
    private fun types(): List<TypeOption> {
        val counts = inPeriod.groupingBy { it.type }.eachCount()
        return (counts.keys + filter.types).map { TypeOption(it, counts[it] ?: 0) }
            .sortedWith(compareByDescending<TypeOption> { it.count }.thenBy { it.type })
    }

    /** Only those that bundle several types: one with a single type would repeat its type chip. */
    private fun groups(): List<GroupOption> {
        val typesPerGroup = entries.map { it.type }.distinct()
            .groupingBy { ActivityGroup.fromTypeKey(it) }.eachCount()
        val counts = totals.associate { it.group to it.count }
        return ActivityGroup.entries
            .filter { it !in over }
            .filter { group ->
                group in filter.groups ||
                    (group in counts && (typesPerGroup[group] ?: 0) > 1)
            }
            .map { GroupOption(it, counts[it] ?: 0) }
            .sortedWith(compareByDescending<GroupOption> { it.count }.thenBy { it.group.ordinal })
    }

    /** Every year with data, counted for the selected types; zero years hidden unless selected. */
    private fun years(): List<YearOption> {
        val selected = (filter.period as? ActivityPeriod.Year)?.year
        val counts = entries.filter { filter.matchesType(it.type) }
            .mapNotNull { it.localDate?.year }
            .groupingBy { it }.eachCount()
        return (counts.keys + listOfNotNull(selected))
            .map { YearOption(it, counts[it] ?: 0) }
            .sortedByDescending { it.year }
    }

    /** The months of the list; one that the period cuts has the totals of its shown part. */
    private fun months(): Map<YearMonth, ActivityTotals> = matching
        .groupBy { entry -> entry.localDate?.let(YearMonth::from) }
        .mapNotNull { (month, items) -> month?.let { it to totalsOf(items) } }
        .filter { (month, _) ->
            val first = month.atDay(1)
            complete || readBackTo(maxOf(first, range?.start ?: first))
        }
        .toMap()

    private fun totalsOf(items: List<IndexedActivity>): ActivityTotals =
        ActivityTotals.of(items.map { it.toSummaryActivity() })

    private fun secondsOf(items: List<IndexedActivity>): Double = totalsOf(items).durationS

    /**
     * Whether an index that is still being built holds every activity from [day] on: it is read
     * newest first, so it does once an older one is in it. A day in between, as the start of an
     * activity abroad can lie on the day before.
     */
    private fun readBackTo(day: LocalDate): Boolean = oldestRead?.isBefore(day.minusDays(1)) == true
}

/**
 * What to send to the search for a filter: a date range (null = open-ended), or nothing because
 * nothing matches.
 */
sealed interface RequestRange {
    data class Range(val range: DateRange?) : RequestRange
    data object None : RequestRange
}

/**
 * The date range to send to the search for [filter], narrowed with a complete index: it starts at
 * the oldest matching activity, so a seasonal type (wakesurf) does not page through years of walks.
 * For a sport that is over ([SportsInUse.from]) it ends at the newest one: the list is read newest
 * first and a load stops after some pages without a match, so what came since would leave it empty.
 * Returns [RequestRange.None] when the index proves nothing matches.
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
    val newest = matching.mapNotNull { it.localDate }.max()
    val isOver = newest.isBefore(SportsInUse.from(today))
    val earliestOverall = entries.mapNotNull { it.localDate }.minOrNull()
    return when {
        base != null -> RequestRange.Range(
            DateRange(
                maxOf(oldest, base.start),
                if (isOver) newest else base.endInclusive,
            ),
        )

        isOver -> RequestRange.Range(DateRange(oldest, newest))

        // Open end: one day past today, so an activity started "tomorrow" in another time zone
        // still shows.
        earliestOverall != null && oldest.isAfter(
            earliestOverall,
        ) -> RequestRange.Range(DateRange(oldest, maxOf(today.plusDays(1), oldest)))

        else -> RequestRange.Range(null)
    }
}
