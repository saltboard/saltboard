// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.ActivityIndexStore
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsEdit
import io.github.saltboard.data.model.OutingsNotice
import io.github.saltboard.data.repository.GarminLimits
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Joined sessions in the list: one row, an offer, and the same counts as before. Made up. */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivitiesJoinedTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.of(2031, 3, 11)
    private lateinit var dir: File

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        dir = Files.createTempDirectory("saltboard-joined").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        dir.deleteRecursively()
    }

    private class Repo : GarminRepository by FakeGarminRepository() {
        var all: List<ActivityListItem> = emptyList()
        var requests = 0

        override suspend fun activities(
            start: Int,
            limit: Int,
            range: DateRange?,
            activityType: String?,
            refresh: Boolean,
        ): List<ActivityListItem> {
            requests++
            return all.drop(start).take(limit)
        }
    }

    private fun session(id: Long, start: String, day: String = "2031-03-11") = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = "wakesurfing"),
        startTimeLocal = "$day $start:00",
        startTimeGMT = "$day $start:00",
        duration = 2_400.0,
        elapsedDuration = 2_700.0,
        distance = 6_000.0,
    )

    private val repo = Repo()
    private val outings = FakeOutings()

    private fun TestScope.open() = ActivitiesViewModel(
        repo,
        ActivityIndexStore(repo, File(dir, "index.json"), SessionFence(), dispatcher),
        outings,
        initialFilter = ActivityFilter(),
        clock = FakeClock({ today }, { 0L }),
        compute = dispatcher,
    ).also { advanceUntilIdle() }

    private val ActivitiesViewModel.rows get() = state.value.sections.flatMap { it.rows }

    /** `2`, `J2` for a joined row, `O2` for the offer under 2. */
    private val ActivitiesViewModel.text
        get() = rows.joinToString(" ") { row ->
            when (row) {
                is SessionRow.Single -> "${row.first.activityId}"
                is SessionRow.Joined -> "J${row.first.activityId}"
                is SessionRow.Offer -> "O${row.first.activityId}"
            }
        }

    @Test
    fun joiningTurnsTheOfferIntoOneRowAndUndoBringsItBack() = runTest(dispatcher) {
        repo.all = listOf(session(2, "09:15"), session(1, "08:00"))
        val vm = open()
        assertEquals("2 O2 1", vm.text)
        val requests = repo.requests

        vm.sessionEdits.join(listOf(1, 2))
        advanceUntilIdle()
        assertEquals("J2", vm.text)
        val notice = outings.notice.value as OutingsNotice.Done
        assertEquals(OutingsEdit.Joined, notice.change.edit)

        vm.sessionEdits.undo(notice.change)
        advanceUntilIdle()
        assertEquals("2 O2 1", vm.text)
        assertEquals("no request for a join", requests, repo.requests)
    }

    @Test
    fun keepingSeparateIsRememberedAndCanBeUndone() = runTest(dispatcher) {
        repo.all = listOf(session(2, "09:15"), session(1, "08:00"))
        val vm = open()
        vm.sessionEdits.keepApart(listOf(1, 2))
        advanceUntilIdle()
        assertEquals("2 1", vm.text)
        assertEquals("2 1", open().text)

        val notice = outings.notice.value as OutingsNotice.Done
        vm.sessionEdits.undo(notice.change)
        advanceUntilIdle()
        assertEquals("2 O2 1", vm.text)
    }

    /** Counts, totals and records stay Garmin's: a join only changes the rows. */
    @Test
    fun aJoinChangesNoCountAndNoTotal() = runTest(dispatcher) {
        repo.all = listOf(session(2, "09:15"), session(1, "08:00"))
        val vm = open()
        val before = vm.state.value
        outings.stored = Outings().join(listOf(1, 2))
        advanceUntilIdle()
        val after = vm.state.value
        assertEquals("J2", vm.text)
        assertEquals(before.items, after.items)
        assertEquals(before.facets, after.facets)
        assertEquals(2, after.items.size)
    }

    /** The part that ends the page stands with its own numbers until the next page is there. */
    @Test
    fun aPageBorderInsideAnOutingWaitsForTheNextPage() = runTest(dispatcher) {
        val newer = (1..GarminLimits.ACTIVITY_PAGE - 1).map { i ->
            session(100L - i, "08:00", day = "${today.minusDays(i.toLong())}")
        }
        val last = "${today.minusDays(40)}"
        repo.all = newer + session(2, "09:15", last) + session(1, "08:00", last)
        val vm = open()
        assertEquals(SessionRow.Single(repo.all[19]), vm.rows.last())

        outings.stored = Outings().join(listOf(1, 2))
        advanceUntilIdle()
        val alone = vm.rows.last() as SessionRow.Joined
        assertEquals(2, alone.ids.size)
        assertEquals("shown as one session", 1, alone.parts.size)
        assertEquals(2_400.0, alone.total.duration!!, 0.0)

        vm.loadMore()
        advanceUntilIdle()
        val whole = vm.rows.last() as SessionRow.Joined
        assertEquals(2, whole.parts.size)
        assertEquals(4_800.0, whole.total.duration!!, 0.0)
        assertEquals("the row keeps its key", alone.first.activityId, whole.first.activityId)
    }

    /** The watch syncs the second session later: the offer appears with it. */
    @Test
    fun aPartThatArrivesLaterIsOffered() = runTest(dispatcher) {
        repo.all = listOf(session(1, "08:00"))
        val vm = open()
        assertEquals("1", vm.text)
        repo.all = listOf(session(2, "09:15"), session(1, "08:00"))
        vm.refresh()
        advanceUntilIdle()
        assertEquals("2 O2 1", vm.text)
    }

    @Test
    fun anEditThatCannotBeStoredSaysSo() = runTest(dispatcher) {
        repo.all = listOf(session(2, "09:15"), session(1, "08:00"))
        outings.failure = IOException("disk full")
        val vm = open()
        vm.sessionEdits.join(listOf(1, 2))
        advanceUntilIdle()
        assertEquals(OutingsNotice.NotStored, outings.notice.value)
        assertEquals("2 O2 1", vm.text)
    }
}
