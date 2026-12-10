// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.parseGarminLocalDateTime
import java.time.Instant
import java.time.ZoneOffset

/**
 * Whether today's daily summary already counts the newest listed activity (docs/ux-home.md
 * section 5.7). Garmin lists a synced activity at once but recomputes the day's steps, distance
 * and calories a few minutes later, so for a while Today shows the activity with the steps from
 * before it.
 */
enum class StepsSync {
    /** The summary reaches past the end of the newest activity (or there is no activity). */
    CaughtUp,

    /** The newest activity ended after the summary's data: its steps are not counted yet. */
    Behind,

    /** The summary says nothing about how far its data reaches (no summary, no wellness data). */
    Unknown,
}

/**
 * The pure rules of "Steps still syncing" (docs/ux-home.md section 5.7).
 *
 * Detection: for today, the summary's `wellnessEndTimeGmt` is where its wellness data ends, the
 * last watch sync Garmin has processed (00:45 shortly after midnight in
 * `fixtures/personal-api/usersummary_daily_early_morning.json`; a whole day ends at midnight).
 * `lastSyncTimestampGMT` is used too when Garmin fills it. An activity that ended later than that
 * (plus [TOLERANCE_SECONDS]) is not in the summary yet.
 */
object StepsSyncCheck {
    /**
     * Garmin cuts the summary's end to the minute (a sync at 20:25:23 gives 20:25:00), and an
     * activity can end seconds before the sync that uploads it: two minutes of slack.
     */
    const val TOLERANCE_SECONDS = 120L

    /**
     * When today's summary is fetched again after a newer activity appears, in minutes after it
     * was noticed: 1, 3 and 10, then the normal 5-minute refresh rules take over (3 requests at
     * most per activity).
     */
    val REFETCH_AFTER_MINUTES: List<Long> = listOf(1L, 3L, 10L)

    /** How far the summary's data reaches (UTC); null when Garmin does not say. */
    fun coveredUntil(summary: DailySummary): Instant? = listOfNotNull(
        utc(summary.wellnessEndTimeGmt),
        utc(summary.lastSyncTimestampGMT),
    ).maxOrNull()

    /** When [item] ended (start + elapsed time, UTC); null without a start time. */
    fun activityEnd(item: ActivityListItem): Instant? {
        val start = item.beginTimestamp?.let { Instant.ofEpochMilli(it) }
            ?: utc(item.startTimeGMT)
            ?: return null
        val seconds = item.elapsedDuration ?: item.duration ?: 0.0
        return start.plusMillis((seconds * 1000).toLong())
    }

    /** The activity that ended last among [activities]; null when none has a time. */
    fun newestActivity(activities: List<ActivityListItem>): ActivityListItem? =
        activities.filter { activityEnd(it) != null }.maxByOrNull { activityEnd(it)!! }

    /** Whether [summary] already includes the newest of [activities] (today's). */
    fun check(summary: DailySummary?, activities: List<ActivityListItem>): StepsSync {
        val end = newestActivity(activities)?.let(::activityEnd) ?: return StepsSync.CaughtUp
        if (summary == null || summary.includesWellnessData == false) return StepsSync.Unknown
        val covered = coveredUntil(summary) ?: return StepsSync.Unknown
        return if (end.isAfter(covered.plusSeconds(TOLERANCE_SECONDS))) {
            StepsSync.Behind
        } else {
            StepsSync.CaughtUp
        }
    }

    /**
     * Whether to start the timed re-fetch for [newestId]: once per activity ([runningFor] is the
     * one already handled), when the summary is [StepsSync.Behind]; when it cannot tell
     * ([StepsSync.Unknown]) only for an activity that was not in the previous load of today
     * ([previousIds]; null = no previous load, so nothing is known to be new).
     */
    fun shouldStart(
        sync: StepsSync,
        newestId: Long?,
        runningFor: Long?,
        previousIds: Set<Long>?,
    ): Boolean = when {
        newestId == null || newestId == runningFor -> false
        sync == StepsSync.Behind -> true
        sync == StepsSync.Unknown -> previousIds != null && newestId !in previousIds
        else -> false
    }

    /** Garmin's UTC text ("2026-12-04T05:25:00.0", "2026-12-04 05:25:00") as an instant. */
    private fun utc(text: String?): Instant? =
        parseGarminLocalDateTime(text)?.toInstant(ZoneOffset.UTC)
}
