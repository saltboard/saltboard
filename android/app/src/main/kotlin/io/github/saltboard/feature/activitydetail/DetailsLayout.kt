// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.HotSeason
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.art.Comparison
import io.github.saltboard.core.ui.art.ComparisonUnit
import io.github.saltboard.core.ui.art.SceneClassifier
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.map.TrackRun
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.GarminProductNames
import io.github.saltboard.data.fit.GarminProducts
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.parseGarminLocalDateTime
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import kotlin.math.roundToLong

/**
 * Where the details (track and series) hold a place on screen, from what the summary promises
 * ([ActivityDetailUi.expectsTrack] and the charts) and where the details stand. Pure, so the screen
 * only draws it.
 *
 * @property mapPending the map header keeps its 40 % with a placeholder while the details load,
 *   or while the FIT file that can bring the track instead loads.
 * @property mapFailed the map header keeps its place with a failure icon; the details notice says
 *   why.
 * @property chartsPending the details are loading: the promised charts show placeholders
 *   ([pendingCharts]).
 */
data class DetailsLayout(
    val hasTrack: Boolean,
    val mapPending: Boolean,
    val mapFailed: Boolean,
    val chartsPending: Boolean,
) {
    /** The 40 % map header shows: the track, or its placeholder. */
    val hasHeader: Boolean get() = hasTrack || mapPending || mapFailed

    companion object {
        /**
         * The layout for [ui] while the details are [pending] (loading, nothing shown yet) or
         * [failed] (a details notice is shown). [trackPending] = the FIT file, whose positions
         * stand in for a track the details lack, is still loading: the map keeps its place
         * instead of leaving and coming back.
         */
        fun of(
            ui: ActivityDetailUi,
            pending: Boolean,
            failed: Boolean,
            trackPending: Boolean = false,
        ): DetailsLayout {
            val placeForMap = !ui.hasTrack && ui.expectsTrack
            return DetailsLayout(
                hasTrack = ui.hasTrack,
                mapPending = placeForMap && (pending || (trackPending && !failed)),
                mapFailed = placeForMap && failed,
                chartsPending = pending,
            )
        }
    }
}

/**
 * The placeholder of one details chart; [note] = the real card has a note line under its title
 * ([heartRateCardHasNote], [speedCardHasNote]), so the placeholder draws one too.
 */
data class ChartSlot(val note: Boolean)

/** The details charts that show placeholders in one scope; null = none for that chart. */
data class PendingCharts(val heartRate: ChartSlot?, val speed: ChartSlot?)

/**
 * The heart-rate card has a note line under its title: the water-sport caveat ([waterHrCaveat])
 * or the legend of shaded runs ([runBands]).
 */
fun heartRateCardHasNote(waterHrCaveat: Boolean, runBands: Boolean): Boolean =
    waterHrCaveat || runBands

/** The speed card has a note line under its title: the legend of shaded runs ([runBands]). */
fun speedCardHasNote(runBands: Boolean): Boolean = runBands

/**
 * The chart placeholders of one scope while the details load: a chart the summary promises
 * ([ActivityDetailUi.expectsHeartRate], [ActivityDetailUi.expectsSpeed]) that is not covered yet
 * ([heartRateCovered], [speedCovered]: shown, or replaced by a FIT chart). [runBands] = the scope
 * shades runs, which adds the legend line.
 */
fun DetailsLayout.pendingCharts(
    ui: ActivityDetailUi,
    heartRateCovered: Boolean,
    speedCovered: Boolean,
    runBands: Boolean,
): PendingCharts {
    if (!chartsPending) return PendingCharts(null, null)
    val heartRate = ui.expectsHeartRate && !heartRateCovered
    val speed = ui.expectsSpeed && !speedCovered
    return PendingCharts(
        heartRate = if (heartRate) {
            ChartSlot(heartRateCardHasNote(ui.waterHrCaveat, runBands))
        } else {
            null
        },
        speed = if (speed) ChartSlot(speedCardHasNote(runBands)) else null,
    )
}
