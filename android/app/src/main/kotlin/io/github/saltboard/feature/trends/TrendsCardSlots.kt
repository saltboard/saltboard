// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.components.FailedCard
import io.github.saltboard.core.ui.components.loadingCard
import java.time.LocalDate

/**
 * The Week/Month cards that keep their frame: each shows its own skeleton ([loadingLabel] for
 * TalkBack) while the [inputs] it reads are loading, and its own failure ("Couldn't load
 * ‹[title]›" with Retry) when one of them failed with nothing cached (android/docs/architecture.md
 * section 3 "Per-card loading").
 */
internal enum class TrendsCardKind(
    val inputs: List<TrendsInput>,
    @StringRes val title: Int,
    @StringRes val loadingLabel: Int,
    /** The metric card's skeleton lines; null for the totals and the calendar. */
    val shape: CardShape? = null,
) {
    Totals(
        listOf(TrendsInput.Days, TrendsInput.Activities),
        R.string.trends_totals_title,
        R.string.trends_loading_totals,
    ),
    Calendar(
        listOf(TrendsInput.Days, TrendsInput.Activities),
        R.string.trends_calendar_title,
        R.string.trends_loading_calendar,
    ),
    Steps(
        listOf(TrendsInput.Days),
        R.string.metric_steps,
        R.string.trends_loading_steps,
        CardShape.Steps,
    ),
    Sleep(
        listOf(TrendsInput.Sleep),
        R.string.trends_sleep_title,
        R.string.trends_loading_sleep,
        CardShape.Sleep,
    ),
    RestingHr(
        listOf(TrendsInput.Days),
        R.string.metric_resting_hr,
        R.string.trends_loading_resting_hr,
        CardShape.RestingHr,
    ),
    Hrv(
        listOf(TrendsInput.Hrv),
        R.string.trends_hrv_title,
        R.string.trends_loading_hrv,
        CardShape.Hrv,
    ),
    BodyBattery(
        listOf(TrendsInput.Days),
        R.string.metric_body_battery,
        R.string.trends_loading_body_battery,
        CardShape.BodyBattery,
    ),
    Stress(
        listOf(TrendsInput.Days),
        R.string.metric_stress,
        R.string.trends_loading_stress,
        CardShape.Stress,
    ),
    ;

    /** The totals and the calendar draw an empty frame for an empty period. */
    val hasEmptyFrame: Boolean get() = this == Totals || this == Calendar
}

/**
 * True when one of [kind]'s parts failed with nothing cached: what the card would show is
 * unknown, so it shows its failure instead of zeros or "no readings" (#144). The totals and the
 * calendar fail as a whole only when the daily summaries failed; a failed activities part alone
 * marks only its own tile or dots.
 */
internal fun TrendsSummary.cardFailed(kind: TrendsCardKind): Boolean = when (kind) {
    TrendsCardKind.Totals, TrendsCardKind.Calendar -> failed.any(TrendsInput.Days)
    else -> kind.inputs.any { failed.any(it) }
}

/**
 * True when [kind] is left out of the page: the hint card already says the whole period could
 * not be loaded ([unreachable], offline, failed or rate limited with nothing to show) and [kind]
 * has only a failure of its own to add, as Today does with its failed sections.
 */
internal fun TrendsSummary.leftOut(kind: TrendsCardKind, unreachable: Boolean): Boolean =
    unreachable && kind.inputs.any { failed.any(it) }

/**
 * True when a card below the fold that reads [input] (activity types, Fitness, Weight) shows its
 * failure: [input] failed, the hint card does not already say the period could not be loaded
 * ([unreachable]), and an empty period has settled ([TrendsSummary.hintReady]), so no "Couldn't
 * load" flashes before a hint card that leaves it out, as [showsSkeleton] does for the slots.
 */
internal fun TrendsSummary.showsFailure(input: TrendsInput, unreachable: Boolean): Boolean =
    failed.any(input) && !unreachable && (hintReady || !isEmpty)

/**
 * True while [kind] shows its skeleton: its own parts are loading, or it would draw the empty
 * frame of an empty period ([TrendsSummary.isEmpty]) or its own failure before the parts that
 * decide emptiness have settled ([TrendsSummary.hintReady]): a part still loading may bring data,
 * and a period that turns out unreachable shows the hint card instead of the failed cards.
 */
internal fun TrendsSummary.showsSkeleton(kind: TrendsCardKind): Boolean =
    kind.inputs.any { it in pending } ||
        (isEmpty && !hintReady && (kind.hasEmptyFrame || kind.inputs.any { failed.any(it) }))

/**
 * The card of [kind] for [summary]: its skeleton while it loads ([showsSkeleton]), its failure
 * with [onRetry] when its part failed ([cardFailed]), else the card or its empty frame. [isCurrent]
 * adds "Today so far" under an empty steps chart; a Month calendar day opens [onOpenDay].
 */
@Composable
internal fun TrendsCardSlot(
    kind: TrendsCardKind,
    summary: TrendsSummary,
    isCurrent: Boolean,
    onOpenDay: (LocalDate) -> Unit,
    onRetry: () -> Unit = {},
) {
    if (summary.showsSkeleton(kind)) {
        TrendsCardSkeleton(kind, summary)
        return
    }
    if (summary.cardFailed(kind)) {
        FailedTrendsCard(kind, summary, onRetry)
    } else {
        TrendsCard(kind, summary, isCurrent, onOpenDay)
    }
}

/**
 * The card of [kind] whose part failed: "Couldn't load ‹card›" with [onRetry]; the totals keep
 * their frame while the activities still have a tile to show.
 */
@Composable
private fun FailedTrendsCard(kind: TrendsCardKind, summary: TrendsSummary, onRetry: () -> Unit) {
    if (kind == TrendsCardKind.Totals && !summary.failed.any(TrendsInput.Activities)) {
        TotalsFrameCard(summary)
    } else {
        FailedCard(stringResource(kind.title), onRetry)
    }
}

/** The card of [kind] with its data, or its empty frame. */
@Composable
private fun TrendsCard(
    kind: TrendsCardKind,
    summary: TrendsSummary,
    isCurrent: Boolean,
    onOpenDay: (LocalDate) -> Unit,
) {
    val empty = summary.isEmpty
    when (kind) {
        TrendsCardKind.Totals -> if (summary.hasTotalsTiles) {
            TotalsCard(summary)
        } else {
            TotalsFrameCard(summary)
        }

        TrendsCardKind.Calendar -> HeatGridCard(
            summary,
            onOpenDay,
            showEmpty = empty || summary.failed.any(TrendsInput.Activities),
        )

        TrendsCardKind.Steps -> if (summary.steps.dailyAverage == null) {
            EmptyStepsCard(summary, isCurrent)
        } else {
            StepsCard(summary)
        }

        TrendsCardKind.Sleep -> if (summary.sleep.hasData) {
            SleepCard(summary)
        } else {
            EmptySleepCard(isCurrent)
        }

        TrendsCardKind.RestingHr -> RestingHrCard(summary)

        TrendsCardKind.Hrv -> HrvCard(summary)

        TrendsCardKind.BodyBattery -> BodyBatteryCard(summary)

        TrendsCardKind.Stress -> StressCard(summary)
    }
}

/** The skeleton of [kind], one TalkBack node ("Loading sleep"). */
@Composable
private fun TrendsCardSkeleton(kind: TrendsCardKind, summary: TrendsSummary) {
    val modifier = Modifier.loadingCard(stringResource(kind.loadingLabel))
    val shape = kind.shape
    when {
        shape != null -> TrendCardSkeleton(
            shape.fitting(summary),
            summary.previousReference(),
            modifier,
        )

        kind == TrendsCardKind.Totals -> TotalsSkeleton(summary, modifier)

        else -> CalendarSkeleton(summary.days, modifier)
    }
}
