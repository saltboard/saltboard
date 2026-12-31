// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.UiState
import java.time.LocalDate

/** What Trends shows: the period [range] of the length [period], and the pages around it. */
data class TrendsUiState(
    val period: TrendsPeriod,
    val range: DateRange,
    val today: LocalDate,
    val content: UiState<TrendsSummary> = UiState(isLoading = true),
    /**
     * True while a refresh the user asked for (pull, tap on the attribution line, Retry) runs: the
     * screen then shows only the pull-to-refresh indicator. Other refreshes of shown data (cache on
     * screen, network in flight) show the wavy bar.
     */
    val isUserRefresh: Boolean = false,
    /**
     * When the live data of the period (its last two days) was fetched; null for closed periods.
     */
    val updatedAtMillis: Long? = null,
    /** Garmin could not be reached on the last request ("Offline · saved 14:05"). */
    val offline: Boolean = false,
    /**
     * The periods next to [range] whose summaries are already built (shown before, or read from the
     * cache after prefetch): the pager draws them during a swipe instead of a skeleton.
     */
    val neighbours: Map<DateRange, TrendsSummary> = emptyMap(),
    /** When Garmin's 429 cool-down ends (epoch millis); 0 = none. The rate-limit hint names it. */
    val rateLimitedUntilMillis: Long = 0,
    /**
     * Garmin lists at least one activity (true) or none at all (false); null while not looked up.
     * Looked up only for an empty current period without watch data before it (the Welcome card).
     */
    val anyActivityEver: Boolean? = null,
) {
    val canGoForward: Boolean get() = range.endInclusive.isBefore(today)
    val isCurrent: Boolean get() = today in range

    /**
     * The fetch time behind "as of 14:05": only for the current period, the one with live data. A
     * closed week or month is final, so it shows no age even when its last day is still settling.
     */
    val shownUpdatedAtMillis: Long? get() = updatedAtMillis.takeIf { isCurrent }

    val page: Int get() = period.pageOf(range, today)
    val maxPage: Int get() = period.maxPage(today)

    /** docs/product.md: "Prev/next works for 3 years back". */
    val canGoBack: Boolean get() = page < maxPage

    /**
     * The state of the neighbouring page of [other], drawn with its [summary] while the user swipes
     * to it; without one (nothing of it built yet) the page shows its cards' skeletons.
     */
    fun neighbourPage(other: DateRange, summary: TrendsSummary?): TrendsUiState = copy(
        range = other,
        content = if (summary == null) UiState(isLoading = true) else UiState(data = summary),
        isUserRefresh = false,
        updatedAtMillis = null,
        neighbours = emptyMap(),
    )
}
