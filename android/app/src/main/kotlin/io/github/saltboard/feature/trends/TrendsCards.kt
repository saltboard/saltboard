// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.components.FailedCard
import io.github.saltboard.core.ui.components.WeightRow
import java.time.LocalDate

/**
 * The cards of a period in their order (docs/ux-trends.md section 1), each an item of the page's
 * list with its [key] (the `scroll_to` names of android/docs/qa-screenshots.md) and the [inputs] it
 * reads. A card shows its own skeleton while they load and its own failure when they failed with
 * nothing cached (android/docs/architecture.md section 3 "Per-card loading").
 */
internal enum class TrendsCard(val key: String, val inputs: List<TrendsInput>) {
    Steps("steps", listOf(TrendsInput.Days)),
    OnFoot("on-foot", listOf(TrendsInput.Days)),
    Effort("effort", listOf(TrendsInput.Days, TrendsInput.Activities)),

    /** It reads the period before too, and is built once all of its parts have settled. */
    Compared("compared", emptyList()),
    Sports("sports", listOf(TrendsInput.Activities)),
    Sleep("sleep", listOf(TrendsInput.Sleep)),
    Heart("heart", listOf(TrendsInput.Days, TrendsInput.Hrv)),
    Energy("energy", listOf(TrendsInput.Days)),
    Weight("weight", listOf(TrendsInput.Weight)),
}

/**
 * True while what reads [input] shows its skeleton: the part is loading, or the period looks empty
 * before the parts that decide it have settled ([TrendsSummary.hintReady]): one still loading may
 * bring data, and a period that turns out unreachable shows the hint card instead of failed cards.
 */
internal fun TrendsSummary.showsSkeleton(input: TrendsInput): Boolean =
    input in pending || (isEmpty && !hintReady)

/**
 * Whether [card] has a place in the list. Under a hint card that says the period could not be
 * loaded ([unreachable]) a card whose part failed has only a failure of its own to add, so it is
 * left out.
 */
internal fun TrendsSummary.shows(card: TrendsCard, unreachable: Boolean): Boolean {
    if (unreachable && card.inputs.any { failed.any(it) }) return false
    return when (card) {
        TrendsCard.Compared -> changes != null || changesPending

        TrendsCard.Sports ->
            showsSkeleton(TrendsInput.Activities) || failed.any(TrendsInput.Activities) ||
                activities.byType.isNotEmpty()

        // No skeleton: most weeks have no weigh-in, and a row that goes again is worse than one
        // that comes.
        TrendsCard.Weight -> weight != null || (failed.any(TrendsInput.Weight) && hintReady)

        else -> true
    }
}

/** What the cards of a page do besides opening metrics and activities. */
internal class TrendsCardActions(val onOpenDay: (LocalDate) -> Unit, val onRetry: () -> Unit)

/** [card] of [summary]: its skeleton, its failure with Retry, or its data. */
@Composable
internal fun TrendsCardOf(
    card: TrendsCard,
    summary: TrendsSummary,
    actions: TrendsCardActions,
    modifier: Modifier = Modifier,
) {
    when (card) {
        TrendsCard.Steps -> OneCard(
            summary,
            TrendsInput.Days,
            R.string.today_steps_title,
            actions,
            modifier,
            skeleton = { StepsHeroSkeleton(summary, it) },
        ) { StepsHero(summary, actions.onOpenDay, it) }

        TrendsCard.OnFoot -> SumTiles(TileRow.MovedAndBurned, summary, modifier)

        TrendsCard.Effort -> SumTiles(TileRow.Effort, summary, modifier)

        TrendsCard.Compared -> when (val changes = summary.changes) {
            null -> CompareCardSkeleton(summary, modifier)
            else -> CompareCard(changes, summary, modifier)
        }

        TrendsCard.Sports -> OneCard(
            summary,
            TrendsInput.Activities,
            R.string.trends_sports,
            actions,
            modifier,
            skeleton = { SportsCardSkeleton(summary, it) },
        ) { SportsCard(summary.activities, it) }

        TrendsCard.Sleep -> OneCard(
            summary,
            TrendsInput.Sleep,
            R.string.today_sleep_title,
            actions,
            modifier,
            skeleton = { SleepCardSkeleton(summary, it) },
        ) { SleepCard(summary, it) }

        TrendsCard.Heart -> RecoveryTiles(RecoveryRow.Heart, summary, modifier)

        TrendsCard.Energy -> RecoveryTiles(RecoveryRow.Energy, summary, modifier)

        TrendsCard.Weight -> {
            val weight = summary.weight
            val open = LocalOpenMetric.current
            if (weight == null) {
                Box(modifier) {
                    FailedCard(stringResource(R.string.today_weight_title), actions.onRetry)
                }
            } else {
                val onOpen = { open?.invoke(DetailMetric.Weight) ?: Unit }
                WeightRow(weight, summary.today, onOpen, modifier)
            }
        }
    }
}

/** A card with one part of its own, [input]; [title] names it when it could not be loaded. */
@Composable
private fun OneCard(
    summary: TrendsSummary,
    input: TrendsInput,
    @StringRes title: Int,
    actions: TrendsCardActions,
    modifier: Modifier,
    skeleton: @Composable (Modifier) -> Unit,
    card: @Composable (Modifier) -> Unit,
) {
    when {
        summary.showsSkeleton(input) -> skeleton(modifier)

        summary.failed.any(input) -> Box(modifier) {
            FailedCard(stringResource(title), actions.onRetry)
        }

        else -> card(modifier)
    }
}
