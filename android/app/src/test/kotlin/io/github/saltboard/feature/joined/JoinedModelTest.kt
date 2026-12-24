// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.joined

import io.github.saltboard.R
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.PartState
import io.github.saltboard.data.repository.SessionLoad
import io.github.saltboard.feature.joined.JoinedTestSessions.activity
import io.github.saltboard.feature.joined.JoinedTestSessions.first
import io.github.saltboard.feature.joined.JoinedTestSessions.listed
import io.github.saltboard.feature.joined.JoinedTestSessions.second
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** What the joined view shows (docs/ux-activity-extras.md 3.6). Made-up data. */
class JoinedModelTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun ui(vararg sessions: JoinedSession) = joinedUi(sessions.toList(), UnitSystem.Metric)

    private fun ui(vararg loads: SessionLoad) =
        joinedUi(loads.map { JoinedSession(it) }, UnitSystem.Metric)

    private fun List<JoinedValue>.text() = map {
        "${it.metric.kind} ${it.metric.number} ${it.part}"
    }

    private fun JoinedUi.row(label: Int): List<String> {
        val row = rows.first { it.label == label }
        return (row.cells + row.whole).map { cell ->
            when (cell) {
                is JoinedCell.Value -> cell.value.metric.number
                is JoinedCell.Time -> clock(cell.seconds)
                is JoinedCell.Clock -> "${cell.time.toLocalTime()}"
                JoinedCell.None -> NO_VALUE
            }
        }
    }

    @Test
    fun theWholeHasTheTotalsAndNamesThePartOfAMaximum() {
        val ui = ui(first, second)
        assertEquals(
            listOf(
                "Waves 17 null",
                "RidingTime 28:20 null",
                "Distance 12.00 null",
                "LongestWave 410 0",
                "MaxSpeed 22.3 1",
            ),
            ui.whole.text(),
        )
        assertEquals("Lagoon Bay Wakesurf", ui.name)
        assertEquals(LocalDate.of(2031, 3, 5), ui.date)
        assertTrue(ui.hasTrack)
        assertNull(ui.missingPart)
    }

    /** The places stay, so switching between the whole and a part moves nothing. */
    @Test
    fun aPartHasItsOwnNumbersInTheSamePlaces() {
        val ui = ui(first, second)
        assertEquals(
            listOf(
                "Waves 8 null",
                "RidingTime 13:20 null",
                "Distance 6.00 null",
                "LongestWave 380 null",
                "MaxSpeed 22.3 null",
            ),
            ui.values(1).text(),
        )
        assertEquals(ui.whole, ui.values(null))
        assertEquals("a part that is gone", ui.whole, ui.values(7))
    }

    @Test
    fun theTablePutsThePartsBesideTheWhole() {
        val ui = ui(first, second)
        assertEquals(listOf("9", "8", "17"), ui.row(R.string.share_metric_waves))
        assertEquals(listOf("40:00", "40:00", "1:20:00"), ui.row(R.string.joined_recorded))
        assertEquals(listOf("410", "380", "410"), ui.row(R.string.joined_longest_wave))
        assertEquals(listOf("1:22", "1:16", "1:22"), ui.row(R.string.joined_longest_wave_time))
        assertEquals(listOf("121", "122", "122"), ui.row(R.string.act_stat_avg_hr))
        assertEquals(listOf("151", "152", "152"), ui.row(R.string.act_stat_max_hr))
        assertEquals(listOf("600"), ui.row(R.string.act_stat_calories).takeLast(1))
        assertEquals(listOf("9.0", "9.0", "9.0"), ui.row(R.string.act_stat_avg_speed))
        assertEquals(listOf("08:00", "09:15", "08:00"), ui.row(R.string.joined_start))
        assertEquals("km/h", ui.rows.first { it.label == R.string.joined_fastest_wave }.unit)
        assertNull(ui.rows.first { it.label == R.string.share_metric_waves }.unit)
    }

    @Test
    fun theBreakAndTheTimeFromStartToFinish() {
        val ui = ui(first, second)
        val pause = ui.breaks.single()
        assertEquals(1_800.0, pause.seconds, 0.0)
        assertEquals(LocalDateTime.of(2031, 3, 5, 8, 45), pause.from)
        assertEquals(LocalDateTime.of(2031, 3, 5, 9, 15), pause.to)
        assertEquals(7_200.0, ui.elapsedSeconds!!, 0.0)
    }

    /** A flight or a clock change between the parts: lengths are measured in UTC. */
    @Test
    fun anotherTimeZoneChangesTheClockNotTheBreak() {
        val abroad = second.copy(activity = activity(2, "2031-03-05T09:15", offsetHours = 2))
        val ui = ui(first, abroad)
        assertEquals(1_800.0, ui.breaks.single().seconds, 0.0)
        assertEquals(7_200.0, ui.elapsedSeconds!!, 0.0)
        assertEquals(listOf("08:00", "11:15", "08:00"), ui.row(R.string.joined_start))
    }

    @Test
    fun aSessionPastMidnightEndsOnTheNextDay() {
        val early = first.copy(activity = activity(1, "2031-03-05T22:00"))
        val late = second.copy(activity = activity(2, "2031-03-05T23:30"))
        val ui = ui(early, late)
        assertEquals(LocalDate.of(2031, 3, 5), ui.date)
        assertEquals(LocalDateTime.of(2031, 3, 6, 0, 15), ui.parts[1].end)
        assertEquals(8_100.0, ui.elapsedSeconds!!, 0.0)
    }

    /** Offline without the second file: what its list row knows adds up, the rest waits. */
    @Test
    fun aMissingPartLeavesOutOnlyTheTotalsItIsNeededFor() {
        val row = listed(activity(2, "2031-03-05T09:15"))
        val ui = ui(JoinedSession(first), JoinedSession(SessionLoad.Missing, row))
        assertEquals(1, ui.missingPart)
        assertEquals(
            listOf(
                "Waves – null",
                "RidingTime – null",
                "Distance 12.00 null",
                "LongestWave – null",
                "MaxSpeed – null",
            ),
            ui.whole.text(),
        )
        assertEquals(listOf("9", NO_VALUE, NO_VALUE), ui.row(R.string.share_metric_waves))
        assertEquals(listOf("40:00", "40:00", "1:20:00"), ui.row(R.string.joined_recorded))
        // The list's top speed can be the boat's.
        assertEquals(NO_VALUE, ui.row(R.string.joined_fastest_wave)[1])
        assertEquals(1_800.0, ui.breaks.single().seconds, 0.0)
        assertEquals("Waves – null", ui.values(1).text().first())
    }

    /** A ride in the boat without a wave: faster than any wave, and never the whole's speed. */
    @Test
    fun aPartWithoutWavesHasNoFastestWave() {
        val boat = second.copy(
            fit = JoinedTestSessions.file(
                "2031-03-05T09:15",
                count = 0,
                longest = 0.0,
                speed = 9.0,
            ),
        )
        val ui = ui(first, boat)
        assertEquals(listOf("9", "0", "9"), ui.row(R.string.share_metric_waves))
        assertEquals(listOf("18.0", NO_VALUE, "18.0"), ui.row(R.string.joined_fastest_wave))
        assertEquals("MaxSpeed – null", ui.values(1).text().last())
    }

    /** Without waves the speed is the best of the recording, under its usual name. */
    @Test
    fun withoutWavesTheSpeedKeepsItsName() {
        fun kite(load: SessionLoad.Ready) = load.copy(fit = load.fit?.copy(runs = emptyList()))
        val ui = ui(kite(first), kite(second))
        assertFalse(ui.hasWaves)
        assertEquals(listOf("43.2", "43.2", "43.2"), ui.row(R.string.act_stat_max_speed))
    }

    /** Without even a list row the lengths and breaks are not known, and nothing pretends so. */
    @Test
    fun anUnknownPartHasNoTimes() {
        val ui = ui(JoinedSession(first), JoinedSession(SessionLoad.Missing))
        assertNull(ui.elapsedSeconds)
        assertTrue(ui.breaks.isEmpty())
        assertTrue(ui.whole.drop(1).all { !it.known })
        assertEquals(listOf("08:00", NO_VALUE, "08:00"), ui.row(R.string.joined_start))
    }

    @Test
    fun aLoadingFileKeepsThePlaceOfTheMap() {
        val pending = second.copy(fit = null, complete = false, pending = true)
        val ui = ui(first.copy(fit = null, complete = false, pending = true), pending)
        assertEquals(listOf(PartState.Loading, PartState.Loading), ui.parts.map { it.state })
        assertFalse(ui.hasTrack)
        assertTrue(ui.trackPending)
        assertNull(ui.missingPart)
    }

    @Test
    fun aPartWithoutGpsHasNoTrackAndCountsInTheTotals() {
        val indoors = second.copy(fit = second.fit?.copy(trackLats = emptyList()))
        val ui = ui(first, indoors)
        assertTrue(ui.hasTrack)
        assertEquals(listOf(3, 0), ui.parts.map { it.points.size })
        assertEquals("Waves 17 null", ui.whole.text().first())
    }

    @Test
    fun poolsKeepTheirUnitAndMixedPoolsAddUpInMeters() {
        fun swim(id: Long, start: String, pool: LengthUnit) = SessionLoad.Ready(
            activity(id, start, type = "lap_swimming", distance = 1_371.6),
            null,
            ActivityRuns(poolUnit = pool),
        )
        val yards = ui(
            swim(1, "2031-03-05T08:00", LengthUnit.Yards),
            swim(2, "2031-03-05T09:15", LengthUnit.Yards),
        )
        assertEquals(listOf("1,500", "1,500", "3,000"), yards.row(R.string.act_stat_distance))
        assertEquals("yd", yards.rows.first { it.label == R.string.act_stat_distance }.unit)
        val mixed = ui(
            swim(1, "2031-03-05T08:00", LengthUnit.Yards),
            swim(2, "2031-03-05T09:15", LengthUnit.Meters),
        )
        assertEquals(listOf("1,500", "1,372", "2,743"), mixed.row(R.string.act_stat_distance))
        assertNull(
            "each cell has its own",
            mixed.rows.first {
                it.label ==
                    R.string.act_stat_distance
            }.unit,
        )
        assertEquals(SessionMetricKind.Distance, mixed.whole.first().metric.kind)
    }

    @Test
    fun differentNamesGiveTheSport() {
        val other = second.copy(activity = activity(2, "2031-03-05T09:15", name = "Evening"))
        assertNull(ui(first, other).name)
    }

    @Test
    fun theHeartRateHasAGapForTheBreak() {
        val chart = checkNotNull(joinedHeartRate(ui(first, second).parts))
        assertEquals(listOf(0.0..45.0, 75.0..120.0), chart.parts.map { it.range })
        assertEquals(45.0..75.0, chart.pauses.single().range)
        assertEquals(120.0, chart.length, 0.0)
        assertEquals(75.0, chart.parts[1].x.first(), 0.0)
        assertEquals(100.0, chart.parts[1].y.first(), 0.0)
    }

    /** A watch with a wrong clock: the file's own date and time place nothing outside its part. */
    @Test
    fun aFileFromAnotherDayKeepsItsHeartRate() {
        fun off(load: SessionLoad.Ready) = load.copy(
            fit = load.fit?.copy(
                streams = load.fit?.streams?.let {
                    it.copy(startEpochSeconds = it.startEpochSeconds - 86_400)
                },
            ),
        )
        val right = checkNotNull(ui(first, second).heartRate)
        assertEquals(right, ui(off(first), off(second)).heartRate)
        assertEquals(listOf(46, 46), right.parts.map { it.y.size })
    }

    /** Joined by hand with hours between them, the parts still fill the chart. */
    @Test
    fun aLongBreakIsDrawnNoLongerThanTheLongestPart() {
        val evening = SessionLoad.Ready(
            activity(2, "2031-03-05T18:45"),
            null,
            JoinedTestSessions.file("2031-03-05T18:45", count = 2, longest = 100.0, speed = 4.0),
        )
        val chart = checkNotNull(joinedHeartRate(ui(first, evening).parts))
        assertEquals(45.0..90.0, chart.pauses.single().range)
        assertEquals(36_000.0, chart.pauses.single().seconds, 0.0)
        assertEquals(135.0, chart.length, 0.0)
        assertEquals(46, chart.parts[1].y.size)
    }

    @Test
    fun withoutAHeartRateThereIsNoChart() {
        fun silent(load: SessionLoad.Ready) = load.copy(fit = load.fit?.copy(streams = null))
        assertNull(joinedHeartRate(ui(silent(first), silent(second)).parts))
        // One part with a heart rate is worth a chart; the other keeps its time.
        val one = checkNotNull(joinedHeartRate(ui(silent(first), second).parts))
        assertEquals(listOf(0, 46), one.parts.map { it.y.size })
    }
}
