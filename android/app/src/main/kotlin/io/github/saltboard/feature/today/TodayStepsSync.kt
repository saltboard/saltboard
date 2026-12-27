// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The timed re-fetch of today's summary after a newer activity (docs/ux-home.md section 5.9), by
 * the rules of [StepsSyncCheck], in the ViewModel's [scope].
 *
 * @param mayFetch whether the screen is visible and shows that day.
 * @param onSummary takes a summary that was fetched again.
 * @param onSyncing shows or hides "Steps still syncing" for a day.
 */
internal class TodayStepsSync(
    private val repository: GarminRepository,
    private val clock: AppClock,
    private val scope: CoroutineScope,
    private val mayFetch: (LocalDate) -> Boolean,
    private val onSummary: suspend (LocalDate, Fetched<Part<DailySummary?>>) -> Unit,
    private val onSyncing: (LocalDate, Boolean) -> Unit,
) {
    private var job: Job? = null

    /** The activity the re-fetch ran (or runs) for: never twice for the same one. */
    private var handled: Long? = null

    /** Today's activities at the last load, to notice a new one; null before the first load. */
    private var activities: List<ActivityListItem>? = null

    /**
     * Today's [loaded] parts have settled: when its newest activity is not in the summary yet (or,
     * when that cannot be told, the activity is new since the last load), the summary is fetched
     * again after 1, 3 and 10 minutes. A summary that caught up ends it.
     */
    fun onTodayLoaded(date: LocalDate, loaded: TodayParts) {
        val listed = loaded.activities?.valueOrNull ?: return
        val summaryPart = loaded.summary ?: return
        if (summaryPart is Part.Failed) return
        val previousIds = activities?.map { it.activityId }?.toSet()
        activities = listed
        val sync = StepsSyncCheck.check(summaryPart.valueOrNull, listed)
        val newest = StepsSyncCheck.newestActivity(listed)?.activityId
        when {
            StepsSyncCheck.shouldStart(sync, newest, handled, previousIds) ->
                start(date, newest!!, sync == StepsSync.Behind)

            sync == StepsSync.CaughtUp && job?.isActive == true -> {
                job?.cancel()
                onSyncing(date, false)
            }
        }
    }

    /**
     * Fetches today's summary again after each of [StepsSyncCheck.REFETCH_AFTER_MINUTES] (one
     * request each), skipping a turn while the screen is hidden, offline or in Garmin's 429
     * cool-down (architecture.md section 3), and stops once the summary includes the activity.
     * [behind] shows "Steps still syncing" meanwhile; without a way to tell it stays hidden.
     */
    private fun start(date: LocalDate, activityId: Long, behind: Boolean) {
        job?.cancel()
        handled = activityId
        onSyncing(date, behind)
        job = scope.launch {
            var waited = 0L
            for (minute in StepsSyncCheck.REFETCH_AFTER_MINUTES) {
                delay((minute - waited) * MILLIS_PER_MINUTE)
                waited = minute
                if (clock.today() != date) break
                val status = repository.syncStatus.value
                val blocked = status.offline || status.isRateLimited(clock.nowMillis())
                if (blocked || !mayFetch(date)) continue
                val fetched =
                    TodayRequests.summary.load(repository, TodayParts(date), refresh = true)
                val error = fetched.value.errorOrNull
                // A lost login: SessionManager signs out (reported by the executor).
                if (error?.requiresLogin == true) return@launch
                if (error != null) continue
                onSummary(date, fetched)
                val summary = fetched.value.valueOrNull
                if (StepsSyncCheck.check(summary, activities.orEmpty()) == StepsSync.CaughtUp) break
            }
            onSyncing(date, false)
        }
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
    }
}
