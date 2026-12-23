// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.metric.SessionSpan
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.metric.span
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.FitFileResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** How far one of the sessions shown together has loaded. */
sealed interface SessionLoad {
    data object Loading : SessionLoad

    /**
     * Loaded. Not [complete] when a request failed that brings something the image shows
     * ([isComplete]): an image of this activity alone then shows less, but in joined sessions the
     * totals would leave the part out. [pending] while its details or file are still on the way.
     */
    data class Ready(
        val activity: Activity,
        val details: ActivityDetails?,
        val fit: ActivityRuns?,
        val complete: Boolean = true,
        val pending: Boolean = false,
    ) : SessionLoad

    /** Not on the phone and not reachable now (offline, rate limited, server error). */
    data object Missing : SessionLoad

    /** Garmin answered 404: the activity was deleted. */
    data object Gone : SessionLoad

    /** The key was rejected; the session signs out by itself (ADR 0013). */
    data object SignedOut : SessionLoad
}

/** What a screen shows of a joined session; only one that is [Ready] counts in the totals. */
enum class PartState { Ready, Loading, Missing }

/**
 * The joined session of the activity [id]: how far it has [load]ed, and its row in the day's
 * activity list, if known.
 */
data class JoinedSession(
    val load: SessionLoad,
    val listed: ActivityListItem? = null,
    val id: Long = listed?.activityId ?: 0L,
) {
    val span: SessionSpan?
        get() = (load as? SessionLoad.Ready)?.activity?.summaryDTO?.span ?: listed?.span

    val state: PartState
        get() = when {
            load == SessionLoad.Loading -> PartState.Loading
            load !is SessionLoad.Ready -> PartState.Missing
            load.pending -> PartState.Loading
            load.complete -> PartState.Ready
            else -> PartState.Missing
        }
}

/**
 * Loads the session [id] from the same caches as the activity detail: summary, details for the
 * track, and the parsed FIT file for the device model and runs. [refresh] asks Garmin for the
 * summary again. [onSummary] gets the session as soon as its summary is there, still
 * [SessionLoad.Ready.pending], so its numbers need not wait for its file.
 */
suspend fun loadSession(
    id: Long,
    repository: GarminRepository,
    extras: ActivityExtrasRepository,
    refresh: Boolean = false,
    onSummary: (SessionLoad.Ready) -> Unit = {},
): SessionLoad = coroutineScope {
    val activityJob = async { loadPart { repository.activity(id, refresh) } }
    val detailsJob = async { loadPart { repository.activityDetails(id) } }
    val activity = activityJob.await()
    val summary = activity.valueOrNull
    if (summary != null) {
        onSummary(SessionLoad.Ready(summary, null, null, complete = false, pending = true))
    }
    val details = detailsJob.await()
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
    val wavesMissing = fileFailed && SessionSport.of(activity.typeKey) == SessionSport.WaterSport
    val fit = (file.valueOrNull as? FitFileResult.Loaded)?.runs
    val trackMissing = activity.summaryDTO?.startLatitude != null &&
        ActivityRuns.trackOf(details.valueOrNull, fit).size < 2 &&
        (fileFailed || details.errorOrNull != null)
    return !wavesMissing && !trackMissing
}
