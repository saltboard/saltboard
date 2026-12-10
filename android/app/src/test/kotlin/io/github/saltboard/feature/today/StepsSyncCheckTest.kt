// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySummary
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Steps still syncing" (docs/ux-home.md section 5.7): whether today's summary already counts the
 * newest activity, read from the synthetic Personal API fixtures.
 */
class StepsSyncCheckTest {
    private fun summary(name: String): DailySummary {
        val text = requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing fixture $name"
        }.readText()
        return requireNotNull(GarminJson.decodeGarmin(DailySummary.serializer(), text))
    }

    /** Shortly after midnight: wellness data up to 2031-03-11T20:45:00 UTC (00:45 local). */
    private val earlyMorning get() = summary("usersummary_daily_early_morning.json")

    private fun activity(id: Long, startGmt: String, seconds: Double) = ActivityListItem(
        activityId = id,
        startTimeGMT = startGmt,
        duration = seconds,
    )

    @Test
    fun liveSummaryEndsAtTheLastProcessedSync() {
        assertEquals(
            Instant.parse("2031-03-11T20:45:00Z"),
            StepsSyncCheck.coveredUntil(earlyMorning),
        )
        // A whole day ends at midnight (UTC+4 in this fixture).
        assertEquals(
            Instant.parse("2031-03-11T20:00:00Z"),
            StepsSyncCheck.coveredUntil(summary("usersummary_daily.json")),
        )
    }

    @Test
    fun activityAfterTheSummaryIsBehind() {
        val run = activity(1, "2031-03-12 06:00:00", 1800.0)
        assertEquals(StepsSync.Behind, StepsSyncCheck.check(earlyMorning, listOf(run)))
    }

    @Test
    fun activityInsideTheSummaryIsCaughtUp() {
        val walk = activity(1, "2031-03-11 20:15:00", 1500.0) // ended 20:40
        assertEquals(StepsSync.CaughtUp, StepsSyncCheck.check(earlyMorning, listOf(walk)))
        // A whole day counts every activity of it.
        val day = summary("usersummary_daily.json")
        val run = activity(2, "2031-03-11 09:12:44", 1781.0)
        assertEquals(StepsSync.CaughtUp, StepsSyncCheck.check(day, listOf(run)))
    }

    @Test
    fun twoMinutesOfSlackForTheSyncThatUploadedIt() {
        // Summary to 20:45:00; ended 20:46:30 is within the slack, 20:47:30 is not.
        val within = activity(1, "2031-03-11 20:15:00", 31 * 60.0 + 30)
        val beyond = activity(2, "2031-03-11 20:15:00", 32 * 60.0 + 30)
        assertEquals(StepsSync.CaughtUp, StepsSyncCheck.check(earlyMorning, listOf(within)))
        assertEquals(StepsSync.Behind, StepsSyncCheck.check(earlyMorning, listOf(within, beyond)))
    }

    @Test
    fun lastSyncTimeIsUsedWhenGarminFillsIt() {
        val synced = earlyMorning.copy(lastSyncTimestampGMT = "2031-03-12T07:00:12.0")
        val run = activity(1, "2031-03-12 06:00:00", 1800.0)
        assertEquals(StepsSync.CaughtUp, StepsSyncCheck.check(synced, listOf(run)))
    }

    @Test
    fun withoutAnythingToCompareItCannotTell() {
        val run = activity(1, "2031-03-12 06:00:00", 1800.0)
        assertEquals(StepsSync.Unknown, StepsSyncCheck.check(null, listOf(run)))
        // No watch data for the day.
        assertEquals(
            StepsSync.Unknown,
            StepsSyncCheck.check(summary("usersummary_daily_no_wellness.json"), listOf(run)),
        )
        val noTimes = earlyMorning.copy(wellnessEndTimeGmt = null, lastSyncTimestampGMT = null)
        assertEquals(StepsSync.Unknown, StepsSyncCheck.check(noTimes, listOf(run)))
        // No activity: nothing to wait for.
        assertEquals(StepsSync.CaughtUp, StepsSyncCheck.check(null, emptyList()))
    }

    @Test
    fun activityEndPrefersTheEpochStartAndElapsedTime() {
        val item = ActivityListItem(
            activityId = 1,
            startTimeGMT = "2031-03-12 06:00:00",
            beginTimestamp = Instant.parse("2031-03-12T06:00:05Z").toEpochMilli(),
            duration = 1500.0,
            elapsedDuration = 1800.0,
        )
        assertEquals(Instant.parse("2031-03-12T06:30:05Z"), StepsSyncCheck.activityEnd(item))
        assertNull(StepsSyncCheck.activityEnd(ActivityListItem(activityId = 2)))
        val older = activity(3, "2031-03-12 05:00:00", 600.0)
        assertEquals(1L, StepsSyncCheck.newestActivity(listOf(older, item))?.activityId)
    }

    @Test
    fun startsOncePerActivity() {
        val seen = setOf(1L)
        assertTrue(StepsSyncCheck.shouldStart(StepsSync.Behind, 2, null, null))
        assertTrue(StepsSyncCheck.shouldStart(StepsSync.Behind, 2, 1, seen))
        assertFalse(StepsSyncCheck.shouldStart(StepsSync.Behind, 2, 2, seen))
        assertFalse(StepsSyncCheck.shouldStart(StepsSync.CaughtUp, 2, null, seen))
        assertFalse(StepsSyncCheck.shouldStart(StepsSync.Behind, null, null, seen))
        // Cannot tell: only an activity that is new since the last load of today.
        assertTrue(StepsSyncCheck.shouldStart(StepsSync.Unknown, 2, null, seen))
        assertFalse(StepsSyncCheck.shouldStart(StepsSync.Unknown, 1, null, seen))
        assertFalse(StepsSyncCheck.shouldStart(StepsSync.Unknown, 2, null, null))
    }
}
