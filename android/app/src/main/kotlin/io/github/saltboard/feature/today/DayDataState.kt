// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.DayCalories
import io.github.saltboard.core.ui.Section
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/*
 * "Never an empty screen" (docs/ux-empty-states.md section 3): what Saltboard knows about one shown
 * day. The ViewModel's state is reduced to [DayFacts], [DayDataState.classify] picks one state, and
 * the cards read it: the state chooses the one hint card, and whether a missing value reads "Not
 * synced", "No reading", "Offline" or "Not loaded". Pure Kotlin, unit-tested in DayDataStateTest.
 */

/** The state of one shown day; [hint] is the one hint card it shows, if any. */
sealed interface DayDataState {
    /**
     * Not known yet: nothing has arrived (the page skeleton), or a part the state reads is still
     * loading (each card shows its own state, no hint card).
     */
    data object Loading : DayDataState

    /** The key or token was rejected: the app goes to Login (no hint card). */
    data object SignInNeeded : DayDataState

    /** No connection and nothing cached for the day. */
    data object OfflineNoCache : DayDataState

    /** Another error (5xx, parse, …) and nothing cached for the day. */
    data object FailedNoCache : DayDataState

    /**
     * HTTP 429 and nothing cached. [retryAtMillis] is when the app may ask again (epoch millis);
     * null when Garmin gave no time.
     */
    data class RateLimitedNoCache(val retryAtMillis: Long?) : DayDataState

    /** Today, with no wellness data in the last 28 days and no activity ever: the Welcome card. */
    data object NewUser : DayDataState

    /** Today, and the watch has not synced anything for it yet (no wellness data, no sleep). */
    data object TodayNothingSynced : DayDataState

    /**
     * Today before noon: the day has data but last night is not in Garmin yet (the morning sleep
     * card).
     */
    data object TodaySleepMissing : DayDataState

    /** One or two days before today without any watch data: a late sync may still bring it. */
    data object RecentDayNoData : DayDataState

    /** Three or more days before today without any watch data: most likely a day off. */
    data object OldDayNoData : DayDataState

    /** Some data for the day, something missing (for example no sleep after noon). */
    data object Partial : DayDataState

    /** Wellness data and sleep for the day. */
    data object Full : DayDataState

    /** The hint card this state shows; null for none (the skeleton, Login, or a day with data). */
    val hint: DayHint?
        get() = when (this) {
            OfflineNoCache -> DayHint.Offline
            FailedNoCache -> DayHint.Failed
            is RateLimitedNoCache -> DayHint.RateLimited
            NewUser -> DayHint.Welcome
            TodayNothingSynced -> DayHint.NotSynced
            RecentDayNoData -> DayHint.RecentDayNoData
            OldDayNoData -> DayHint.OldDayNoData
            Loading, SignInNeeded, TodaySleepMissing, Partial, Full -> null
        }

    /**
     * True for the error states without a cache: the cards show "—" with "Offline" or "Not loaded".
     */
    val isUnreachable: Boolean
        get() = this == OfflineNoCache || this == FailedNoCache || this is RateLimitedNoCache

    companion object {
        /**
         * Before this hour (local) a missing night on today shows the morning sleep card
         * (ux-home.md 7).
         */
        const val SLEEP_CARD_UNTIL_HOUR = 12

        /**
         * Up to this many days before today a day without data may still sync ("Nothing … yet").
         */
        const val RECENT_DAYS = 2L

        /**
         * The state of the day described by [facts], by the rules of docs/ux-empty-states.md
         * section 3, checked in this order: login, no data because of an error, loading (also
         * while a part the hint reads has not settled, [DayFacts.settled]), a new user, today
         * without a sync, today without last night (before noon), a past day without data, then
         * partial / full. A date after today (clock or time zone changed while the app was open)
         * is treated as today.
         */
        fun classify(facts: DayFacts): DayDataState {
            val error = if (facts.hasModel) {
                facts.summaryError
            } else {
                facts.error
                    ?: facts.summaryError
            }
            if (error?.requiresLogin == true ||
                facts.error?.requiresLogin == true
            ) {
                return SignInNeeded
            }
            if (!facts.hasModel && facts.loading) return Loading
            if (error != null) {
                return when (error) {
                    is GarminException.Network -> OfflineNoCache

                    is GarminException.RateLimited -> RateLimitedNoCache(
                        facts.rateLimitedUntilMillis,
                    )

                    else -> FailedNoCache
                }
            }
            if (facts.undecided) return Loading
            val day = if (facts.date.isAfter(facts.today)) facts.today else facts.date
            val nothing = !facts.hasWellness && !facts.hasSleep && !facts.hasActivities
            val neverSynced = facts.contextHasWellness == false && facts.anyActivityEver == false
            if (day == facts.today) {
                return when {
                    nothing && neverSynced -> NewUser

                    nothing -> TodayNothingSynced

                    facts.hasWellness && !facts.hasSleep &&
                        facts.now.hour < SLEEP_CARD_UNTIL_HOUR -> TodaySleepMissing

                    facts.hasWellness && facts.hasSleep -> Full

                    else -> Partial
                }
            }
            if (nothing) {
                val daysBack = ChronoUnit.DAYS.between(day, facts.today)
                return if (daysBack <= RECENT_DAYS) RecentDayNoData else OldDayNoData
            }
            return if (facts.hasWellness && facts.hasSleep) Full else Partial
        }

        /**
         * True when Garmin's daily summary holds watch data for the day: a record, not marked
         * `includesWellnessData: false`, with steps, intensity minutes or Body Battery. What Garmin
         * returns before the first sync of a day or for a day the watch was not worn (no record,
         * nulls, or zeros with the flag off) is in docs/ux-empty-states.md section 3; all three
         * read as "no data".
         */
        fun hasWellnessData(summary: DailySummary?): Boolean = summary != null &&
            summary.includesWellnessData != false &&
            (
                summary.totalSteps != null || summary.intensityMinutes != null ||
                    summary.bodyBatteryMostRecentValue != null
                )

        /** The same test for one day of the 28-day context (`dailysummaries` v2). */
        fun hasWellnessData(day: DailySummaryV2): Boolean = day.hasWellnessData
    }
}

/**
 * Everything [DayDataState.classify] needs about one shown day, reduced from the screen state so
 * the rules stay pure and testable.
 */
data class DayFacts(
    /** The shown day. */
    val date: LocalDate,
    /** Today on the phone's clock. */
    val today: LocalDate,
    /** The wall-clock time now (the morning sleep card ends at noon). */
    val now: LocalTime,
    /** A request for the day is in flight. */
    val loading: Boolean,
    /** A model of the day is on screen (loaded, or read from the cache). */
    val hasModel: Boolean,
    /** The error of the last load of the day, if any. */
    val error: GarminException? = null,
    /** The day's summary request failed: its counters are unknown, not 0. */
    val summaryError: GarminException? = null,
    /** The day's summary holds watch data ([DayDataState.hasWellnessData]). */
    val hasWellness: Boolean = false,
    /** Garmin has a night of sleep for the day. */
    val hasSleep: Boolean = false,
    /** The day has at least one activity. */
    val hasActivities: Boolean = false,
    /** Any day of the 28-day context has watch data; null when the context did not load. */
    val contextHasWellness: Boolean? = null,
    /** The newest-activity lookup found one (true) or none (false); null when not looked up. */
    val anyActivityEver: Boolean? = null,
    /** When a 429 cool-down ends (epoch millis); null when unknown. */
    val rateLimitedUntilMillis: Long? = null,
    /** Summary, sleep, context and activities have settled ([TodayModel.hintReady]). */
    val settled: Boolean = true,
) {
    /** No model yet, or a part the hint reads has not settled: no state can be decided. */
    val undecided: Boolean get() = !hasModel || !settled
}

/** The hint cards of Today (docs/ux-empty-states.md section 4.2), one at a time. */
enum class DayHint {
    NotSynced,
    Welcome,
    RecentDayNoData,
    OldDayNoData,
    Offline,
    Failed,
    RateLimited,
}

/** Why a value shows "—" (docs/ux-empty-states.md section 4.2, reason lines). */
enum class MissingReason {
    /** Today: the watch has not sent it yet. */
    NotSynced,

    /** A past day: Garmin has no reading. */
    NoReading,

    /** No connection and nothing cached. */
    Offline,

    /** The request failed and nothing is cached. */
    NotLoaded,
}

/** What the slot under the hero shows (docs/ux-empty-states.md section 4). */
enum class SleepSlot {
    /** The day's hint card stands in for the sleep card. */
    Hint,

    /** Today's morning "last night isn't in Garmin yet" card. */
    MorningCard,

    /** The sleep card's skeleton. */
    Skeleton,

    /** The compact "no sleep recorded" card. */
    NoSleep,

    /** The sleep card, or its inline Retry when sleep failed. */
    Card,
}

/**
 * The slot under the hero for [model] on a day in [state]. Until the hint is decided
 * ([TodayModel.hintReady]) only a shown or failed sleep card replaces the skeleton, so the slot
 * never shows a card that the hint or the morning card then replaces (no flash, no jump).
 */
fun sleepSlot(model: TodayModel, state: DayDataState): SleepSlot = when {
    state.hint != null -> SleepSlot.Hint
    state == DayDataState.TodaySleepMissing -> SleepSlot.MorningCard
    model.sleep is Section.Shown || model.sleep is Section.Failed -> SleepSlot.Card
    model.sleep is Section.Loading || !model.hintReady -> SleepSlot.Skeleton
    else -> SleepSlot.NoSleep
}

/** The reason line of a "—" on a day in [state]; [isToday] tells "not synced" from "no reading". */
fun missingReason(state: DayDataState, isToday: Boolean): MissingReason = when {
    state == DayDataState.OfflineNoCache -> MissingReason.Offline
    state.isUnreachable -> MissingReason.NotLoaded
    isToday -> MissingReason.NotSynced
    else -> MissingReason.NoReading
}

/** The caption under the calories row (docs/ux-empty-states.md section 4). */
enum class CaloriesCaption {
    /** Today with no calories yet: "Active and resting appear after a sync". */
    AfterSync,

    /** Garmin counted resting calories only (often a day the watch was not worn). */
    RestingOnly,
}

/**
 * The calories caption for [calories] on a day in [state], or null for none:
 * [CaloriesCaption.AfterSync] on today while nothing is counted yet, [CaloriesCaption.RestingOnly]
 * when Garmin's total has no active part (0 or missing) on a day without watch data.
 */
fun caloriesCaption(
    state: DayDataState,
    calories: DayCalories?,
    isToday: Boolean,
): CaloriesCaption? = when {
    calories == null || state.isUnreachable -> null

    isToday && calories.total == 0 -> CaloriesCaption.AfterSync

    calories.total > 0 && (calories.active ?: 0) == 0 &&
        (state == DayDataState.RecentDayNoData || state == DayDataState.OldDayNoData) ->
        CaloriesCaption.RestingOnly

    else -> null
}
