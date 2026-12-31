// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityIndexSyncTest {
    private val start = LocalDate.parse("2026-01-01")

    /** Activity [id] on day [id] after 2026-01-01 (higher id = newer). */
    private fun act(id: Long, type: String = "walking") = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = type),
        startTimeLocal = "${start.plusDays(id)} 08:00:00",
        duration = 600.0,
        distance = 1000.0,
    )

    /** A fake newest-first search over [server] that counts requests. */
    private class FakeSearch(var server: List<ActivityListItem>, val pageSize: Int) {
        var requests = 0
        var failAtOffset: Int? = null
        suspend fun page(offset: Int): List<ActivityListItem> {
            requests++
            if (offset == failAtOffset) throw IOException("offline")
            return server.sortedByDescending { it.activityId }.drop(offset).take(pageSize)
        }
    }

    private fun sync(index: ActivityIndex, search: FakeSearch) =
        runBlocking { ActivityIndexSync.sync(index, search.pageSize, fetch = search::page) }

    @Test
    fun firstBuildReadsTheWholeHistory() {
        val search = FakeSearch((1L..25L).map { act(it) }, pageSize = 10)
        val index = sync(ActivityIndex(), search)
        assertTrue(index.complete)
        assertEquals(25, index.entries.size)
        assertEquals(3, search.requests)
        assertEquals((25L downTo 1L).toList(), index.entries.map { it.id })
        assertEquals("2026-01-26", index.entries.first().date)
    }

    @Test
    fun aSilentlyCappedPageDoesNotEndTheFirstBuild() {
        // Index pages ask for 100 rows; a Garmin that returns at most 50 must be read to the end.
        val search = FakeSearch((1L..120L).map { act(it) }, pageSize = 50)
        val index = runBlocking {
            ActivityIndexSync.sync(ActivityIndex(), ActivityIndexSync.PAGE, fetch = search::page)
        }
        assertTrue(index.complete)
        assertEquals(120, index.entries.size)
        assertEquals(3, search.requests)
    }

    @Test
    fun rowsWithoutAnIdAreSkippedButCountForPaging() {
        val rows = (1L..12L).map { act(it) } + ActivityListItem(activityName = "broken")
        val index = runBlocking {
            ActivityIndexSync.sync(ActivityIndex(), pageSize = 10, fetch = { offset ->
                rows.drop(offset).take(10)
            })
        }
        assertEquals((12L downTo 1L).toList(), index.entries.map { it.id })
    }

    @Test
    fun refreshWithNothingNewCostsOneRequest() {
        val search = FakeSearch((1L..25L).map { act(it) }, pageSize = 10)
        val built = sync(ActivityIndex(), search)
        search.requests = 0
        val again = sync(built, search)
        assertEquals(1, search.requests)
        assertEquals(built, again)
    }

    @Test
    fun newActivitiesAreAddedIncrementally() {
        val search = FakeSearch((1L..25L).map { act(it) }, pageSize = 10)
        val built = sync(ActivityIndex(), search)
        // 12 new activities: more than a page, so the second page (with known ones) ends the
        // refresh.
        search.server = search.server + (26L..37L).map { act(it, "wakesurfing") }
        search.requests = 0
        val updated = sync(built, search)
        assertEquals(2, search.requests)
        assertEquals(37, updated.entries.size)
        assertEquals(12, updated.entries.count { it.type == "wakesurfing" })
        assertEquals((37L downTo 1L).toList(), updated.entries.map { it.id })
    }

    @Test
    fun editedAndRecentlyDeletedActivitiesAreUpdated() {
        val search = FakeSearch((1L..25L).map { act(it) }, pageSize = 10)
        val built = sync(ActivityIndex(), search)
        // Activity 24 deleted on Garmin, 23 changed to a run; 3 (old, not re-read) stays as it was.
        search.server =
            search.server.filter { it.activityId != 24L }.map {
                if (it.activityId ==
                    23L
                ) {
                    act(23, "running")
                } else {
                    it
                }
            }
        val updated = sync(built, search)
        assertFalse(updated.entries.any { it.id == 24L })
        assertEquals("running", updated.entries.first { it.id == 23L }.type)
        assertEquals(24, updated.entries.size)
    }

    @Test
    fun interruptedBuildKeepsProgressAndIsCompletedLater() {
        val search = FakeSearch((1L..25L).map { act(it) }, pageSize = 10)
        search.failAtOffset = 20
        var progress: ActivityIndex? = null
        val failed = runCatching {
            runBlocking {
                ActivityIndexSync.sync(ActivityIndex(), 10, fetch = search::page, onProgress = {
                    progress =
                        it
                })
            }
        }
        assertTrue(failed.isFailure)
        assertEquals(20, progress!!.entries.size)
        assertFalse(progress.complete)
        // Next time the incomplete index is read to the end even though page 1 is all known.
        search.failAtOffset = null
        val done = sync(progress, search)
        assertTrue(done.complete)
        assertEquals(25, done.entries.size)
    }

    @Test
    fun emptyAccount() {
        val search = FakeSearch(emptyList(), pageSize = 10)
        val index = sync(ActivityIndex(), search)
        assertTrue(index.complete)
        assertTrue(index.entries.isEmpty())
        assertEquals(1, search.requests)
    }

    @Test
    fun indexedActivityFromListItem() {
        val entry = IndexedActivity.from(act(5, "lap_swimming"))
        assertEquals(IndexedActivity(5, "lap_swimming", "2026-01-06", 600.0, 1000.0), entry)
        assertEquals(LocalDate.parse("2026-01-06"), entry.localDate)
        val withCalories = IndexedActivity.from(act(6).copy(calories = 315.0, bmrCalories = 58.0))
        assertEquals(257.0, withCalories.activeKcal!!, 1e-9)
        val bare = IndexedActivity.from(ActivityListItem(activityId = 9))
        assertEquals(IndexedActivity(9, "other"), bare)
    }
}
