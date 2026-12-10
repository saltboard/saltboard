// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.SleepNeed
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Garmin's Sleep coach fields (docs/ux-sleep-coach.md): parsing the synthetic `dailySleep`
 * fixture, minutes after local midnight (negative, past 24 h), which night is shown, and the
 * mapping of adjustment and alignment keys (unknown keys are dropped, never shown raw).
 */
class SleepCoachTest {
    private val night: DailySleep by lazy {
        val json = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/sleep_coach_day.json"),
        )
            .readText()
        requireNotNull(GarminJson.decodeGarmin(DailySleep.serializer(), json))
    }

    @Test
    fun fixtureParsesEveryCoachField() {
        val need = requireNotNull(night.sleepNeed)
        assertEquals(455, need.actual)
        assertEquals(470, need.baseline)
        assertEquals("DECREASING", need.sleepHistoryAdjustment)
        assertEquals(-25, need.recommendedBedtimeStartMins)
        assertEquals("2031-03-12", night.nextSleepNeed?.calendarDate)
        assertEquals(1450, night.nextSleepNeed?.recommendedBedtimeEndMins)
        val alignment = requireNotNull(night.sleepAlignment)
        assertEquals("NOT_ALIGNED", alignment.status)
        assertEquals(-190, alignment.optimalSleepWindowStartMins)
        assertEquals(288, alignment.lastSleepMidpointMins)
        assertEquals(470, alignment.sleepNeedBaselineMins)
    }

    @Test
    fun minutesAreRelativeToLocalMidnightAndWrap() {
        assertEquals(LocalTime.of(1, 0), SleepCoachMath.clockAt(60))
        assertEquals(LocalTime.of(21, 10), SleepCoachMath.clockAt(-170))
        assertEquals(LocalTime.of(0, 10), SleepCoachMath.clockAt(1450))
        assertEquals(LocalTime.MIDNIGHT, SleepCoachMath.clockAt(1440))
        assertEquals(LocalTime.of(23, 0), SleepCoachMath.clockAt(-1500))
    }

    @Test
    fun insaneWindowsAreDropped() {
        assertNull(SleepCoachMath.window(null, 80))
        assertNull(SleepCoachMath.window(80, 60))
        assertNull(SleepCoachMath.window(60, 60))
        val bedtime = { start: Int, end: Int ->
            SleepCoachMath.bedtime(
                SleepNeed(recommendedBedtimeStartMins = start, recommendedBedtimeEndMins = end),
            )
        }
        assertNull(bedtime(0, 600))
        assertEquals(ClockWindow(LocalTime.of(1, 0), LocalTime.of(1, 20)), bedtime(60, 80))
    }

    @Test
    fun todayShowsTonightWithItsReasonsAndLastSleepTiming() {
        val coach = requireNotNull(SleepCoachMath.of(night, isToday = true))
        assertEquals(CoachNight.Tonight, coach.night)
        assertEquals(495, coach.needMinutes)
        assertEquals(25, coach.deltaMinutes)
        assertEquals(ClockWindow(LocalTime.of(23, 50), LocalTime.of(0, 10)), coach.bedtime)
        // napAdjustment "SOMETHING_NEW" is unknown: skipped.
        assertEquals(
            listOf(SleepNeedNote.HigherWithHrv, SleepNeedNote.HigherAfterTraining),
            coach.reasons,
        )
        val timing = requireNotNull(coach.timing)
        assertEquals(SleepAlignmentStatus.NotAligned, timing.status)
        assertEquals(ClockWindow(LocalTime.of(20, 50), LocalTime.of(4, 40)), timing.window)
        assertEquals(LocalTime.of(0, 45), timing.optimalMidpoint)
        assertEquals(LocalTime.of(4, 48), timing.lastMidpoint)
    }

    @Test
    fun aPastDayShowsItsOwnNight() {
        val coach = requireNotNull(SleepCoachMath.of(night, isToday = false))
        assertEquals(CoachNight.ShownDay, coach.night)
        assertEquals(455, coach.needMinutes)
        assertEquals(-15, coach.deltaMinutes)
        assertEquals(ClockWindow(LocalTime.of(23, 35), LocalTime.of(23, 55)), coach.bedtime)
        assertEquals(listOf(SleepNeedNote.LowerAfterGoodSleep), coach.reasons)
    }

    @Test
    fun todayFallsBackToLastNightWithoutANextNeed() {
        val coach = SleepCoachMath.of(night.copy(nextSleepNeed = SleepNeed(actual = 0)), true)
        assertEquals(CoachNight.LastNight, coach?.night)
        assertEquals(455, coach?.needMinutes)
    }

    @Test
    fun noNeedMeansNoCard() {
        assertNull(SleepCoachMath.of(null, isToday = true))
        assertNull(SleepCoachMath.of(DailySleep(), isToday = true))
        assertNull(SleepCoachMath.of(DailySleep(sleepNeed = SleepNeed(baseline = 460)), false))
    }

    @Test
    fun missingBaselineAndUnknownAlignmentAreHidden() {
        val coach = SleepCoachMath.of(
            DailySleep(
                sleepNeed = SleepNeed(actual = 440),
                sleepAlignment = night.sleepAlignment?.copy(status = "BEHIND"),
            ),
            isToday = false,
        )
        assertNull(coach?.baselineMinutes)
        assertNull(coach?.deltaMinutes)
        assertNull(coach?.bedtime)
        assertNull(coach?.timing)
    }

    @Test
    fun alignmentKeys() {
        assertEquals(SleepAlignmentStatus.Aligned, SleepCoachMath.alignmentStatus("ALIGNED"))
        assertEquals(SleepAlignmentStatus.NotAligned, SleepCoachMath.alignmentStatus("not_aligned"))
        assertNull(SleepCoachMath.alignmentStatus("AHEAD"))
        assertNull(SleepCoachMath.alignmentStatus(null))
    }

    @Test
    fun sleepNeedNotesReadOnlyKnownPrefixes() {
        val need = SleepNeed(
            sleepHistoryAdjustment = "DECREASING_HIGH_QUALITY",
            hrvAdjustment = "NO_CHANGE",
            napAdjustment = "SOMETHING_NEW",
            trainingFeedback = "INCREASING",
        )
        assertEquals(
            listOf(SleepNeedNote.LowerAfterGoodSleep, SleepNeedNote.HigherAfterTraining),
            SleepNeedNotes.of(need),
        )
        assertTrue(SleepNeedNotes.of(null).isEmpty())
        val all = SleepNeed(
            sleepHistoryAdjustment = "INCREASING",
            hrvAdjustment = "DECREASING",
            napAdjustment = "DECREASING",
            trainingFeedback = "DECREASING",
        )
        assertEquals(
            listOf(
                SleepNeedNote.HigherAfterShortSleep,
                SleepNeedNote.LowerWithHrv,
                SleepNeedNote.LowerAfterNap,
                SleepNeedNote.LowerAfterTraining,
            ),
            SleepNeedNotes.of(all),
        )
    }
}
