// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Part
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every row of docs/ux-empty-states.md section 3, its boundaries and the fixtures of a day without
 * data.
 */
class DayDataStateTest {
    private val today = LocalDate.parse("2031-03-12")
    private val morning = LocalTime.of(6, 48)

    private fun facts(
        date: LocalDate = today,
        now: LocalTime = morning,
        loading: Boolean = false,
        hasModel: Boolean = true,
        error: GarminException? = null,
        summaryError: GarminException? = null,
        hasWellness: Boolean = false,
        hasSleep: Boolean = false,
        hasActivities: Boolean = false,
        contextHasWellness: Boolean? = true,
        anyActivityEver: Boolean? = null,
        rateLimitedUntilMillis: Long? = null,
        settled: Boolean = true,
    ) = DayFacts(
        date = date,
        today = today,
        now = now,
        loading = loading,
        hasModel = hasModel,
        error = error,
        summaryError = summaryError,
        hasWellness = hasWellness,
        hasSleep = hasSleep,
        hasActivities = hasActivities,
        contextHasWellness = contextHasWellness,
        anyActivityEver = anyActivityEver,
        rateLimitedUntilMillis = rateLimitedUntilMillis,
        settled = settled,
    )

    private fun classify(f: DayFacts) = DayDataState.classify(f)

    private val offline = GarminException.Network(IOException("offline"))

    @Test
    fun firstRequestInFlightWithoutCacheIsLoading() {
        assertEquals(DayDataState.Loading, classify(facts(hasModel = false, loading = true)))
        assertNull(DayDataState.Loading.hint)
    }

    @Test
    fun noHintUntilItsPartsHaveSettled() {
        // Summary loaded without watch data, sleep still loading: "Not synced yet" would flash.
        assertEquals(DayDataState.Loading, classify(facts(settled = false)))
        assertEquals(DayDataState.TodayNothingSynced, classify(facts(settled = true)))
        // A failed summary without a cache is known at once: the error hint needs only it.
        assertEquals(
            DayDataState.OfflineNoCache,
            classify(facts(summaryError = offline, settled = false)),
        )
    }

    @Test
    fun aModelWithCardsStillLoadingHasNoHintYet() {
        val parts = TodayParts(today, summary = Part.Loaded(null))
        val model = TodayModelBuilder.build(parts, ZoneOffset.UTC)
        val state = TodayUiState(date = today, today = today)
            .copy(content = UiState(data = model))
            .dayState(morning)
        assertEquals(DayDataState.Loading, state)
        assertNull(state.hint)
    }

    @Test
    fun rejectedKeyNeedsSignIn() {
        val state = classify(facts(hasModel = false, error = GarminException.InvalidApiKey(401)))
        assertEquals(DayDataState.SignInNeeded, state)
        assertEquals(
            DayDataState.SignInNeeded,
            classify(facts(summaryError = GarminException.Unauthorized())),
        )
    }

    @Test
    fun errorsWithoutCachePickTheirHint() {
        assertEquals(
            DayDataState.OfflineNoCache,
            classify(facts(hasModel = false, error = offline)),
        )
        assertEquals(
            DayDataState.FailedNoCache,
            classify(facts(hasModel = false, error = GarminException.Http(503, "/x"))),
        )
        assertEquals(
            DayDataState.RateLimitedNoCache(1_000L),
            classify(
                facts(
                    hasModel = false,
                    error = GarminException.RateLimited(60),
                    rateLimitedUntilMillis = 1_000L,
                ),
            ),
        )
        assertEquals(DayHint.Offline, DayDataState.OfflineNoCache.hint)
        assertEquals(DayHint.Failed, DayDataState.FailedNoCache.hint)
        assertEquals(DayHint.RateLimited, DayDataState.RateLimitedNoCache(null).hint)
    }

    @Test
    fun aFailedSummaryCountsAsNoCacheEvenWithOtherParts() {
        // The day's model exists (other parts loaded) but its summary failed: the counters are
        // unknown.
        assertEquals(
            DayDataState.OfflineNoCache,
            classify(facts(summaryError = offline, hasSleep = true)),
        )
        assertEquals(
            DayDataState.FailedNoCache,
            classify(facts(summaryError = GarminException.Parse("/x", IllegalStateException()))),
        )
    }

    @Test
    fun aCachedDayWithARefreshErrorShowsAsNormal() {
        val state = classify(facts(error = offline, hasWellness = true, hasSleep = true))
        assertEquals(DayDataState.Full, state)
        assertNull(state.hint)
    }

    @Test
    fun newUserNeedsNoContextDataAndNoActivityEver() {
        assertEquals(
            DayDataState.NewUser,
            classify(facts(contextHasWellness = false, anyActivityEver = false)),
        )
        assertEquals(DayHint.Welcome, DayDataState.NewUser.hint)
        // An activity somewhere, or an unknown lookup: not a new user, just nothing synced today.
        assertEquals(
            DayDataState.TodayNothingSynced,
            classify(facts(contextHasWellness = false, anyActivityEver = true)),
        )
        assertEquals(
            DayDataState.TodayNothingSynced,
            classify(facts(contextHasWellness = false, anyActivityEver = null)),
        )
        // Only today can be a new user's day.
        assertEquals(
            DayDataState.OldDayNoData,
            classify(
                facts(
                    date = today.minusDays(5),
                    contextHasWellness = false,
                    anyActivityEver = false,
                ),
            ),
        )
    }

    @Test
    fun todayWithoutWellnessOrSleepIsNotSynced() {
        val state = classify(facts())
        assertEquals(DayDataState.TodayNothingSynced, state)
        assertEquals(DayHint.NotSynced, state.hint)
        // Right after midnight, nothing synced yet.
        assertEquals(DayDataState.TodayNothingSynced, classify(facts(now = LocalTime.MIDNIGHT)))
        // Sleep alone already counts as synced.
        assertEquals(DayDataState.Partial, classify(facts(hasSleep = true)))
    }

    @Test
    fun morningSleepCardEndsAtNoon() {
        assertEquals(
            DayDataState.TodaySleepMissing,
            classify(facts(hasWellness = true, now = LocalTime.of(11, 59))),
        )
        assertEquals(
            DayDataState.Partial,
            classify(facts(hasWellness = true, now = LocalTime.of(12, 0))),
        )
        assertNull(DayDataState.TodaySleepMissing.hint)
    }

    @Test
    fun recentAndOldDaysWithoutData() {
        assertEquals(DayDataState.RecentDayNoData, classify(facts(date = today.minusDays(1))))
        assertEquals(DayDataState.RecentDayNoData, classify(facts(date = today.minusDays(2))))
        assertEquals(DayDataState.OldDayNoData, classify(facts(date = today.minusDays(3))))
        assertEquals(DayHint.RecentDayNoData, DayDataState.RecentDayNoData.hint)
        assertEquals(DayHint.OldDayNoData, DayDataState.OldDayNoData.hint)
        // An activity on the day is data: no "nothing from your watch" card.
        assertEquals(
            DayDataState.Partial,
            classify(facts(date = today.minusDays(3), hasActivities = true)),
        )
    }

    @Test
    fun partialAndFull() {
        assertEquals(
            DayDataState.Full,
            classify(facts(hasWellness = true, hasSleep = true, now = LocalTime.of(20, 0))),
        )
        assertEquals(
            DayDataState.Partial,
            classify(facts(date = today.minusDays(4), hasWellness = true)),
        )
        assertEquals(
            DayDataState.Full,
            classify(facts(date = today.minusDays(4), hasWellness = true, hasSleep = true)),
        )
    }

    @Test
    fun aDateAfterTodayIsTreatedAsToday() {
        assertEquals(DayDataState.TodayNothingSynced, classify(facts(date = today.plusDays(1))))
        assertEquals(
            DayDataState.TodaySleepMissing,
            classify(facts(date = today.plusDays(1), hasWellness = true)),
        )
    }

    @Test
    fun missingReasons() {
        assertEquals(
            MissingReason.Offline,
            missingReason(DayDataState.OfflineNoCache, isToday = true),
        )
        assertEquals(
            MissingReason.NotLoaded,
            missingReason(DayDataState.FailedNoCache, isToday = true),
        )
        assertEquals(
            MissingReason.NotLoaded,
            missingReason(DayDataState.RateLimitedNoCache(null), isToday = false),
        )
        assertEquals(
            MissingReason.NotSynced,
            missingReason(DayDataState.TodayNothingSynced, isToday = true),
        )
        assertEquals(
            MissingReason.NoReading,
            missingReason(DayDataState.OldDayNoData, isToday = false),
        )
    }

    @Test
    fun caloriesCaptions() {
        val zero = CaloriesModel(0, null, null)
        val restingOnly = CaloriesModel(1707, 0, 1707)
        assertEquals(
            CaloriesCaption.AfterSync,
            caloriesCaption(DayDataState.TodayNothingSynced, zero, isToday = true),
        )
        assertEquals(
            CaloriesCaption.RestingOnly,
            caloriesCaption(DayDataState.OldDayNoData, restingOnly, isToday = false),
        )
        assertEquals(
            CaloriesCaption.RestingOnly,
            caloriesCaption(DayDataState.RecentDayNoData, CaloriesModel(1707, null, null), false),
        )
        assertNull(caloriesCaption(DayDataState.Full, CaloriesModel(2032, 283, 1749), true))
        assertNull(caloriesCaption(DayDataState.OfflineNoCache, null, isToday = true))
        assertNull(caloriesCaption(DayDataState.Partial, restingOnly, isToday = false))
    }

    @Test
    fun wellnessDataInTheSummary() {
        assertFalse(DayDataState.hasWellnessData(null as DailySummary?))
        assertFalse(DayDataState.hasWellnessData(DailySummary()))
        assertFalse(
            DayDataState.hasWellnessData(
                DailySummary(totalSteps = 0, includesWellnessData = false),
            ),
        )
        assertTrue(DayDataState.hasWellnessData(DailySummary(totalSteps = 0)))
        assertTrue(DayDataState.hasWellnessData(DailySummary(bodyBatteryMostRecentValue = 40)))
        assertFalse(DayDataState.hasWellnessData(DailySummaryV2(calendarDate = "2031-03-08")))
        assertTrue(
            DayDataState.hasWellnessData(
                DailySummaryV2(movement = MovementV2(steps = GoalValueV2(value = 120.0))),
            ),
        )
    }

    private fun summaryFixture(name: String): DailySummary {
        val text = requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing fixture $name"
        }.readText()
        return requireNotNull(GarminJson.decodeGarmin(DailySummary.serializer(), text))
    }

    private fun snapshotOf(summary: DailySummary, date: LocalDate) = TodayParts(
        date = date,
        summary = Part.Loaded(summary),
        sleep = Part.Loaded(null),
        hrv = Part.Loaded(null),
        heartRate = Part.Loaded(null),
        bodyBattery = Part.Loaded(null),
        activities = Part.Loaded(emptyList()),
        weighIns = Part.Loaded(WeightHistory(emptyList(), null)),
    )

    @Test
    fun earlyMorningFixtureIsPartialWithRealSmallCounters() {
        // Before the morning sync Garmin already answers with a record: small counters, resting
        // calories so far, includesWellnessData true and no lastSyncTimestampGMT
        // (fixtures/personal-api).
        val summary = summaryFixture("usersummary_daily_early_morning.json")
        val model = TodayModelBuilder.build(snapshotOf(summary, today), null, ZoneOffset.UTC)
        assertTrue(model.hasWellness)
        assertEquals(55, model.hero.steps)
        assertEquals(CaloriesModel(52, 0, 52), model.hero.calories)
        val state = TodayUiState(date = today, today = today)
            .copy(content = UiState(data = model))
            .dayState(morning)
        assertEquals(DayDataState.TodaySleepMissing, state)
    }

    @Test
    fun noWellnessFixtureShowsZerosAndRestingCalories() {
        // A day the watch sent nothing for: includesWellnessData false, counters null, BMR for the
        // day.
        val summary = summaryFixture("usersummary_daily_no_wellness.json")
        val day = today.minusDays(30)
        val model = TodayModelBuilder.build(snapshotOf(summary, day), null, ZoneOffset.UTC)
        assertFalse(model.hasWellness)
        assertEquals(0, model.hero.steps)
        assertEquals(0.0, model.hero.distanceMeters!!, 0.0)
        assertEquals(0, model.hero.intensityMinutes)
        assertNull(model.hero.bodyBattery)
        assertEquals(10000, model.hero.stepGoal)
        val state = TodayUiState(date = day, today = today)
            .copy(content = UiState(data = model))
            .dayState(morning)
        assertEquals(DayDataState.OldDayNoData, state)
        assertEquals(
            CaloriesCaption.RestingOnly,
            caloriesCaption(state, model.hero.calories, isToday = false),
        )
    }
}
