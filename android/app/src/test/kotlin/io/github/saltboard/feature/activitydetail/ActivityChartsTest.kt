// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivityStreams
import io.github.saltboard.data.model.HrZoneSource
import io.github.saltboard.data.model.HrZones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Activity charts and the zones card (docs/ux-activity-extras.md 5) from the synthetic run in
 * fit_run_charts_synthetic.zip and made-up streams.
 */
class ActivityChartsTest {
    private val fit: ActivityRuns by lazy {
        val download = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/fit_run_charts_synthetic.zip"),
        )
            .readBytes()
        FitRuns.fromFit(requireNotNull(FitRuns.fitBytes(download.inputStream())))
    }

    private val laps: List<LapWindow>
        get() = fit.laps.map { LapWindow(it.number, it.startEpochSeconds!!, it.endEpochSeconds!!) }

    private fun build(
        typeKey: String = "running",
        units: UnitSystem = UnitSystem.Metric,
        elevationUnreliable: Boolean = false,
        streams: ActivityStreams? = fit.streams,
        zones: HrZones? = fit.hrZones,
    ) = ActivityCharts.build(typeKey, streams, zones, laps, units, elevationUnreliable)

    /** The averages of the whole activity are those of its stats; a lap keeps its own. */
    @Test
    fun theAverageSpeedOfTheActivityIsThatOfItsCharts() {
        val metric = UnitSystem.Metric
        val run = build()!!.withAverageSpeed(2.5, metric)
        val ride = build("road_biking")!!.withAverageSpeed(2.5, metric)
        assertEquals(1000.0 / 2.5 / 60, run.session.charts.first().avg, 1e-9)
        assertEquals(build()!!.forScope(1)!!.charts, run.forScope(1)!!.charts)
        assertEquals(build()!!.session.charts.drop(1), run.session.charts.drop(1))
        assertEquals(build(), build()!!.withAverageSpeed(null, metric))
        assertEquals(9.0, ride.session.charts.first().avg, 1e-9)
    }

    @Test
    fun runGetsPaceHeartRateElevationAndCadenceOverDistance() {
        val session = requireNotNull(build()).session
        assertEquals(ChartXAxis.Distance, session.axis)
        assertEquals(
            listOf(
                ChartMetric.Pace,
                ChartMetric.HeartRate,
                ChartMetric.Elevation,
                ChartMetric.Cadence,
            ),
            session.charts.map { it.metric },
        )
        assertEquals(listOf(true, true, false, false), session.charts.map { it.expanded })
        assertEquals(3.42, session.xMax, 0.02)
        val pace = session.charts.first()
        // 3 m/s = 5:33.3 per km, on an inverted axis with clean ticks around it.
        assertEquals(1000.0 / 3 / 60, pace.avg, 1e-6)
        assertTrue(pace.invertY)
        val ticks = requireNotNull(pace.yTicks)
        assertEquals(3, ticks.size)
        assertTrue(pace.series.y.all { it in ticks.first()..ticks.last() })
        // Cadence on foot is steps per minute: 2 x 85.5.
        assertEquals(171.0, session.charts.last().avg, 1e-6)
        assertTrue(session.hasHeartRate)
        assertFalse(session.hasSpeed)
        assertTrue(session.footCadence)
    }

    @Test
    fun everyOtherLapIsShaded() {
        val session = requireNotNull(build()).session
        assertEquals(1, session.lapBands.size)
        val band = session.lapBands.single()
        assertEquals(1.8, band.start, 0.01)
        assertEquals(3.42, band.endInclusive, 0.02)
    }

    @Test
    fun imperialUnitsConvertTheAxes() {
        val session = requireNotNull(build(units = UnitSystem.Imperial)).session
        assertEquals(3.42 / 1.609344, session.xMax, 0.02)
        val pace = session.charts.first { it.metric == ChartMetric.Pace }
        assertEquals(1609.344 / 3 / 60, pace.avg, 1e-6)
        val elevation = session.charts.first { it.metric == ChartMetric.Elevation }
        assertEquals(110.0 / 0.3048, elevation.max, 2.0)
    }

    @Test
    fun unreliableElevationHidesTheElevationChart() {
        val session = requireNotNull(build(elevationUnreliable = true)).session
        assertTrue(session.charts.none { it.metric == ChartMetric.Elevation })
        assertTrue(session.elevationHidden)
    }

    @Test
    fun lapScopeStartsAtZeroAndCountsItsOwnZones() {
        val charts = requireNotNull(build())
        val lap2 = requireNotNull(charts.forScope(2))
        assertEquals(1.62, lap2.xMax, 0.03)
        assertTrue(lap2.lapBands.isEmpty())
        val zones = requireNotNull(lap2.zones)
        assertFalse(zones.fromWatchTotals)
        // Lap 2 (660-1200 s): 240 s in zone 3, 180 s in zone 4, about 120 s in zone 5.
        assertEquals(listOf(0.0, 0.0), zones.rows.take(2).map { it.seconds })
        assertEquals(240.0, zones.rows[2].seconds, 6.0)
        assertEquals(180.0, zones.rows[3].seconds, 6.0)
        assertEquals(120.0, zones.rows[4].seconds, 6.0)
        assertNull(charts.forScope(99))
    }

    @Test
    fun sessionZonesAreTheWatchTotals() {
        val zones = requireNotNull(requireNotNull(build()).session.zones)
        assertTrue(zones.fromWatchTotals)
        assertEquals(HrZoneSource.Watch, zones.source)
        assertEquals(listOf(1, 2, 3, 4, 5), zones.rows.map { it.zone })
        assertEquals(listOf(100, 120, 140, 160, 175), zones.rows.map { it.lowBpm })
        assertEquals(listOf(119, 139, 159, 174, 190), zones.rows.map { it.highBpm })
        assertEquals(1.0, zones.rows.sumOf { it.fraction }, 1e-9)
        assertEquals(1140.0, zones.rows.sumOf { it.seconds }, 0.0)
    }

    @Test
    fun hikeOpensElevationAndRideShowsSpeedInRpm() {
        val hike = requireNotNull(build(typeKey = "hiking")).session
        assertEquals(ChartMetric.Elevation, hike.charts.first().metric)
        assertTrue(hike.charts.first().expanded)
        val ride = requireNotNull(build(typeKey = "road_biking")).session
        assertEquals(ChartMetric.Speed, ride.charts.first().metric)
        assertTrue(ride.hasSpeed)
        assertFalse(ride.footCadence)
        assertEquals(85.5, ride.charts.first { it.metric == ChartMetric.Cadence }.avg, 1e-6)
        val treadmill = requireNotNull(build(typeKey = "treadmill_running")).session
        assertTrue(treadmill.charts.none { it.metric == ChartMetric.Elevation })
    }

    @Test
    fun waterSportsGetOnlyTheZones() {
        val session = requireNotNull(build(typeKey = "wakesurfing")).session
        assertTrue(session.charts.isEmpty())
        assertNotNull(session.zones)
        // No zones and no charts: nothing at all.
        assertNull(build(typeKey = "wakesurfing", zones = null))
        // Zones from the watch's totals need no records.
        assertNotNull(build(typeKey = "wakesurfing", streams = null))
    }

    @Test
    fun noDistanceFallsBackToATimeAxisWithPauseGaps() {
        val streams = requireNotNull(fit.streams).let { s ->
            s.copy(distanceMeters = s.distanceMeters.map { null })
        }
        val session = requireNotNull(build(typeKey = "indoor_cycling", streams = streams)).session
        assertEquals(ChartXAxis.Time, session.axis)
        assertEquals(20.0, session.xMax, 0.1)
        val hr = session.charts.first { it.metric == ChartMetric.HeartRate }
        // The paused minute (10:00-11:00) is a break in the line.
        val x = hr.series.x
        val gap = requireNotNull(hr.gapThreshold)
        assertTrue(x.zipWithNext().any { (a, b) -> b - a > gap })
    }

    @Test
    fun paceTicksAreCleanSteps() {
        assertEquals(listOf(4.5, 5.5, 6.5), ActivityCharts.paceTicks(4.5, 6.2))
        assertEquals(
            listOf(5.0, 5.0 + 5 / 60.0, 5.0 + 10 / 60.0),
            ActivityCharts.paceTicks(5.0, 5.1),
        )
        val wide = ActivityCharts.paceTicks(6.0, 20.0)
        assertTrue(wide.first() <= 6.0 && wide.last() >= 20.0)
    }

    @Test
    fun paceAxisIgnoresStandingAndClampsOutliers() {
        val xs = (0 until 100).map { it / 10.0 }
        val ys = List(98) { 5.0 } + listOf(4.0, 30.0)
        val chart = requireNotNull(ActivityCharts.chartOf(ChartMetric.Pace, xs, ys, true, 1.0))
        val ticks = requireNotNull(chart.yTicks)
        assertTrue(ticks.last() < 30.0)
        assertEquals(ticks.last(), chart.series.y.last(), 0.0)
        assertNull(ActivityCharts.chartOf(ChartMetric.HeartRate, xs, List(100) { null }, true, 1.0))
    }

    @Test
    fun fitSeriesStandInForMissingDetails() {
        val hr = requireNotNull(fitHeartRateSeries(fit.streams))
        assertEquals(20.0, hr.x.last(), 0.1)
        val speed = requireNotNull(fitSpeedSeries(fit.streams, UnitSystem.Metric))
        assertEquals(10.8, speed.y.first(), 1e-6)
        assertNull(fitHeartRateSeries(null))
    }

    @Test
    fun xLabelsCarryTheUnitOnTheLast() {
        val labels = xAxisLabels(3.42, "km")
        assertEquals("0", labels.first().text)
        assertTrue(labels.last().text.endsWith(" km"))
        assertTrue(labels.all { it.x <= 3.42 })
        assertTrue(xAxisLabels(0.0, "km").isEmpty())
    }
}
