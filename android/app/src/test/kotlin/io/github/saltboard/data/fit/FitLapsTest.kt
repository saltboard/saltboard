// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.data.model.ActivityRuns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Laps, pool lengths, workout steps and computed per-km splits from the synthetic FIT files written by
 * fixtures/fit/make_synthetic_fit.py (made-up activities in the open sea).
 */
class FitLapsTest {
    private fun parse(name: String): ActivityRuns {
        val download = requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing fixture $name"
        }.readBytes()
        return FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(download.inputStream())))
    }

    @Test
    fun runAutoLapsWithAStub() {
        val fit = parse("fit_run_laps_synthetic.zip")
        assertEquals(9, fit.laps.size)
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8, 9), fit.laps.map { it.number })
        assertEquals(List(8) { 1000.0 } + 40.0, fit.laps.map { it.distanceMeters!! })
        assertEquals(
            listOf(511.0, 492.0, 485.0, 468.0, 500.0, 524.0, 490.0, 461.0, 9.0),
            fit.laps.map {
                it.durationSeconds!!
            },
        )
        assertEquals(List(8) { 2 } + 7, fit.laps.map { it.trigger })
        assertEquals(2.169, fit.laps[7].avgSpeed!!, 1e-9) // 1000 m / 461 s, scaled by 1000
        assertEquals(140, fit.laps[0].avgHr)
        assertEquals(167, fit.laps[7].maxHr)
        assertEquals(5, fit.laps[0].ascentMeters)
        assertEquals(70, fit.laps[0].calories)
        assertEquals(1_930_285_620L, fit.laps[0].startEpochSeconds) // 2031-03-03T06:27:00Z
        assertEquals(1_930_285_620L + 511, fit.laps[0].endEpochSeconds)
        // One record per second, window inclusive.
        assertEquals(512, fit.laps[0].lats.size)
        assertEquals(fit.laps[0].lats.size, fit.laps[0].lons.size)
        // With 2+ laps no per-km splits are computed; flat course: no usable elevation profile.
        assertTrue(fit.kmSplits.isEmpty())
        assertNull(fit.elevation)
        assertNull(fit.poolLengthMeters)
        assertTrue(fit.runs.isEmpty())
    }

    @Test
    fun singleLapHikeGetsComputedKmSplits() {
        val fit = parse("fit_hike_synthetic.zip")
        assertEquals(1, fit.laps.size)
        val splits = fit.kmSplits
        assertEquals(4, splits.size)
        assertEquals(listOf(1000.0, 1000.0, 1000.0, 380.0), splits.map { it.distanceMeters!! })
        assertEquals(listOf(1000.0, 1000.0, 1000.0, 380.0), splits.map { it.durationSeconds!! })
        assertEquals(listOf(50, 50, 0, 0), splits.map { it.ascentMeters })
        assertEquals(listOf(0, 0, 50, 19), splits.map { it.descentMeters })
        assertEquals(1.0, splits[0].avgSpeed!!, 1e-9)
        assertEquals(1_930_367_580L, splits[0].startEpochSeconds)
        assertEquals(1_930_367_580L + 1000, splits[0].endEpochSeconds)
        assertEquals(1001, splits[0].lats.size)
        val profile = requireNotNull(fit.elevation)
        assertTrue(profile.distanceMeters.size <= 121)
        assertEquals(100.0, profile.altitudeMeters.first(), 1e-6)
        assertEquals(200.0, profile.altitudeMeters.max(), 0.5)
    }

    @Test
    fun poolIntervalsCarryTheirLengths() {
        val fit = parse("fit_pool_synthetic.zip")
        assertEquals(25.0, fit.poolLengthMeters!!, 1e-9)
        assertEquals(LengthUnit.Meters, fit.poolUnit)
        assertEquals(5, fit.laps.size)
        assertEquals(listOf(0, 1, 0, 1, 0), fit.laps.map { it.intensity })
        val first = fit.laps[0]
        assertEquals(4, first.lengths.size)
        assertEquals(listOf(26.0, 28.0, 29.0, 29.0), first.lengths.map { it.timerSeconds!! })
        assertEquals(listOf(36, 38, 39, 39), first.lengths.map { it.swolf })
        assertEquals(38, first.swolf)
        assertEquals(100.0, first.distanceMeters!!, 1e-9)
        assertEquals(112.0, first.durationSeconds!!, 1e-9)
        // The rest lap holds one idle length and no active one.
        val rest = fit.laps[1]
        assertEquals(1, rest.lengths.size)
        assertTrue(rest.activeLengths.isEmpty())
        assertNull(rest.swolf)
        // Pool swims have no records: no splits.
        assertTrue(fit.kmSplits.isEmpty())
    }

    /** A yard pool: the unit is recorded beside the length, which FIT keeps in meters. */
    @Test
    fun yardPoolRecordsItsUnit() {
        val fit = parse("fit_pool_yards_synthetic.zip")
        assertEquals(LengthUnit.Yards, fit.poolUnit)
        assertEquals(22.86, fit.poolLengthMeters!!, 1e-9)
        assertEquals(listOf(91.44, 0.0, 91.44, 0.0, 91.44), fit.laps.map { it.distanceMeters!! })
        // The cache keeps the unit, so a cached swim opens in yards at once.
        val cached = ActivityRuns.decodeCache(ActivityRuns.encodeCache(fit))
        assertEquals(LengthUnit.Yards, cached?.poolUnit)
    }

    /** No unit in the file, or one that no pool has (2 nautical): not known, never guessed. */
    @Test
    fun poolUnitIsNeverGuessed() {
        fun session(vararg fields: Pair<Int, Long>) =
            listOf(FitParser.Message(FitRuns.MESG_SESSION, mapOf(*fields)))
        assertNull(FitLaps.poolUnit(session(44 to 2_286L)))
        assertNull(FitLaps.poolUnit(session(44 to 2_286L, 46 to 2L)))
        assertNull(FitLaps.poolUnit(emptyList()))
        assertNull(parse("fit_run_laps_synthetic.zip").poolUnit)
    }

    @Test
    fun workoutStepsNameTheLaps() {
        val fit = parse("fit_workout_synthetic.zip")
        assertEquals(6, fit.laps.size)
        assertEquals(
            listOf("Warm up", "Run", "Recover", "Run", "Recover", "Cool down"),
            fit.laps.map {
                it.stepName
            },
        )
        assertEquals(listOf(2, 0, 4, 0, 4, 3), fit.laps.map { it.intensity })
        assertEquals(listOf(0, 1, 2, 1, 2, 3), fit.laps.map { it.stepIndex })
        assertEquals(
            listOf(1500.0, 400.0, 200.0, 400.0, 200.0, 1000.0),
            fit.laps.map {
                it.distanceMeters!!
            },
        )
    }

    @Test
    fun parserReadsStringFields() {
        // workout_step.wkt_step_name is a FIT string: decoded, cut at the first NUL.
        val download = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/fit_workout_synthetic.zip"),
        ).readBytes()
        val steps = FitParser(
            setOf(FitLaps.MESG_WORKOUT_STEP),
        ).parse(requireNotNull(FitRuns.fitBytes(download.inputStream())))
        assertEquals(listOf("Warm up", "Run", "Recover", "Cool down"), steps.map { it.string(0) })
        assertNull(steps.first().string(1))
    }

    @Test
    fun climbIgnoresSmallWobbles() {
        assertEquals(10 to 0, FitLaps.climb(listOf(0.0, 0.4, 0.2, 0.6, 10.0)))
        assertEquals(0 to 5, FitLaps.climb(listOf(5.0, 4.5, 0.0)))
        assertEquals(null to null, FitLaps.climb(listOf(1.0)))
    }

    @Test
    fun cacheRoundTripsTheLaps() {
        val fit = parse("fit_pool_synthetic.zip")
        assertEquals(fit, ActivityRuns.decodeCache(ActivityRuns.encodeCache(fit)))
    }

    @Test
    fun lapWindowsComeFromStartAndElapsedTime() {
        // Regression: a watch that writes the session start into every lap's timestamp
        // must not give lap 1 an empty window (start = end, no track, "15:18–15:18") or leave the
        // map on the whole walk.
        val fit = parse("fit_walk_laps_synthetic.zip")
        val start = 1_930_494_840L // 2031-03-05T16:34:00Z
        assertEquals(
            listOf(start, start + 800, start + 1720),
            fit.laps.map { it.startEpochSeconds },
        )
        assertEquals(
            listOf(start + 800, start + 1720, start + 2120),
            fit.laps.map { it.endEpochSeconds },
        )
        // Lap 2 holds a 120 s pause: the window covers its elapsed time, the duration is timer
        // time.
        assertEquals(920.0, fit.laps[1].elapsedSeconds!!, 1e-9)
        assertEquals(800.0, fit.laps[1].durationSeconds!!, 1e-9)
        // One record per second, window inclusive; no records during the pause.
        assertEquals(listOf(801, 802, 401), fit.laps.map { it.lats.size })
    }

    @Test
    fun invalidAltitudeIsDroppedAndMarksTheActivity() {
        val fit = parse("fit_walk_laps_synthetic.zip")
        assertTrue(fit.altitudeUnreliable)
        // Lap 1 and 3 have only valid altitude: the watch's totals stay.
        assertEquals(1, fit.laps[0].ascentMeters)
        assertEquals(10, fit.laps[2].ascentMeters)
        // Lap 2 swung between -100 and -300 m (watch: 900 m up): recomputed from the valid samples.
        assertEquals(0, fit.laps[1].ascentMeters)
        assertEquals(0, fit.laps[1].descentMeters)
        val profile = requireNotNull(fit.elevation)
        assertEquals(10.0, profile.altitudeMeters.min(), 1e-6)
        assertEquals(20.0, profile.altitudeMeters.max(), 0.5)
    }

    @Test
    fun lapEndFallsBackToTimestampThenNextStart() {
        assertEquals(1_100L, FitLaps.lapEnd(1_000L, 99.6, 1_000L, 1_200L))
        assertEquals(1_050L, FitLaps.lapEnd(1_000L, null, 1_050L, 1_200L))
        // A timestamp equal to (or before) the start is not an end: use the next lap's start.
        assertEquals(1_200L, FitLaps.lapEnd(1_000L, null, 1_000L, 1_200L))
        assertNull(FitLaps.lapEnd(1_000L, null, 900L, null))
        assertEquals(900L, FitLaps.lapEnd(null, 10.0, 900L, null))
    }

    @Test
    fun aSmallSpikeDropsItsSamplesButKeepsTheActivityReliable() {
        val samples = (0L..200L).map { t ->
            FitLaps.Sample(t, null, null, null, if (t == 100L) 60.0 else 10.0, null)
        }
        val check = FitLaps.checkAltitude(samples)
        // 50 m within a second is impossible, but under 100 m: only the stretch around it is
        // dropped.
        assertFalse(check.unreliable)
        assertEquals(listOf(69L..131L), check.invalid)
        assertNull(check.samples[100].altitude)
        assertNull(check.samples[69].altitude)
        assertEquals(10.0, check.samples[68].altitude!!, 0.0)
        assertTrue(check.overlaps(120L, 300L))
        assertFalse(check.overlaps(132L, 300L))

        val climbing = samples.map { it.copy(altitude = 10.0 + it.ts / 2.0) }
        val clean = FitLaps.checkAltitude(climbing)
        assertTrue(clean.invalid.isEmpty())
        assertFalse(clean.unreliable)
        assertEquals(climbing, clean.samples)

        val withSentinel = climbing.map { if (it.ts == 50L) it.copy(altitude = -500.0) else it }
        val sentinel = FitLaps.checkAltitude(withSentinel)
        assertTrue(sentinel.unreliable)
        assertEquals(listOf(50L..50L), sentinel.invalid)
        assertNull(sentinel.samples[50].altitude)
    }

    @Test
    fun singleLapHikeAlsoGetsMileSplits() {
        val splits = parse("fit_hike_synthetic.zip").mileSplits
        assertEquals(3, splits.size)
        assertEquals(1609.344, splits[0].distanceMeters!!, 1e-6)
        assertEquals(1609.344, splits[1].distanceMeters!!, 1e-6)
        assertEquals(3380.0 - 2 * 1609.344, splits[2].distanceMeters!!, 1e-6)
        assertEquals(1609.344, splits[0].durationSeconds!!, 1e-6)
    }
}
