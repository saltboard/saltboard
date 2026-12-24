// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.PeriodKind
import java.time.LocalDate

/**
 * The period a screen shows and the ways to another one, for [SaltboardMainTopBar]
 * (docs/ux-period-navigation.md section 1).
 *
 * @property order orders periods for the title's animation: an older one is smaller (its first
 *   epoch day).
 * @property kinds what the title can name on this screen, so the bar knows how wide it can get;
 *   empty when the title does not change with the period (a metric).
 * @property isCurrent today, this week or this month: there is nothing to go back to.
 */
class BarPeriod(
    val order: Long,
    val isCurrent: Boolean,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val labels: BarPeriodLabels,
    val actions: BarPeriodActions,
    val kinds: List<PeriodKind> = emptyList(),
)

/** What the bar's title and buttons do. */
class BarPeriodActions(
    val onOpenPicker: () -> Unit,
    val onPrevious: () -> Unit,
    val onNext: () -> Unit,
    val onGoToCurrent: () -> Unit,
)

/**
 * What TalkBack calls the bar's actions for one kind of period (day, week or month); [previous] and
 * [next] name the period they go to.
 */
data class BarPeriodLabels(
    val openPicker: String,
    val previous: String,
    val next: String,
    val goToCurrent: String,
)

/** The [BarPeriodLabels] of a screen that shows the day [date]. */
@Composable
fun dayBarLabels(date: LocalDate): BarPeriodLabels {
    fun spoken(day: LocalDate) = Format.date(day, DateSkeleton.WEEKDAY_DAY_MONTH_LONG)
    return BarPeriodLabels(
        openPicker = stringResource(R.string.period_choose_day),
        previous = stringResource(R.string.period_previous_day, spoken(date.minusDays(1))),
        next = stringResource(R.string.period_next_day, spoken(date.plusDays(1))),
        goToCurrent = stringResource(R.string.period_go_to_today),
    )
}
