// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.GeoPoint
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The details notice names only what is still missing after the details failed (#226): the FIT
 * file's positions and series stand in for the map and the charts, so a card that says "Map and
 * charts didn't load" next to a FIT map and FIT charts is never shown.
 */
class DetailsNoticeTest {
    private val offline = DetailsState.Failed(GarminException.Network(IOException("offline")))

    /** A ride with a start position, an average heart rate and speed, and nothing drawn yet. */
    private val promised = buildActivityDetailUi(
        Activity(
            activityId = 7L,
            activityName = "Ride",
            activityTypeDTO = ActivityType(typeKey = "cycling"),
            summaryDTO = ActivitySummary(
                startTimeLocal = "2026-12-05T08:00:00.0",
                duration = 1800.0,
                startLatitude = -33.05,
                startLongitude = 68.25,
                averageHR = 120.0,
                averageSpeed = 6.0,
            ),
        ),
        details = null,
        sessions = null,
    )

    private val track = listOf(
        GeoPoint(lat = -33.05, lon = 68.25),
        GeoPoint(lat = -33.06, lon = 68.26),
    )
    private val series = ChartSeries(listOf(0.0, 1.0), listOf(120.0, 130.0))

    private fun fitCharts(vararg metrics: ChartMetric) = ScopedCharts(
        session = ActivityChartsUi(
            axis = ChartXAxis.Distance,
            xMax = 1.0,
            charts = metrics.map {
                ActivityChart(it, series, 1.0, 2.0, 3.0, expanded = true, yTicks = TICKS)
            },
        ),
        byScope = emptyMap(),
    )

    @Test
    fun theSummaryPromisesAllOfItAndNothingIsShown() {
        assertEquals(
            DetailsNotice(FitReason.Offline, withMap = true, withCharts = true),
            DetailsNotice.of(offline, promised),
        )
    }

    @Test
    fun theFitFileDrewTheMapAndTheChartsSoThereIsNoCard() {
        // The regression of #226: everything the summary promises comes from the FIT file.
        val ui = promised.copy(track = track, heartRate = series, speed = series)
        assertNull(DetailsNotice.of(offline, ui))
    }

    @Test
    fun fitChartsOfTheSameMetricCoverThePromisedCharts() {
        val ui = promised.copy(
            track = track,
            charts = fitCharts(ChartMetric.HeartRate, ChartMetric.Speed),
        )
        assertNull(DetailsNotice.of(offline, ui))
    }

    @Test
    fun aFitTrackWithoutChartsNamesOnlyTheCharts() {
        val notice = DetailsNotice.of(offline, promised.copy(track = track))!!
        assertEquals(DetailsNotice(FitReason.Offline, withMap = false, withCharts = true), notice)
        assertEquals(R.string.act_details_title_charts, notice.titleRes)
        assertEquals(R.string.act_details_offline_charts, notice.bodyRes)
    }

    @Test
    fun fitChartsWithoutATrackNameOnlyTheMap() {
        val ui = promised.copy(heartRate = series, speed = series)
        val notice = DetailsNotice.of(offline, ui)!!
        assertEquals(DetailsNotice(FitReason.Offline, withMap = true, withCharts = false), notice)
        assertEquals(R.string.act_details_title_map, notice.titleRes)
        assertEquals(R.string.act_details_offline_map, notice.bodyRes)
        val failed = DetailsState.Failed(GarminException.Http(500, "activity/7/details"))
        assertEquals(R.string.act_details_failed_map, DetailsNotice.of(failed, ui)!!.bodyRes)
    }

    @Test
    fun oneChartStillMissingKeepsTheChartsInTheCard() {
        val ui = promised.copy(track = track, charts = fitCharts(ChartMetric.HeartRate))
        assertEquals(
            DetailsNotice(FitReason.Offline, withMap = false, withCharts = true),
            DetailsNotice.of(offline, ui),
        )
    }

    @Test
    fun theCardWaitsWhileTheFitFileThatMayStandInLoads() {
        assertNull(DetailsNotice.of(offline, promised, fitPending = true))
        // The map keeps its place meanwhile instead of showing the failure.
        val layout =
            DetailsLayout.of(promised, pending = false, failed = false, trackPending = true)
        assertEquals(true, layout.mapPending)
        assertEquals(false, layout.mapFailed)
    }

    @Test
    fun aRateLimitKeepsItsOwnSentence() {
        val limited = DetailsState.Failed(GarminException.RateLimited(null))
        assertEquals(
            R.string.error_rate_limited,
            DetailsNotice.of(limited, promised.copy(track = track))!!.bodyRes,
        )
    }

    private companion object {
        val TICKS = listOf(1.0, 3.0)
    }
}
