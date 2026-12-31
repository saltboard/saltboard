// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.UiState
import io.github.saltboard.data.model.TodayArrangement
import java.time.LocalDate
import java.time.LocalTime

/** How far back Today goes (product.md: 3 years). */
internal const val MAX_DAYS_BACK = 3 * 366

/**
 * Today screen state: the selected [date] and its [TodayModel].
 * [today] is read from the app clock when the state is created and on every load (the app may stay
 * open past midnight).
 */
data class TodayUiState(
    val date: LocalDate,
    val today: LocalDate,
    val content: UiState<TodayModel> = UiState(isLoading = true),
    /**
     * True while a refresh the user asked for (pull, Retry) runs: the screen then shows only the
     * pull-to-refresh indicator. Other refreshes of shown data (cache on screen, network in flight)
     * show the wavy bar.
     */
    val isUserRefresh: Boolean = false,
    /**
     * When the live data on screen was fetched from Garmin; null when it is final (settled day) or
     * unknown.
     */
    val updatedAtMillis: Long? = null,
    /**
     * Garmin could not be reached on the last request: the attribution line says "Offline · saved
     * 14:05".
     */
    val offline: Boolean = false,
    /** Today without activities: the newest activity of any day (docs/ux-home.md section 5.2). */
    val latestActivity: LatestActivity? = null,
    /**
     * The days next to [date] whose models are already built (shown before, or read from the cache
     * after prefetch): the pager draws them during a swipe instead of a skeleton.
     */
    val neighbours: Map<LocalDate, TodayModel> = emptyMap(),
    /**
     * When Garmin's 429 cool-down ends (epoch millis); 0 = none. The rate-limit hint names this
     * time.
     */
    val rateLimitedUntilMillis: Long = 0,
    /**
     * Whether the newest-activity lookup (today without activities) found one; null when not looked
     * up or failed. False with no wellness data in 28 days makes today a [DayDataState.NewUser].
     */
    val anyActivityEver: Boolean? = null,
    /**
     * The day whose steps lag behind a newly listed activity while it is fetched again
     * (docs/ux-home.md section 5.9); null = none. The steps card then says "Steps still syncing".
     */
    val stepsSyncingDate: LocalDate? = null,
    /**
     * The order of the cards and the hidden ones, the same on every day; null until the setting is
     * read, when nothing has been asked for or shown yet.
     */
    val arrangement: TodayArrangement? = TodayArrangement.Default,
) {
    /** The shown day's steps do not count its newest activity yet. */
    val stepsSyncing: Boolean get() = stepsSyncingDate != null && stepsSyncingDate == date

    /** The oldest day the arrows, the pager and the picker go back to. */
    val oldest: LocalDate get() = today.minusDays(MAX_DAYS_BACK.toLong())
    val canGoBack: Boolean get() = date.isAfter(oldest)
    val canGoForward: Boolean get() = date.isBefore(today)
    val isToday: Boolean get() = date == today

    /** The fetch time behind "as of 14:05": only on today, the live day. */
    val shownUpdatedAtMillis: Long? get() = updatedAtMillis.takeIf { isToday }

    /**
     * Whether the row of the activity [id] stands for joined sessions, which have their own view.
     */
    fun isJoined(id: Long): Boolean {
        val rows = (content.data?.activities as? Section.Shown)?.value.orEmpty()
        return (rows + listOfNotNull(latestActivity?.row)).any { it.id == id && it.parts > 1 }
    }

    /**
     * The data state of the shown day at the wall-clock time [now] (docs/ux-empty-states.md section
     * 3): picks the hint card and the reason lines of missing values.
     */
    fun dayState(now: LocalTime): DayDataState {
        val model = content.data
        return DayDataState.classify(
            DayFacts(
                date = date,
                today = today,
                now = now,
                loading = content.isLoading || content.isRefreshing,
                hasModel = model != null,
                error = content.error,
                summaryError = model?.summaryError,
                hasWellness = model?.hasWellness == true,
                hasSleep = model?.hasSleep == true,
                hasActivities = model?.hasActivities == true,
                contextHasWellness = model?.contextHasWellness,
                anyActivityEver = anyActivityEver,
                rateLimitedUntilMillis = rateLimitedUntilMillis.takeIf { it > 0 },
                settled = model?.hintReady ?: true,
            ),
        )
    }

    /**
     * The state of the neighbouring page of [day], drawn with its [model] while the user swipes to
     * it.
     */
    fun neighbourPage(day: LocalDate, model: TodayModel): TodayUiState = copy(
        date = day,
        content = UiState(data = model),
        isUserRefresh = false,
        updatedAtMillis = null,
        latestActivity = null,
        neighbours = emptyMap(),
        anyActivityEver = null,
        stepsSyncingDate = null,
    )
}

/** The "Latest activity · Sat, 29 Nov" fallback row and the day it happened on. */
data class LatestActivity(val row: ActivityRowModel, val date: LocalDate?)
