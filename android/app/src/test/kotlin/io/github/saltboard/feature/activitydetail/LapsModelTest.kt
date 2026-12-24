// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.data.model.ActivityLap
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lap segmentation per sport (docs/ux-activity-extras.md 2): stub rule, column choice, pool rests, workout steps
 * and the diverging chart. Uses the synthetic FIT files of fixtures/fit/make_synthetic_fit.py.
 */
class LapsModelTest {
    private companion object {
        const val ROWING = "fit_rowing_laps_synthetic.zip"
    }

    private fun fit(name: String): ActivityRuns {
        val download = requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing $name"
        }.readBytes()
        return FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(download.inputStream())))
    }

    private fun lap(n: Int, meters: Double?, seconds: Double, power: Int? = null) =
        ActivityLap(number = n, distanceMeters = meters, timerSeconds = seconds, avgPower = power)

    @Test
    fun runAutoLapsWithStubAndFastest() {
        val model = buildLapsModel("running", fit("fit_run_laps_synthetic.zip"))!!
        assertEquals(LapCardKind.Laps, model.kind)
        assertEquals(LapColumns.UniformPace, model.columns)
        assertEquals(LapAxis.Pace, model.axis)
        assertEquals(1000.0, model.autoLapMeters!!, 1e-9)
        assertEquals((1..9).toList(), model.segments.map { it.number })
        // Lap 9 (40 m) is a stub: its own row, never the fastest.
        assertEquals(
            listOf(false, false, false, false, false, false, false, false, true),
            model.segments.map {
                it.isStub
            },
        )
        assertEquals(8, model.fastest?.number)
        // 8,040 m in 3,940 s = 490.05 s/km on average; lap 8 at 7:41 is 29 s faster.
        assertEquals(490.05, model.averageValue!!, 0.01)
        assertEquals(-29.05, model.segments[7].vsAverage!!, 0.01)
        assertFalse(model.computed)
    }

    @Test
    fun chartSpanComesFromFullLapsOnly() {
        val model = buildLapsModel("running", fit("fit_run_laps_synthetic.zip"))!!
        val chart = lapChart(model)!!
        // Largest full-lap difference is lap 6 (8:44, +34 s): rounded up to 45 s/km. The stub does not count.
        assertEquals(45.0, chart.span, 1e-9)
        assertEquals(29.05, chart.bars[7].delta!!, 0.01) // up = faster
        assertTrue(chart.bars[5].delta!! < 0)
        assertEquals(40.0, chart.bars[8].weight, 1e-6) // narrow bar for the stub
    }

    /** Only what does not set the span can leave it: the short ninth lap, much faster, does. */
    @Test
    fun aStubCanLeaveTheAxis() {
        val laps = List(4) { lap(it + 1, 1_000.0, 300.0 + 4 * it) } + lap(5, 60.0, 9.0)
        val chart = lapChart(buildLapsModel("running", ActivityRuns(laps = laps))!!)!!
        assertEquals(
            listOf(false, false, false, false, true),
            chart.bars.map(chart::leavesAxis),
        )
        assertTrue(chart.bars.last().isStub)
    }

    /** Laps that read the same have no fastest one; one that reads faster has the star. */
    @Test
    fun equalLapsHaveNoFastest() {
        fun fastest(type: String, vararg seconds: Double) = buildLapsModel(
            type,
            ActivityRuns(laps = seconds.mapIndexed { i, s -> lap(i + 1, 1_000.0, s) }),
        )!!.fastest?.number
        assertNull(fastest("open_water_swimming", 800.0, 800.4, 799.8))
        assertNull(fastest("road_biking", 150.0, 150.1))
        assertEquals(3, fastest("open_water_swimming", 800.0, 800.4, 780.0))
        assertEquals(2, fastest("road_biking", 150.0, 140.0))
    }

    @Test
    fun singleLapHikeShowsComputedSplits() {
        val model = buildLapsModel("hiking", fit("fit_hike_synthetic.zip"))!!
        assertEquals(LapCardKind.Splits, model.kind)
        assertEquals(LapColumns.WalkHike, model.columns)
        assertTrue(model.computed)
        assertEquals(4, model.segments.size)
        assertEquals(listOf(50, 50, 0, 0), model.segments.map { it.ascent })
        assertTrue(model.segments[3].isStub) // 380 m < half of 1 km
        assertTrue(model.elevation != null) // shaded profile behind the bars
    }

    @Test
    fun poolIntervalsWithRestRows() {
        val model = buildLapsModel("lap_swimming", fit("fit_pool_synthetic.zip"))!!
        assertEquals(LapCardKind.Intervals, model.kind)
        assertEquals(LapColumns.Pool, model.columns)
        assertEquals(LapAxis.PacePer100m, model.axis)
        assertEquals(
            listOf(
                SegmentRole.Work,
                SegmentRole.Rest,
                SegmentRole.Work,
                SegmentRole.Rest,
                SegmentRole.Work,
            ),
            model.segments.map {
                it.role
            },
        )
        assertEquals(listOf(1, null, 2, null, 3), model.segments.map { it.number })
        assertEquals(100.0, model.repeatMeters!!, 1e-9)
        assertEquals(4, model.segments[0].lengths.size)
        assertEquals(38, model.segments[0].swolf)
        assertEquals(3, model.fastest?.number) // 109 s
        val chart = lapChart(model)!!
        assertTrue(chart.bars[1].restTick)
        assertEquals(0.0, chart.bars[1].weight, 0.0)
        assertEquals(2.0, chart.span, 1e-9) // within 2 s/100 m of the average
    }

    @Test
    fun workoutStepsBecomeIntervals() {
        val model = buildLapsModel("running", fit("fit_workout_synthetic.zip"))!!
        assertEquals(LapCardKind.Intervals, model.kind)
        assertEquals(LapColumns.Workout, model.columns)
        assertEquals(
            listOf(
                SegmentRole.WarmUp,
                SegmentRole.Work,
                SegmentRole.Recovery,
                SegmentRole.Work,
                SegmentRole.Recovery,
                SegmentRole.CoolDown,
            ),
            model.segments.map { it.role },
        )
        assertEquals(listOf(null, 1, null, 2, null, null), model.segments.map { it.number })
        assertEquals(listOf(null, 1, null, 2, null, null), model.segments.map { it.stepOrdinal })
        assertEquals("Run", model.segments[1].stepName)
        assertEquals(400.0, model.repeatMeters!!, 1e-9)
        assertEquals(4, model.fastest?.number?.let { model.segment(it)?.index?.plus(1) }) // 400 m in 115 s
    }

    @Test
    fun cyclingWithMixedLapsAndPower() {
        val fit =
            ActivityRuns(
                laps = listOf(
                    lap(1, 4200.0, 612.0),
                    lap(2, 12000.0, 1510.0, 162),
                    lap(3, 8500.0, 1180.0, 141),
                ),
            )
        val model = buildLapsModel("road_biking", fit)!!
        assertEquals(LapColumns.Cycling, model.columns)
        assertEquals(LapAxis.Speed, model.axis)
        assertTrue(model.hasPower)
        assertNull(model.autoLapMeters)
        assertEquals(2, model.fastest?.number)
        assertEquals(1.0, lapChart(model)!!.span % 1.0 + 1.0, 1e-9) // whole km/h steps
    }

    @Test
    fun manualRunLapsOfMixedDistance() {
        val fit =
            ActivityRuns(
                laps = listOf(lap(1, 1200.0, 360.0), lap(2, 800.0, 230.0), lap(3, 3000.0, 950.0)),
            )
        assertEquals(LapColumns.MixedPace, buildLapsModel("running", fit)!!.columns)
    }

    @Test
    fun noCardWhenTheSportHasNoLaps() {
        // Wakesurf runs have their own card.
        val runs =
            ActivityRuns(
                runs = listOf(ActivityRun(1), ActivityRun(2)),
                laps = listOf(lap(1, 100.0, 60.0), lap(2, 100.0, 60.0)),
            )
        assertNull(buildLapsModel("wakesurfing", runs))
        // One lap on a ride: no per-5-km splits.
        assertNull(buildLapsModel("cycling", ActivityRuns(laps = listOf(lap(1, 20000.0, 3600.0)))))
        // Strength without a workout.
        assertNull(
            buildLapsModel(
                "strength_training",
                ActivityRuns(laps = listOf(lap(1, null, 60.0), lap(2, null, 60.0))),
            ),
        )
        assertNull(buildLapsModel("running", null))
    }

    @Test
    fun uniformNeedsThreeLaps() {
        val two = listOf(lap(1, 1000.0, 300.0), lap(2, 1000.0, 300.0))
        assertNull(
            uniformLapDistance(buildLapsModel("running", ActivityRuns(laps = two))!!.segments),
        )
    }

    @Test
    fun sportFamilies() {
        assertEquals(LapSport.Treadmill, LapSport.of("treadmill_running"))
        assertEquals(LapSport.Run, LapSport.of("trail_running"))
        assertEquals(LapSport.WalkHike, LapSport.of("hiking"))
        assertEquals(LapSport.PoolSwim, LapSport.of("lap_swimming"))
        assertEquals(LapSport.OpenWater, LapSport.of("open_water_swimming"))
        assertEquals(LapSport.Cycling, LapSport.of("virtual_ride"))
        assertEquals(LapSport.Rowing, LapSport.of("indoor_rowing"))
        assertEquals(LapSport.Rowing, LapSport.of("rowing_v2"))
        assertEquals(LapSport.Other, LapSport.of("strength_training"))
    }

    /** Rowing laps are read by their split per 500 m, in meters in both unit systems (#260). */
    @Test
    fun rowingLapsUseTheSplitPer500m() {
        UnitSystem.entries.forEach { units ->
            val model = buildLapsModel("indoor_rowing", fit(ROWING), units)!!
            assertEquals(LapSport.Rowing, model.sport)
            assertEquals(LapCardKind.Laps, model.kind)
            assertEquals(LapColumns.UniformPace, model.columns)
            assertEquals(LapAxis.PacePer500m, model.axis)
            assertEquals(500.0, model.autoLapMeters!!, 1e-9)
            assertEquals(4, model.fastest?.number) // 1:59 /500 m
            // 2,300 m in 565 s: 122.83 s per 500 m on average; lap 4 is 3.83 s faster.
            assertEquals(122.83, model.averageValue!!, 0.01)
            assertEquals(-3.83, model.segments[3].vsAverage!!, 0.01)
            assertEquals(128.0, LapAxis.PacePer500m.of(model.segments[0].speed, units)!!, 1e-6)
            assertEquals(UnitSystem.Metric, model.lengthUnits)

            val stats = lapStats(model.segments[0], model, water = false)
            assertEquals(
                StatItem(R.string.act_stat_distance, StatValue("500", "m")),
                stats[0],
            )
            assertEquals(
                StatItem(
                    R.string.act_stat_avg_split,
                    StatValue("2:08", "/500 m", per = PaceLength.Rowing500m),
                ),
                stats.first { it.label == R.string.act_stat_avg_split },
            )
        }
        // The chart's span rounds the largest difference (lap 1, 5.17 s) up to 5 s steps.
        val chart = lapChart(buildLapsModel("indoor_rowing", fit(ROWING))!!)
        assertEquals(10.0, chart!!.span, 1e-9)
    }

    @Test
    fun firstLapOfAWalkHasItsOwnWindowAndTrack() {
        // Regression: lap 1 started at the session start and got an empty window ("No GPS for this
        // run").
        val model = buildLapsModel("walking", fit("fit_walk_laps_synthetic.zip"))!!
        val ui = buildLapsUi(
            model,
            ScopeSeriesSource(null, null),
            water = false,
            withSpeed = false,
            utcOffsetSeconds = 0L,
        )!!
        val first = ui.scopes.first()
        assertTrue(first.hasGps)
        // The fixture's session starts at 16:34 UTC (fixtures/fit/make_synthetic_fit.py prints it).
        assertEquals(LocalTime.of(16, 34), first.startLocal)
        assertEquals(LocalTime.of(16, 47, 20), first.endLocal)
        assertEquals(801, ui.mapRuns.first().points.size)
        // Lap 2's elevation ignores the invalid altitude (the watch summed 900 m).
        assertEquals(0, model.segments[1].ascent)
    }

    @Test
    fun withoutDetailsALapsHeartRateComesFromTheFitStreams() {
        // Garmin has no details (#225): the lap's heart-rate window is cut from the FIT streams.
        val runs = fit("fit_walk_laps_synthetic.zip")
        val model = buildLapsModel("walking", runs)!!
        val ui = buildLapsUi(
            model,
            ScopeSeriesSource(null, runs),
            water = false,
            withSpeed = false,
            utcOffsetSeconds = 0L,
        )!!
        val hr = requireNotNull(ui.scopes.first().heartRate)
        // The fixture records 100 bpm throughout; lap 1 is its first 800 s. Each stream point sits at
        // the middle of its bucket (5 s for this 2,120 s walk), so the first is 2 s into the lap.
        assertTrue(hr.y.size >= 2)
        assertTrue(hr.y.all { it == 100.0 })
        assertEquals(2 / 60.0, hr.x.first(), 1e-9)
        assertTrue(hr.x.last() <= 800 / 60.0 + 1e-9)
    }

    @Test
    fun imperialHikeShowsMileSplits() {
        val model = buildLapsModel("hiking", fit("fit_hike_synthetic.zip"), UnitSystem.Imperial)!!
        assertEquals(LapCardKind.Splits, model.kind)
        assertEquals(UnitSystem.Imperial, model.units)
        // 3,380 m: two whole miles and 161 m.
        assertEquals(3, model.segments.size)
        assertEquals(1609.344, model.autoLapMeters!!, 1e-9)
        assertTrue(model.segments[2].isStub)
        // 1 m/s on average = 1,609 s per mile.
        assertEquals(1609.344, model.averageValue!!, 0.01)
    }

    @Test
    fun imperialRideAxisAndLapStatsAreInMiles() {
        val saved = java.util.Locale.getDefault()
        java.util.Locale.setDefault(java.util.Locale.US)
        try {
            val laps =
                listOf(lap(1, 8046.72, 1200.0), lap(2, 8046.72, 1000.0), lap(3, 8046.72, 1100.0))
            val model = buildLapsModel("cycling", ActivityRuns(laps = laps), UnitSystem.Imperial)!!
            assertEquals(LapAxis.Speed, model.axis)
            // 24,140 m in 3,300 s = 7.315 m/s = 16.36 mph.
            assertEquals(16.36, model.averageValue!!, 0.01)
            val stats = lapStats(model.segments[0], model, water = false)
            assertEquals(StatValue("5.00", "mi"), stats[0].value)
            assertEquals(StatValue("15.0", "mph"), stats[2].value)
        } finally {
            java.util.Locale.setDefault(saved)
        }
    }
}
