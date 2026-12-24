// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.SourceStatus
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.components.CARD_LIST_GAP
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.DisclaimerLine
import io.github.saltboard.core.ui.components.cardListPadding
import io.github.saltboard.core.ui.components.moving
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.rememberSourceStatus
import java.time.LocalDate

/**
 * What a page of Trends asks of its screen.
 *
 * @property onRefresh a tap on the attribution line, or a Retry.
 * @property onCurrent "Go to this week" on the hint card of an older period.
 * @property onLength another length was chosen.
 * @property onOpenDay a day of the Month calendar was tapped.
 */
internal class TrendsPageActions(
    val onRefresh: () -> Unit,
    val onCurrent: () -> Unit,
    val onLength: (TrendsPeriod) -> Unit,
    val onOpenDay: (LocalDate) -> Unit,
)

/**
 * One period of Trends: the attribution line, the length choice, then the period's cards. The page
 * on screen records the reader's place in [scrollMemory]; the preview of a neighbour has none.
 */
@Composable
internal fun TrendsPage(
    state: TrendsUiState,
    listState: LazyListState,
    actions: TrendsPageActions,
    scrollMemory: PagedScrollMemory? = null,
) {
    val summary = state.content.data
    val context = LocalContext.current
    // Never an empty screen (docs/ux-empty-states.md section 5): a period without data keeps its
    // cards' frames with one hint card on top.
    val hint = PeriodHint.of(state)
    val hintCard: (@Composable () -> Unit)? = hint?.let {
        {
            PeriodHintCard(
                hint = it,
                period = state.period,
                range = state.range,
                today = state.today,
                rateLimitedUntilMillis = state.rateLimitedUntilMillis.takeIf { t -> t > 0 },
                onOpenGarminConnect = { openGarminConnectApp(context) },
                onRetry = actions.onRefresh,
                onCurrent = actions.onCurrent,
            )
        }
    }
    // Until the period's summary exists (the cards' skeletons, or the hint alone) the page has its
    // own list state, so the page's state keeps the reader's place until the cards arrive.
    val shownState = if (summary == null) rememberLoadingListState(listState) else listState
    val showWeight = LocalShowWeight.current
    if (summary != null) scrollMemory?.TrackPosition(listState)
    val status = rememberSourceStatus(
        state.shownUpdatedAtMillis,
        state.offline,
        refreshing = state.content.isRefreshing,
    )
    // Nothing of the period has arrived: every card shows its own skeleton (no generic page).
    val loading = remember(state.period, state.range, state.today) {
        TrendsAggregator.loading(state.period, state.range, state.today)
    }
    LazyColumn(
        state = shownState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = cardListPadding(),
        verticalArrangement = Arrangement.spacedBy(CARD_LIST_GAP),
    ) {
        when {
            summary == null && hintCard != null -> {
                headItems(status = null, state.period, actions)
                item(key = "hint") { hintCard() }
            }

            else -> trendsContent(
                summary ?: loading,
                TrendsPageContext(
                    actions = actions,
                    // The hint card explains a period that could not be loaded, and nothing is
                    // known about data that has not arrived.
                    sourceStatus = status
                        .takeUnless { summary == null || hint?.isError == true },
                    hintCard = hintCard,
                    unreachable = hint?.isError == true,
                ),
                showWeight = showWeight,
            )
        }
    }
}

/**
 * The list state of a page that has no cards yet. It starts at the top, or where [page] stands while
 * the length choice is in view there, so the choice stays under the finger that changed it.
 */
@Composable
private fun rememberLoadingListState(page: LazyListState): LazyListState = remember {
    val index = page.firstVisibleItemIndex
    if (index <= LENGTH_INDEX) {
        LazyListState(index, page.firstVisibleItemScrollOffset)
    } else {
        LazyListState()
    }
}

/**
 * What a page shows around its cards and what its cards do.
 *
 * @property sourceStatus what the attribution line says about the data next to its source.
 * @property hintCard the hint card when the whole period has no data, else null.
 * @property unreachable the hint card says the period could not be loaded (offline, failed or
 *   rate limited): the cards whose parts failed are left out under it (#144).
 */
private class TrendsPageContext(
    val actions: TrendsPageActions,
    val sourceStatus: SourceStatus?,
    val hintCard: (@Composable () -> Unit)?,
    val unreachable: Boolean,
)

/** Where the length choice stands in the list ([headItems]). */
private const val LENGTH_INDEX = 1

/**
 * The head of every page, in every state: the attribution line right under the title, the notes of
 * the period below it, so it never moves (Garmin API Brand Guidelines, #191), and the length
 * choice, which therefore stands in one place too.
 */
private fun LazyListScope.headItems(
    status: SourceStatus?,
    length: TrendsPeriod,
    actions: TrendsPageActions,
) {
    item(key = "source") { DataSourceLine(status, actions.onRefresh) }
    item(key = "length") { TrendsLengthChoice(length, actions.onLength) }
}

/**
 * The period's cards. With a hint card (the whole period has no data) the hint sits under the head
 * and the cards keep their frames with "—" and the reason (docs/ux-empty-states.md section 5). A card
 * whose part failed says so, or is left out under a hint card that says the period could not be
 * loaded ([TrendsSummary.shows]).
 */
private fun LazyListScope.trendsContent(
    summary: TrendsSummary,
    page: TrendsPageContext,
    showWeight: Boolean,
) {
    val hintCard = page.hintCard
    headItems(page.sourceStatus, summary.period, page.actions)
    // The hint card already explains an empty period; the note would repeat it.
    // The note waits until the parts that can fail have settled: it never flashes mid-load.
    if (summary.failed.any && summary.hintReady && hintCard == null) {
        item(key = "partial") { PartialNote(Modifier.moving(this)) }
    }
    if (hintCard != null) item(key = "hint") { hintCard() }
    val actions = TrendsCardActions(page.actions.onOpenDay, page.actions.onRefresh)
    val cards = TrendsCard.entries.filter {
        (it != TrendsCard.Weight || showWeight) && summary.shows(it, page.unreachable)
    }
    for (card in cards) {
        item(key = card.key, contentType = card) {
            TrendsCardOf(card, summary, actions, Modifier.moving(this))
        }
    }
    item(key = "disclaimer") { DisclaimerLine() }
}

@Composable
private fun PartialNote(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.trends_partial),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth(),
    )
}
