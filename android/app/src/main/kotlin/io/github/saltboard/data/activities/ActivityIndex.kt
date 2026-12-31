// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.SummaryActivity
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.repository.GarminLimits
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/**
 * One activity in the local type/year index: just enough to list the user's own types and years,
 * count them and sum time, distance and active kcal, without downloading the list again.
 */
@Serializable
data class IndexedActivity(
    val id: Long,
    /** Garmin `typeKey`, e.g. `wakesurfing`. */
    val type: String,
    /** Local start date `YYYY-MM-DD`, null when Garmin sent no start time. */
    val date: String? = null,
    val durationS: Double? = null,
    val distanceM: Double? = null,
    /** Active calories (total minus resting) in kcal; null when Garmin gave no valid split. */
    val activeKcal: Double? = null,
) {
    /** [date] as a day, read once: the lists and totals of thousands of activities go by it. */
    @Transient
    val localDate: LocalDate? = date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** This entry as a [SummaryActivity]. */
    fun toSummaryActivity(): SummaryActivity = SummaryActivity(
        typeKey = type,
        durationS = durationS,
        distanceM = distanceM,
        activeKcal = activeKcal,
    )

    companion object {
        fun from(item: ActivityListItem) = IndexedActivity(
            id = item.activityId,
            type = item.typeKey,
            date = item.startLocalDateTime?.toLocalDate()?.toString(),
            durationS = item.duration?.takeIf { it > 0 },
            distanceM = item.distance?.takeIf { it > 0 },
            activeKcal = ActivityTotals.activeCalories(item.calories, item.bmrCalories),
        )
    }
}

/**
 * Every activity of the account (newest first), cached on disk and refreshed incrementally: only
 * the newest pages are fetched until a known activity shows up ([ActivityIndexSync]).
 *
 * @property complete the whole history has been read once (the oldest page was reached).
 * @property readOn the day (`YYYY-MM-DD`) on which Garmin gave the pages of the last refresh that
 *   ended without an error; null in an index written before this was kept.
 */
@Serializable
data class ActivityIndex(
    val version: Int = FORMAT_VERSION,
    val complete: Boolean = false,
    val entries: List<IndexedActivity> = emptyList(),
    val readOn: String? = null,
) {
    /** The day of [readOn], once the whole history has been read; else null. */
    val wholeOn: LocalDate?
        get() = readOn?.takeIf { complete }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /**
     * True when every activity up to [day] is here: the whole history was read, and once more after
     * that day was over.
     */
    fun covers(day: LocalDate): Boolean = wholeOn?.isAfter(day) == true

    companion object {
        /**
         * Bumped when [IndexedActivity] gains data that old entries lack: an index of another
         * version is dropped and rebuilt once. 2: [IndexedActivity.activeKcal] (summaries).
         */
        const val FORMAT_VERSION = 2
    }
}

/**
 * Incremental refresh of an [ActivityIndex] from the newest-first activity search (pure logic,
 * unit-tested).
 *
 * - Pages are read from offset 0. Every activity read is inserted or updated (renames, type
 *   changes).
 * - Once the index is [ActivityIndex.complete], reading stops at the first page that holds an
 *   already known activity, so a normal refresh costs one request.
 * - The first page also drops known activities newer than its oldest row that are no longer listed
 *   (deleted on Garmin recently).
 * - An incomplete index (first build, or a build that was interrupted) is read to the end.
 */
object ActivityIndexSync {
    /** Page size of the index requests ([GarminLimits.ACTIVITY_SWEEP_PAGE]). */
    const val PAGE = GarminLimits.ACTIVITY_SWEEP_PAGE

    /** Safety cap: 200 pages = 20,000 activities. */
    const val MAX_PAGES = 200

    /**
     * Runs one refresh. [fetch] returns the page at an offset (newest first); [onProgress] gets the
     * index after every page, so a first build can show counts while it runs. Exceptions of [fetch]
     * propagate; the last [onProgress] value is the progress made until then.
     */
    suspend fun sync(
        index: ActivityIndex,
        pageSize: Int = PAGE,
        fetch: suspend (start: Int) -> List<ActivityListItem>,
        onProgress: suspend (ActivityIndex) -> Unit = {},
    ): ActivityIndex {
        val knownBefore = index.entries.mapTo(HashSet()) { it.id }
        var current = index
        var offset = 0
        var pages = 0
        while (pages < MAX_PAGES) {
            val rows = fetch(offset)
            // Rows without an id cannot be indexed; paging counts every row.
            val page = rows.filter { it.activityId > 0 }.distinctBy { it.activityId }
            pages++
            val end = GarminLimits.isLastActivityPage(rows.size, pageSize)
            var entries = current.entries
            if (offset == 0) entries = dropDeleted(entries, page, end)
            entries = upsert(entries, page.map(IndexedActivity::from))
            val hitKnown = page.any { it.activityId in knownBefore }
            current = current.copy(entries = entries, complete = current.complete || end)
            onProgress(current)
            if (end || (current.complete && hitKnown)) break
            offset += rows.size
        }
        return current
    }

    /**
     * Known activities that the first page should list but does not (deleted on Garmin). With a
     * full page only activities strictly newer than its oldest row are checked (same-day rows may
     * sit on the next page); when the first page is also the last, everything not on it is gone.
     */
    internal fun dropDeleted(
        entries: List<IndexedActivity>,
        firstPage: List<ActivityListItem>,
        end: Boolean,
    ): List<IndexedActivity> {
        val listed = firstPage.mapTo(HashSet()) { it.activityId }
        if (end) return entries.filter { it.id in listed }
        val oldest =
            firstPage.mapNotNull { it.startLocalDateTime?.toLocalDate() }.minOrNull()
                ?: return entries
        return entries.filter { entry ->
            val date = entry.localDate
            entry.id in listed || date == null || !date.isAfter(oldest)
        }
    }

    /**
     * Replaces entries with the same id, adds new ones, keeps the result newest first (date, then
     * id).
     */
    internal fun upsert(
        entries: List<IndexedActivity>,
        fresh: List<IndexedActivity>,
    ): List<IndexedActivity> {
        if (fresh.isEmpty()) return entries
        val byId = LinkedHashMap<Long, IndexedActivity>(entries.size + fresh.size)
        entries.forEach { byId[it.id] = it }
        fresh.forEach { byId[it.id] = it }
        return byId.values.sortedWith(NEWEST_FIRST)
    }

    private val NEWEST_FIRST: Comparator<IndexedActivity> =
        compareByDescending<IndexedActivity> { it.date ?: "" }.thenByDescending { it.id }
}
