// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.model.ActivityRuns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Chart streams from the synthetic FIT file fit_run_charts_synthetic.zip (fixtures/fit/make_synthetic_fit.py
 * `run_charts`: 20 min at 3 m/s, a 60 s timer pause at 600-660 s, a 30 m/s GPS spike at 100 s, cadence 85.5)
 * and the pure steps on made-up values.
 */
class FitStreamsTest {
    private fun parse(name: String): ActivityRuns {
        val download = requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing fixture $name"
        }.readBytes()
        return FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(download.inputStream())))
    }

    private fun sample(ts: Long, distance: Double? = null, speed: Double? = null, hr: Int? = null) =
        FitLaps.Sample(ts, null, null, distance, null, hr, speed)

    @Test
    fun runChartsStreamsAreThinnedCleanedAndPaused() {
        val streams = requireNotNull(parse("fit_run_charts_synthetic.zip").streams)
        // 1,200 s of wall clock -> 3 s points; the paused minute has none.
        assertEquals(3, streams.stepSeconds)
        assertEquals(1_930_721_820L, streams.startEpochSeconds)
        assertTrue(streams.size in 370..410)
        assertTrue(streams.seconds.none { it in 601..660 })
        // The 30 m/s spike is gone: every point is the steady 3 m/s.
        streams.speedMps.filterNotNull().forEach { assertEquals(3.0, it, 1e-9) }
        // Cadence 85 + 64/128; heart rate as recorded.
        assertEquals(listOf(85.5), streams.cadence.filterNotNull().distinct())
        assertEquals(listOf(110, 130, 150, 165, 180), streams.heartRate.filterNotNull().distinct())
        assertEquals(50.0, streams.altitudeMeters.first()!!, 0.5)
        assertEquals(110.0, streams.altitudeMeters.last()!!, 0.5)
        assertEquals(3420.0, streams.distanceMeters.last()!!, 3.0)
    }

    @Test
    fun streamsWindowAndDistanceLookup() {
        val streams = requireNotNull(parse("fit_run_charts_synthetic.zip").streams)
        val start = streams.startEpochSeconds
        assertEquals(1800.0, streams.distanceAt(start + 600)!!, 3.0)
        // During the pause the distance stands still.
        assertEquals(1800.0, streams.distanceAt(start + 630)!!, 6.0)
        val lap2 = streams.window(start + 660, start + 1200)
        assertTrue(lap2.seconds.all { it in 660..1200 })
        assertEquals(lap2.size, lap2.heartRate.size)
    }

    @Test
    fun timerEventsGivePauses() {
        val event = { ts: Long, type: Long ->
            FitParser.Message(FitStreams.MESG_EVENT, mapOf(253 to ts, 0 to 0L, 1 to type))
        }
        val pauses = FitStreams.pauses(
            listOf(
                event(100, 0),
                event(200, 1),
                event(260, 0),
                // A non-timer event is ignored.
                FitParser.Message(FitStreams.MESG_EVENT, mapOf(253 to 300L, 0 to 42L, 1 to 1L)),
                event(500, 4),
            ),
        )
        assertEquals(listOf(200L..260L), pauses)
    }

    @Test
    fun spikesAreReplacedByTheirNeighboursMedian() {
        val cleaned = FitStreams.removeSpikes(listOf(3.0, 3.1, 2.9, 3.0, 30.0, 3.0, 3.1, null, 3.0))
        assertEquals(listOf(3.0, 3.1, 2.9, 3.0, 3.0, 3.0, 3.1, null, 3.0), cleaned)
        // A real change of pace (a sprint of several seconds) stays.
        val sprint = List(6) { 3.0 } + List(6) { 6.0 } + List(6) { 3.0 }
        assertEquals(sprint, FitStreams.removeSpikes(sprint))
    }

    @Test
    fun smoothingStopsAtPausesAndNulls() {
        val smoothed = FitStreams.smooth(
            values = listOf(1.0, 3.0, null, 10.0, 20.0),
            seconds = listOf(0, 1, 2, 100, 101),
            radiusSeconds = 5,
            maxGapSeconds = 10,
        )
        assertEquals(listOf(2.0, 2.0, null, 15.0, 15.0), smoothed)
    }

    @Test
    fun rawSpeedFallsBackToDistanceAndDropsImpossibleValues() {
        val samples = listOf(
            sample(0, distance = 0.0),
            sample(1, distance = 3.0),
            sample(2, distance = 6.0, speed = 2.5),
            sample(30, distance = 100.0),
            sample(31, distance = 200.0),
        )
        assertEquals(listOf(null, 3.0, 2.5, null, null), FitStreams.rawSpeeds(samples))
    }

    @Test
    fun stepKeepsAtMostMaxPoints() {
        assertEquals(1, FitStreams.stepFor(300))
        assertEquals(1, FitStreams.stepFor(FitStreams.MAX_POINTS - 1L))
        assertEquals(15, FitStreams.stepFor(7_200))
    }

    @Test
    fun fewerThanTwoPointsGiveNoStreams() {
        assertNull(FitStreams.build(listOf(sample(0, hr = 100)), emptyList()))
        assertNotNull(
            FitStreams.build(listOf(sample(0, hr = 100), sample(1, hr = 101)), emptyList()),
        )
    }

    @Test
    fun cacheKeepsStreamsAndZones() {
        val runs = parse("fit_run_charts_synthetic.zip")
        assertNotNull(runs.streams)
        assertNotNull(runs.hrZones)
        assertEquals(runs, ActivityRuns.decodeCache(ActivityRuns.encodeCache(runs)))
    }
}
