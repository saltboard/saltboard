// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.data.error.GarminException

/**
 * Where the activity's details (GPS track and metric series) stand. They are the largest download
 * of the screen and load on their own, after or alongside the summary.
 */
sealed interface DetailsState {
    /** The first request is in flight and nothing is cached: placeholders. */
    data object Loading : DetailsState

    /**
     * Loaded (possibly empty: no GPS, no series, or none on Garmin at all); also a refresh that
     * keeps the shown details.
     */
    data object Loaded : DetailsState

    /**
     * The request failed and no details are shown ([error]); Retry or coming back tries again.
     * [retrying] = a new attempt is running (the notice stays, its Retry is disabled).
     */
    data class Failed(val error: GarminException, val retrying: Boolean = false) : DetailsState
}

/**
 * The hint card in place of the map and charts after the details failed: [reason] picks the
 * sentence; [withMap] and [withCharts] say what is still missing (the summary promises it and
 * neither the details nor the FIT file brought it), so the card names only that; [retrying]
 * disables Retry while a new attempt runs.
 */
data class DetailsNotice(
    val reason: FitReason,
    val withMap: Boolean,
    val withCharts: Boolean = true,
    val retrying: Boolean = false,
) {
    /** Title of the hint card ("Map and charts didn't load", "Map didn't load", …). */
    @get:StringRes
    val titleRes: Int get() = when {
        !withCharts -> R.string.act_details_title_map
        withMap -> R.string.act_details_title
        else -> R.string.act_details_title_charts
    }

    /** The reason sentence (body of the card). */
    @get:StringRes
    val bodyRes: Int get() = when (reason) {
        FitReason.Offline -> when {
            !withCharts -> R.string.act_details_offline_map
            withMap -> R.string.act_details_offline
            else -> R.string.act_details_offline_charts
        }

        FitReason.RateLimited -> R.string.error_rate_limited

        else -> when {
            !withCharts -> R.string.act_details_failed_map
            withMap -> R.string.act_details_failed
            else -> R.string.act_details_failed_charts
        }
    }

    companion object {
        /**
         * The notice for [state], or null when there is nothing to say: loading, loaded, a lost
         * login (the app shows Login), the FIT file is still loading ([fitPending]: its positions
         * and series may stand in, and the map keeps its place meanwhile), or nothing the summary
         * promises ([ActivityDetailUi.expectsTrack], [ActivityDetailUi.expectsHeartRate],
         * [ActivityDetailUi.expectsSpeed]) is missing from the screen, because the FIT file drew it
         * (#226).
         */
        fun of(
            state: DetailsState,
            ui: ActivityDetailUi,
            fitPending: Boolean = false,
        ): DetailsNotice? {
            val failed = state as? DetailsState.Failed ?: return null
            if (failed.error.requiresLogin || fitPending) return null
            val missing = MissingDetails.of(ui)
            if (!missing.map && !missing.charts) return null
            val reason = when (failed.error) {
                is GarminException.Network -> FitReason.Offline
                is GarminException.RateLimited -> FitReason.RateLimited
                else -> FitReason.Failed
            }
            return DetailsNotice(
                reason,
                withMap = missing.map,
                withCharts = missing.charts,
                retrying = failed.retrying,
            )
        }
    }
}

/**
 * What the summary promises and the screen does not show: the [map] (a start position without a
 * track from the details or the FIT file) and the [charts] (a promised heart-rate or speed chart
 * with neither a details series nor a FIT chart of that metric).
 */
internal data class MissingDetails(val map: Boolean, val charts: Boolean) {
    companion object {
        fun of(ui: ActivityDetailUi): MissingDetails {
            val fitCharts = ui.charts?.session
            val heartRate = ui.expectsHeartRate && ui.heartRate == null &&
                fitCharts?.hasHeartRate != true
            val speed = ui.expectsSpeed && ui.speed == null && fitCharts?.hasSpeed != true
            return MissingDetails(
                map = ui.expectsTrack && !ui.hasTrack,
                charts = heartRate || speed,
            )
        }
    }
}
