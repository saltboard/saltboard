// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivityStreams
import io.github.saltboard.data.model.MetricDescriptor
import io.github.saltboard.data.model.MetricRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Run and lap scope charts and the run bands when Garmin has no activity details (#225): they
 * come from the FIT streams, on the same time base as the FIT-based session charts.
 */
class ScopeSeriesSourceTest {
    private val start = 1_930_228_277L

    private val streams = ActivityStreams(
        startEpochSeconds = start,
        stepSeconds = 30,
        seconds = listOf(0, 30, 60, 90, 120, 150, 180),
        speedMps = listOf(1.0, 2.0, 3.0, null, 5.0, 6.0, 7.0),
        heartRate = listOf(80, 90, 0, 110, 120, 130, 140),
    )

    private val run = ActivityRun(
        number = 1,
        startEpochSeconds = start + 30,
        endEpochSeconds = start + 120,
    )

    @Test
    fun withoutDetailsTheRunChartsAndBandsComeFromTheFitStreams() {
        val runs = ActivityRuns(listOf(run), streams = streams)
        val ui = requireNotNull(buildRunsUi(runs, 180.0, details = null))
        val scope = requireNotNull(ui.scope(1))
        // Inside [start + 30, start + 120], x in minutes from the run start; HR 0 is no reading.
        assertEquals(listOf(0.0, 1.0, 1.5), scope.heartRate!!.x)
        assertEquals(listOf(90.0, 110.0, 120.0), scope.heartRate!!.y)
        assertEquals(listOf(0.0, 0.5, 1.5), scope.speed!!.x)
        assertEquals(7.2, scope.speed!!.y.first(), 1e-9)
        // Bands in minutes since the streams' start, like fitHeartRateSeries.
        assertEquals(listOf(0.5..2.0), ui.chartBands)
    }

    @Test
    fun detailsWithTheirOwnRowsStillWin() {
        val details = ActivityDetails(
            metricDescriptors = listOf(
                MetricDescriptor(key = ActivityDetails.KEY_TIMESTAMP, metricsIndex = 0),
                MetricDescriptor(key = ActivityDetails.KEY_HEART_RATE, metricsIndex = 1),
            ),
            activityDetailMetrics = listOf(start + 30, start + 90).map { t ->
                MetricRow(listOf(t * 1000.0, 150.0))
            },
        )
        val source = ScopeSeriesSource(details, ActivityRuns(listOf(run), streams = streams))
        val hr = source.window(
            ActivityDetails.KEY_HEART_RATE,
            (start + 30) * 1000,
            (start + 120) * 1000,
            1.0,
            true,
        )
        assertEquals(listOf(150.0, 150.0), hr!!.y)
        // The details have no speed series: the FIT streams fill in for it alone.
        val speed = source.window(
            ActivityDetails.KEY_SPEED,
            (start + 30) * 1000,
            (start + 120) * 1000,
            1.0,
            false,
        )
        assertEquals(listOf(2.0, 3.0, 5.0), speed!!.y)
    }

    @Test
    fun theLapChartsComeFromTheFitStreams() {
        assertEquals(
            ChartSeries(listOf(0.0, 1.0, 1.5), listOf(90.0, 110.0, 120.0)),
            fitWindowSeries(
                streams,
                ActivityDetails.KEY_HEART_RATE,
                (start + 30) * 1000..(start + 120) * 1000,
                1.0,
                true,
            ),
        )
        // Only heart rate and speed have a FIT stand-in.
        assertNull(
            fitWindowSeries(
                streams,
                ActivityDetails.KEY_POWER,
                start * 1000..(start + 180) * 1000,
                1.0,
                false,
            ),
        )
    }

    @Test
    fun neitherDetailsNorStreamsMeansNoChartAndNoBands() {
        val bare = ActivityRuns(listOf(run))
        assertNull(requireNotNull(buildRunsUi(bare, 180.0)).scope(1)!!.heartRate)
        assertTrue(runChartBands(bare, null).isEmpty())
        assertNull(
            ScopeSeriesSource(null, null).window(
                ActivityDetails.KEY_HEART_RATE,
                start * 1000,
                (start + 180) * 1000,
                1.0,
                true,
            ),
        )
    }
}
