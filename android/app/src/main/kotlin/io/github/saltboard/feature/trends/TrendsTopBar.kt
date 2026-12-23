// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.BarTitle
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.components.BarPeriodLabels
import java.time.YearMonth

/** The two lines of the top bar over the period of [state]. */
internal fun barTitle(state: TrendsUiState): BarTitle = when (state.period) {
    TrendsPeriod.Week ->
        PeriodTitles.weekBar(state.range.start, state.range.endInclusive, state.today)

    TrendsPeriod.Month -> PeriodTitles.monthBar(YearMonth.from(state.range.start), state.today)
}

/** What TalkBack calls the top bar's actions over the period of [state]. */
@Composable
internal fun barLabels(state: TrendsUiState): BarPeriodLabels {
    val period = state.period
    fun spoken(steps: Long): String {
        val range = period.rangeContaining(period.shift(state.range.start, steps))
        return when (period) {
            TrendsPeriod.Week ->
                Format.dateRange(range.start, range.endInclusive, DateSkeleton.DAY_MONTH_LONG)

            TrendsPeriod.Month -> Format.date(range.start, DateSkeleton.MONTH_YEAR)
        }
    }
    return when (period) {
        TrendsPeriod.Week -> BarPeriodLabels(
            openPicker = stringResource(R.string.period_choose_week),
            previous = stringResource(R.string.period_previous_week, spoken(-1)),
            next = stringResource(R.string.period_next_week, spoken(1)),
            goToCurrent = stringResource(R.string.period_go_to_this_week),
        )

        TrendsPeriod.Month -> BarPeriodLabels(
            openPicker = stringResource(R.string.period_choose_month),
            previous = stringResource(R.string.period_previous_month, spoken(-1)),
            next = stringResource(R.string.period_next_month, spoken(1)),
            goToCurrent = stringResource(R.string.period_go_to_this_month),
        )
    }
}
