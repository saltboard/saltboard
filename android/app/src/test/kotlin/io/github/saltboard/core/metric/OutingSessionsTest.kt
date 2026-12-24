// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.Outings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which sessions Saltboard offers to join (docs/ux-activity-extras.md 3.5). Made-up times. */
class OutingSessionsTest {
    /**
     * A session that starts at [start] (`HH:mm`, UTC) and lasts [minutes] with pauses; the local
     * time is the same unless [localDay] and [localStart] say otherwise.
     */
    private fun session(
        id: Long,
        start: String,
        minutes: Int?,
        type: String = "wakesurfing",
        day: String = "2031-03-05",
        localDay: String = day,
        localStart: String = start,
    ) = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = type),
        startTimeLocal = "$localDay $localStart:00",
        startTimeGMT = "$day $start:00",
        duration = minutes?.let { it * 30.0 },
        elapsedDuration = minutes?.let { it * 60.0 },
    )

    @Test
    fun aSessionWithinAnHourBelongsToTheOutingFromBothSides() {
        val day = listOf(session(2, "09:00", 40), session(1, "08:00", 45))
        assertEquals(listOf(1L, 2L), outingOf(1, day))
        assertEquals(listOf(1L, 2L), outingOf(2, day))
    }

    @Test
    fun theBreakIsCountedFromTheEndWithThePauses() {
        // 08:00 + 60 min elapsed (30 min of it timed): 60 min until 10:00, 61 until 10:01.
        assertEquals(
            listOf(1L, 2L),
            outingOf(1, listOf(session(1, "08:00", 60), session(2, "10:00", 30))),
        )
        assertEquals(
            emptyList<Long>(),
            outingOf(1, listOf(session(1, "08:00", 60), session(2, "10:01", 30))),
        )
    }

    @Test
    fun threeInARowAreOneOuting() {
        val day = listOf(
            session(1, "08:00", 40),
            session(2, "09:10", 40),
            session(3, "10:20", 40),
            session(4, "14:00", 40),
        )
        listOf(1L, 2L, 3L).forEach { assertEquals(listOf(1L, 2L, 3L), outingOf(it, day)) }
        assertEquals(emptyList<Long>(), outingOf(4, day))
    }

    @Test
    fun otherSportsAndOtherDaysDoNotCount() {
        val run = session(2, "09:00", 40, type = "running")
        assertEquals(emptyList<Long>(), outingOf(1, listOf(session(1, "08:00", 45), run)))
        // A walk between two wakesurf sessions does not separate them.
        val walk = session(2, "08:50", 5, type = "walking")
        val around = listOf(session(1, "08:00", 45), walk, session(3, "09:00", 30))
        assertEquals(listOf(1L, 3L), outingOf(1, around))
        // Past midnight the local day changes, although only minutes pass.
        val late = session(1, "23:10", 40)
        val early = session(2, "00:05", 40, day = "2031-03-06")
        assertEquals(emptyList<Long>(), outingOf(1, listOf(late, early)))
    }

    /** The day is the local one, and the break is measured in UTC: a clock change adds nothing. */
    @Test
    fun theDayIsLocalAndTheBreakIsNot() {
        // UTC+4: midnight in UTC passes between two morning sessions.
        val first = session(
            1,
            "23:10",
            40,
            day = "2031-03-04",
            localDay = "2031-03-05",
            localStart = "03:10",
        )
        val second = session(2, "00:20", 40, localStart = "04:20")
        assertEquals(listOf(1L, 2L), outingOf(1, listOf(first, second)))
        // The clock goes forward an hour in the 30 min between them.
        val before = session(1, "00:00", 45, localStart = "01:00")
        val after = session(2, "01:15", 45, localStart = "03:15")
        assertEquals(listOf(1L, 2L), outingOf(2, listOf(before, after)))
    }

    @Test
    fun overlapsAndMissingTimesGiveNoOffer() {
        val overlap = listOf(session(1, "08:00", 45), session(2, "08:30", 45))
        assertEquals(emptyList<Long>(), outingOf(1, overlap))
        val unknown = listOf(session(1, "08:00", 45), session(2, "09:00", null))
        assertEquals(emptyList<Long>(), outingOf(1, unknown))
        assertEquals(emptyList<Long>(), outingOf(9, unknown))
        assertEquals(emptyList<Long>(), outingOf(1, emptyList()))
        // By hand they can still be joined.
        assertEquals(listOf(1L, 2L), sameSportThatDay(1, unknown).map { it.activityId })
    }

    @Test
    fun keptApartSessionsEndTheOutingBetweenThem() {
        val day = listOf(session(1, "08:00", 40), session(2, "09:00", 40), session(3, "10:00", 40))
        val apart = Outings().keepApart(listOf(1, 2))
        assertEquals(emptyList<Long>(), outingOf(1, day, apart))
        assertEquals(listOf(2L, 3L), outingOf(2, day, apart))
    }

    @Test
    fun anOfferTakesInWhatIsJoinedAlready() {
        assertEquals(listOf(1L, 2L), offerOf(listOf(1, 2), Outings()))
        val joins = Outings().join(listOf(2, 9))
        assertEquals(setOf(1L, 2L, 9L), offerOf(listOf(1, 2), joins).toSet())
        assertEquals(emptyList<Long>(), offerOf(listOf(2, 9), joins))
        assertEquals(emptyList<Long>(), offerOf(emptyList(), joins))
    }

    @Test
    fun aSpanNeedsAStartAndALength() {
        assertNull(SessionSpan.of(null, 60.0))
        assertNull(SessionSpan.of("2031-03-05 08:00:00", null))
        assertNull(SessionSpan.of("2031-03-05 08:00:00", 0.0))
        val first = checkNotNull(SessionSpan.of("2031-03-05T08:00:00.0", 1_800.0))
        val second = checkNotNull(SessionSpan.of("2031-03-05 08:20:00", 600.0))
        assertEquals(-600.0, first.breakBefore(second), 0.0)
    }
}
