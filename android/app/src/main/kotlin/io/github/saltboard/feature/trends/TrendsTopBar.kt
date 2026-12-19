// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.components.PeriodBarLabels
import io.github.saltboard.core.ui.components.PeriodBarState
import io.github.saltboard.core.ui.freshnessText
import java.time.YearMonth

/** The period top bar's title, subtitle, steps and freshness for [state]. */
@Composable
internal fun barState(state: TrendsUiState): PeriodBarState {
    val title = when (state.period) {
        TrendsPeriod.Week -> PeriodTitles.week(
            state.range.start,
            state.range.endInclusive,
            state.today,
        )

        TrendsPeriod.Month -> PeriodTitles.month(YearMonth.from(state.range.start), state.today)
    }
    val subtitle = stringResource(
        when (state.period) {
            TrendsPeriod.Week -> when {
                state.isCurrent -> R.string.period_this_week
                state.isPrevious -> R.string.period_last_week
                else -> R.string.period_week
            }

            TrendsPeriod.Month -> when {
                state.isCurrent -> R.string.period_this_month
                state.isPrevious -> R.string.period_last_month
                else -> R.string.period_month
            }
        },
    )
    return PeriodBarState(
        title = title,
        subtitle = subtitle,
        order = state.range.start.toEpochDay(),
        isCurrent = state.isCurrent,
        canGoBack = state.canGoBack,
        canGoForward = state.canGoForward,
        freshness = freshnessText(state.shownUpdatedAtMillis, state.offline),
    )
}

/** The period top bar's TalkBack labels for [period]: the picker and the steps. */
@Composable
internal fun barLabels(period: TrendsPeriod): PeriodBarLabels = when (period) {
    TrendsPeriod.Week -> PeriodBarLabels(
        openPicker = stringResource(R.string.period_choose_week),
        previous = stringResource(R.string.period_previous_week),
        next = stringResource(R.string.period_next_week),
        goToCurrent = stringResource(R.string.period_go_to_this_week),
    )

    TrendsPeriod.Month -> PeriodBarLabels(
        openPicker = stringResource(R.string.period_choose_month),
        previous = stringResource(R.string.period_previous_month),
        next = stringResource(R.string.period_next_month),
        goToCurrent = stringResource(R.string.period_go_to_this_month),
    )
}
