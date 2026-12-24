// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.repository.Part
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A card is loading until every part it reads has arrived (architecture.md section 3). */
class TodayCardLoadingTest {
    private val date = LocalDate.parse("2026-12-03")
    private val summary = Part.Loaded<DailySummary?>(
        DailySummary(totalSteps = 4_200, includesWellnessData = true, averageSpo2 = 96.0),
    )

    /** Every part loaded (synthetic, mostly empty) except the [pending] ones. */
    private fun partsWithout(vararg pending: DayPart): TodayParts {
        val all = TodayParts(
            date = date,
            summary = summary,
            sleep = Part.Loaded<DailySleep?>(null),
            hrv = Part.Loaded(null),
            heartRate = Part.Loaded(null),
            bodyBattery = Part.Loaded(null),
            activities = Part.Loaded(emptyList()),
            vo2Max = Part.Loaded(emptyList()),
            context = Part.Loaded(emptyList()),
            nights = Part.Loaded(emptyList()),
        )
        return pending.fold(all) { parts, key ->
            when (key) {
                DayPart.Summary -> parts.copy(summary = null)
                DayPart.Sleep -> parts.copy(sleep = null)
                DayPart.Hrv -> parts.copy(hrv = null)
                DayPart.HeartRate -> parts.copy(heartRate = null)
                DayPart.BodyBattery -> parts.copy(bodyBattery = null)
                DayPart.Activities -> parts.copy(activities = null)
                DayPart.Vo2Max -> parts.copy(vo2Max = null)
                DayPart.Context -> parts.copy(context = null)
                DayPart.Nights -> parts.copy(nights = null)
            }
        }
    }

    private fun build(parts: TodayParts) = TodayModelBuilder.build(parts, ZoneOffset.UTC)

    @Test
    fun everythingSettledHasNoLoadingCard() {
        val model = build(partsWithout())
        assertFalse(DayTile.Steps in model.loading)
        assertFalse(DayTile.Vitals in model.loading)
        assertTrue(model.hintReady)
        assertEquals(4_200, model.steps.count)
        assertTrue(model.spo2 is Section.Shown)
        val sections = listOf(
            model.sleep,
            model.heartRate,
            model.activities,
            model.bodyBatteryStress,
        )
        assertTrue(sections.none { it is Section.Loading })
    }

    @Test
    fun onlyTheCardOfAPendingPartLoads() {
        val noSleep = build(partsWithout(DayPart.Sleep))
        assertEquals(Section.Loading, noSleep.sleep)
        assertFalse(DayTile.Steps in noSleep.loading)
        assertFalse(DayTile.Vitals in noSleep.loading)
        assertFalse(noSleep.hintReady)
        assertEquals(4_200, noSleep.steps.count)

        // Most days have no new estimate, so its row has no skeleton and holds nothing.
        val noVo2 = build(partsWithout(DayPart.Vo2Max))
        assertNull(noVo2.newVo2)
        assertTrue(noVo2.hintReady)
        assertFalse(DayTile.Steps in noVo2.loading)

        val noActivities = build(partsWithout(DayPart.Activities))
        assertEquals(Section.Loading, noActivities.activities)
        assertFalse(noActivities.hintReady)

        val noHrv = build(partsWithout(DayPart.Hrv))
        assertTrue(DayTile.Vitals in noHrv.loading)
        assertFalse(DayTile.Steps in noHrv.loading)
    }

    @Test
    fun cardsThatReadTheContextWaitForIt() {
        // The weekly intensity, the trends and a missing step goal come from the 28-day context.
        val model = build(partsWithout(DayPart.Context))
        assertEquals(setOf(DayTile.Steps, DayTile.Intensity, DayTile.Vitals), model.loading)
        assertFalse(model.hintReady)
        // Its nights are for the sleep card alone.
        assertEquals(Section.Hidden, model.sleep)
        val noNights = build(partsWithout(DayPart.Nights))
        assertEquals(Section.Loading, noNights.sleep)
        assertEquals(emptySet<DayTile>(), noNights.loading)
        assertTrue(noNights.hintReady)
        // Cards that do not read it are built, the steps too when the day names its goal.
        assertTrue(model.bodyBatteryStress is Section.Hidden)
        val goal = Part.Loaded<DailySummary?>(summary.value?.copy(dailyStepGoal = 9_000))
        val known = build(partsWithout(DayPart.Context).copy(summary = goal))
        assertEquals(setOf(DayTile.Intensity, DayTile.Vitals), known.loading)
        assertTrue(model.activities is Section.Hidden)
        assertTrue(model.spo2 is Section.Shown)
    }

    @Test
    fun onlyTheBodyBatteryTilesWaitForTheirPart() {
        val model = build(partsWithout(DayPart.BodyBattery))
        assertEquals(setOf(DayTile.BodyBattery), model.loading)
        assertEquals(Section.Loading, model.bodyBatteryStress)
    }

    @Test
    fun aPendingSummaryHoldsTheCardsThatReadIt() {
        val model = build(partsWithout(DayPart.Summary))
        assertEquals(DayTile.entries.toSet(), model.loading)
        assertEquals(Section.Loading, model.heartRate)
        assertEquals(Section.Loading, model.spo2)
        assertEquals(Section.Loading, model.bodyBatteryStress)
        // Unknown, not failed: no "—" reason from an error.
        assertNull(model.summaryError)
    }

    /** [model] of [date] as the screen classifies it at [now]. */
    private fun slot(model: TodayModel, now: LocalTime): SleepSlot {
        val state = TodayUiState(date = date, today = date)
            .copy(content = UiState(data = model))
            .dayState(now)
        return sleepSlot(model, state)
    }

    @Test
    fun theSleepSlotWaitsForTheHintInsteadOfFlashingAWrongCard() {
        val noData = Part.Loaded<DailySummary?>(DailySummary(includesWellnessData = false))
        // Summary, sleep and context have no data, activities still load: no "No sleep" card
        // that "Not synced yet" then replaces, and no reason that the hint then changes.
        val pending = build(partsWithout(DayPart.Activities).copy(summary = noData))
        assertEquals(SleepSlot.Skeleton, slot(pending, LocalTime.NOON))
        assertTrue(DayTile.Steps in pending.loading)
        val settled = build(partsWithout().copy(summary = noData))
        assertEquals(SleepSlot.Hint, slot(settled, LocalTime.NOON))
        assertFalse(DayTile.Steps in settled.loading)
    }

    @Test
    fun theMorningCardNeverFollowsANoSleepCard() {
        val morning = LocalTime.of(7, 30)
        // Watch data, no night yet, activities still load: the skeleton, then the morning card.
        val pending = build(partsWithout(DayPart.Activities))
        assertEquals(SleepSlot.Skeleton, slot(pending, morning))
        // A day with watch data never holds the hero for the hint.
        assertFalse(DayTile.Steps in pending.loading)
        assertEquals(SleepSlot.MorningCard, slot(build(partsWithout()), morning))
        // After noon the compact "no sleep" card, once the hint is decided.
        assertEquals(SleepSlot.NoSleep, slot(build(partsWithout()), LocalTime.of(15, 0)))
    }

    @Test
    fun aShownOrFailedSleepCardNeedsNoHint() {
        val error = GarminException.Http(500, "/sleep")
        val failed = build(partsWithout(DayPart.Activities).copy(sleep = Part.Failed(error)))
        assertEquals(SleepSlot.Card, slot(failed, LocalTime.NOON))
    }
}
