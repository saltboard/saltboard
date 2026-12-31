// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.data.error.GarminException

/**
 * Where the activity's FIT file stands. Runs (waves), laps/splits and the recording watch model
 * come only from that file, so the screen must say why they are missing instead of silently leaving
 * them out.
 */
sealed interface FitExtrasState {
    /**
     * Not asked yet, or the download is running. Nothing is shown; the sections appear when it is
     * read.
     */
    data object Loading : FitExtrasState

    /** Read: runs, laps and the device come from it (any of them may legitimately be empty). */
    data object Loaded : FitExtrasState

    /**
     * Garmin has no original file for this activity (entered by hand, imported, 404/204). Final.
     */
    data object NoFile : FitExtrasState

    /** Not a FIT file the app can read. Final: downloading again gives the same bytes. */
    data object Unreadable : FitExtrasState

    /**
     * The download failed ([error]: offline, rate limited, server error); Retry or coming back
     * tries again. [retrying] = a new attempt is running (the notice stays, its Retry is disabled).
     */
    data class Failed(val error: GarminException, val retrying: Boolean = false) : FitExtrasState

    companion object {
        /**
         * The state for a failed download: a missing file is final, anything else can be retried.
         */
        fun of(error: GarminException): FitExtrasState =
            if (error is GarminException.NotFound) NoFile else Failed(error)
    }
}

/**
 * What the missing sections are called in the notice, by sport: wakesurf "Waves", running "Laps",
 * ...
 */
enum class FitSubject {
    /** Wakesurf and other water sports with rides inside one activity. */
    Runs,

    /** Sports with laps, splits or intervals (run, walk, hike, ride, swim). */
    Laps,

    /** Any other sport: only the watch model comes from the file. */
    Details,
}

/** Why the sections are missing; each has its own sentence. */
enum class FitReason { Offline, RateLimited, Failed, NoFile, Unreadable }

/**
 * The notice in place of the FIT sections. [retry] = a hint card with a Retry button (the failure
 * is temporary; [retrying] disables it while a new attempt runs); otherwise a quiet info note
 * (nothing the user can do).
 */
data class FitNotice(
    val subject: FitSubject,
    val reason: FitReason,
    val retrying: Boolean = false,
) {
    val retry: Boolean get() = reason == FitReason.Offline || reason == FitReason.RateLimited ||
        reason == FitReason.Failed

    /** Title of the hint card ("Laps didn't load"). */
    @get:StringRes
    val titleRes: Int get() = when (subject) {
        FitSubject.Runs -> R.string.act_fit_title_waves
        FitSubject.Laps -> R.string.act_fit_title_laps
        FitSubject.Details -> R.string.act_fit_title_details
    }

    /** The reason sentence (body of the card, or the whole note). */
    @get:StringRes
    val bodyRes: Int get() = when (reason) {
        FitReason.Offline -> R.string.act_fit_offline
        FitReason.RateLimited -> R.string.act_fit_rate_limited
        FitReason.Failed -> R.string.act_fit_failed
        FitReason.NoFile -> R.string.act_fit_no_file
        FitReason.Unreadable -> R.string.act_fit_unreadable
    }

    companion object {
        /**
         * The notice for [state] on an activity of [typeKey], or null when there is nothing to say:
         * still loading, loaded, a lost login (the app shows Login), or another maker's device,
         * whose file never has Garmin's runs or model ([notFromGarminDevice]).
         */
        fun of(state: FitExtrasState, typeKey: String?, notFromGarminDevice: Boolean): FitNotice? {
            if (notFromGarminDevice) return null
            val reason = when (state) {
                FitExtrasState.Loading, FitExtrasState.Loaded -> return null

                FitExtrasState.NoFile -> FitReason.NoFile

                FitExtrasState.Unreadable -> FitReason.Unreadable

                is FitExtrasState.Failed -> when {
                    state.error.requiresLogin -> return null
                    state.error is GarminException.Network -> FitReason.Offline
                    state.error is GarminException.RateLimited -> FitReason.RateLimited
                    else -> FitReason.Failed
                }
            }
            return FitNotice(
                subjectOf(typeKey),
                reason,
                (state as? FitExtrasState.Failed)?.retrying == true,
            )
        }

        /** Which sections the file feeds for [typeKey]. */
        fun subjectOf(typeKey: String?): FitSubject {
            val kind = DetailKind.of(typeKey)
            return when {
                kind == DetailKind.Wakesurf || kind == DetailKind.WaterSport -> FitSubject.Runs
                LapSport.of(typeKey) != LapSport.Other -> FitSubject.Laps
                else -> FitSubject.Details
            }
        }
    }
}
