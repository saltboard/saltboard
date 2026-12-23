// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.Outings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The rows of a list with joined sessions and offers (ux-activity-extras.md 3.6). Made up. */
class SessionRowsTest {
    private fun session(
        id: Long,
        start: String,
        type: String = "wakesurfing",
        day: String = "2031-03-05",
    ) = ActivityListItem(
        activityId = id,
        activityName = "Lagoon",
        activityType = ActivityType(typeKey = type),
        startTimeLocal = "$day $start:00",
        startTimeGMT = "$day $start:00",
        duration = 2_400.0,
        elapsedDuration = 2_700.0,
        distance = 6_000.0,
        averageSpeed = 2.5,
        maxSpeed = 5.0 + id,
        averageHR = 120.0 + id,
    )

    /** Newest first: a run, three sessions 15 min apart, and a walk of the day before. */
    private val run = session(5, "18:00", type = "running")
    private val third = session(3, "10:00")
    private val second = session(2, "09:00")
    private val first = session(1, "08:00")
    private val walk = session(4, "09:00", type = "walking", day = "2031-03-04")
    private val all = listOf(run, third, second, first, walk)

    private fun rows(
        shown: List<ActivityListItem> = all,
        known: List<ActivityListItem> = shown,
        outings: Outings = Outings(),
        complete: Boolean = true,
    ) = sessionRows(shown, known, outings, complete)

    /** `5`, `J3[1, 2]` for joined sessions, `O3[1, 2, 3]` for an offer. */
    private fun List<SessionRow>.text() = joinToString(" ") { row ->
        when (row) {
            is SessionRow.Single -> "${row.first.activityId}"
            is SessionRow.Joined -> "J${row.first.activityId}${row.parts.map { it.activityId }}"
            is SessionRow.Offer -> "O${row.first.activityId}${row.ids}"
        }
    }

    @Test
    fun threeInARowAreOneOfferUnderTheNewest() {
        assertEquals("5 3 O3[1, 2, 3] 2 1 4", rows().text())
        val offer = rows().filterIsInstance<SessionRow.Offer>().single()
        assertNull("the breaks differ", offer.breakSeconds)
        val two = rows(listOf(second, first)).filterIsInstance<SessionRow.Offer>().single()
        assertEquals(900.0, two.breakSeconds!!, 0.0)
    }

    @Test
    fun joinedSessionsAreOneRowWithTheirTotals() {
        val rows = rows(outings = Outings().join(listOf(3, 1, 2)))
        assertEquals("5 J3[1, 2, 3] 4", rows.text())
        val total = (rows[1] as SessionRow.Joined).total
        assertEquals("starts with the first", first.startTimeLocal, total.startTimeLocal)
        assertEquals("Lagoon", total.activityName)
        assertEquals(7_200.0, total.duration!!, 0.0)
        assertEquals(18_000.0, total.distance!!, 0.0)
        assertEquals(8.0, total.maxSpeed!!, 0.0)
        assertEquals(122.0, total.averageHR!!, 1e-9)
    }

    /** The third one still follows within the hour: the offer names everything it would join. */
    @Test
    fun anOfferCanAddToAJoin() {
        val rows = rows(outings = Outings().join(listOf(1, 2)))
        assertEquals("5 3 O3[1, 2, 3] J2[1, 2] 4", rows.text())
    }

    @Test
    fun whatIsKeptSeparateIsNotOfferedAgain() {
        val apart = Outings().keepApart(listOf(1, 2, 3))
        assertEquals("5 3 2 1 4", rows(outings = apart).text())
        // One that arrives later is offered to the session it follows, not to the others.
        val fourth = session(6, "10:50")
        val later = rows(listOf(run, fourth, third, second, first), outings = apart)
        assertEquals("5 6 O6[3, 6] 3 2 1", later.text())
    }

    /** The next page can bring another session of the last day, which would change the offer. */
    @Test
    fun theLastDayWaitsForTheNextPage() {
        val page = listOf(run, third, second)
        assertEquals("5 3 2", rows(page, complete = false).text())
        assertEquals("5 3 O3[2, 3] 2", rows(page, complete = true).text())
        assertEquals("5 3 O3[1, 2, 3] 2 1 4", rows(complete = false).text())
    }

    /** A part on a page not loaded yet, or deleted: the row counts and adds up the others. */
    @Test
    fun aRowWithoutAllItsPartsAddsUpTheKnownOnes() {
        val rows = rows(listOf(third, second), outings = Outings().join(listOf(1, 2, 3)))
        val row = rows.single() as SessionRow.Joined
        assertEquals(3, row.ids.size)
        assertEquals("the number of parts it shows", 2, row.parts.size)
        assertEquals(second.startTimeLocal, row.total.startTimeLocal)
        assertEquals(4_800.0, row.total.duration!!, 0.0)
        assertEquals(12_000.0, row.total.distance!!, 0.0)
    }

    /** A type changed in Garmin Connect after joining: the filter hides one part, not its share. */
    @Test
    fun aFilterThatHidesAPartKeepsTheWholeRow() {
        val joins = Outings().join(listOf(1, 2))
        val known = listOf(second, first)
        val rows = rows(shown = listOf(second), known = known, outings = joins)
        assertEquals("J2[1, 2]", rows.text())
        assertEquals("", rows(shown = emptyList(), known = known, outings = joins).text())
    }

    @Test
    fun anOfferStandsUnderTheNewestShownSession() {
        assertEquals("2 O2[1, 2, 3]", rows(shown = listOf(second), known = all).text())
        // Another sport recorded in the break does not end the outing.
        val between = session(7, "08:50", type = "walking")
        assertEquals("2 O2[1, 2] 7 1", rows(listOf(second, between, first)).text())
    }

    /** Every activity is behind exactly one row, so no count or sum of them can change. */
    @Test
    fun noActivityIsLostOrShownTwice() {
        listOf(
            Outings(),
            Outings().join(listOf(1, 2)),
            Outings().join(listOf(1, 3)).join(listOf(4, 5)),
        ).forEach { joins ->
            val behind = rows(outings = joins).flatMap { row ->
                when (row) {
                    is SessionRow.Single -> listOf(row.first)
                    is SessionRow.Joined -> row.parts
                    is SessionRow.Offer -> emptyList()
                }
            }
            assertEquals(all.map { it.activityId }.sorted(), behind.map { it.activityId }.sorted())
        }
    }
}
