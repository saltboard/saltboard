// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.repository.ActivityExtrasRepository
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.loadPart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** How far one session of the image has loaded. */
sealed interface SessionLoad {
    data object Loading : SessionLoad

    /**
     * Loaded. Not [complete] when a request failed that brings something the image shows
     * ([isComplete]): an image of this activity alone then shows less, but in joined sessions the
     * totals would leave the part out.
     */
    data class Ready(
        val activity: Activity,
        val details: ActivityDetails?,
        val fit: ActivityRuns?,
        val complete: Boolean = true,
    ) : SessionLoad

    /** Not on the phone and not reachable now (offline, rate limited, server error). */
    data object Missing : SessionLoad

    /** Garmin answered 404: the activity was deleted. */
    data object Gone : SessionLoad

    /** The key was rejected; the session signs out by itself (ADR 0013). */
    data object SignedOut : SessionLoad
}

/**
 * Loads the session [id] from the same caches as the activity detail: summary, details for the
 * track, and the parsed FIT file for the device model and runs. [refresh] asks Garmin for the
 * summary again.
 */
suspend fun loadSession(
    id: Long,
    repository: GarminRepository,
    extras: ActivityExtrasRepository,
    refresh: Boolean = false,
): SessionLoad = coroutineScope {
    val activityJob = async { loadPart { repository.activity(id, refresh) } }
    val detailsJob = async { loadPart { repository.activityDetails(id) } }
    val activity = activityJob.await()
    val details = detailsJob.await()
    val summary = activity.valueOrNull
    when {
        (activity.errorOrNull ?: details.errorOrNull)?.requiresLogin == true ->
            SessionLoad.SignedOut

        activity.errorOrNull is GarminException.NotFound -> SessionLoad.Gone

        summary == null -> SessionLoad.Missing

        else -> {
            val file = loadPart { extras.load(id) }
            SessionLoad.Ready(
                activity = summary,
                details = details.valueOrNull,
                fit = (file.valueOrNull as? FitFileResult.Loaded)?.runs,
                complete = isComplete(summary, details, file),
            )
        }
    }
}

/**
 * Whether the image has all that [details] and [file] can bring: the waves of a water sport and
 * the track of an activity with GPS. What Garmin does not have (an empty answer, a 404 for the
 * file) is not missing; what a failed request may still bring later is.
 */
internal fun isComplete(
    activity: Activity,
    details: Part<ActivityDetails?>,
    file: Part<FitFileResult>,
): Boolean {
    val fileFailed = file.errorOrNull.let { it != null && it !is GarminException.NotFound }
    val wavesMissing = fileFailed && ShareSport.of(activity.typeKey) == ShareSport.WaterSport
    val fit = (file.valueOrNull as? FitFileResult.Loaded)?.runs
    val trackMissing = activity.summaryDTO?.startLatitude != null &&
        ActivityRuns.trackOf(details.valueOrNull, fit).size < 2 &&
        (fileFailed || details.errorOrNull != null)
    return !wavesMissing && !trackMissing
}
