// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import io.github.saltboard.R
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.SourceStatus
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.FailedCard
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.rememberSourceStatus
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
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
        contentPadding = PaddingValues(SaltboardSpacing.gutter).withTranslucentChrome(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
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
                    isCurrent = state.isCurrent,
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
 * @property isCurrent the current period: "Today so far" under an empty steps chart.
 * @property hintCard the hint card when the whole period has no data, else null.
 * @property unreachable the hint card says the period could not be loaded (offline, failed or
 *   rate limited): the cards whose parts failed are left out under it (#144).
 */
private class TrendsPageContext(
    val actions: TrendsPageActions,
    val sourceStatus: SourceStatus?,
    val isCurrent: Boolean,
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
 * The period's cards. With a hint card (the whole period has no data) the hint sits under the
 * head and the totals, steps, sleep and recovery cards keep their frames with 0 and "—"
 * (docs/ux-empty-states.md section 5). A card whose part failed shows "Couldn't load" with Retry,
 * or is left out under a hint card that says the period could not be loaded ([TrendsPageContext]).
 */
private fun LazyListScope.trendsContent(
    summary: TrendsSummary,
    page: TrendsPageContext,
    showWeight: Boolean = true,
) {
    val hintCard = page.hintCard
    headItems(page.sourceStatus, summary.period, page.actions)
    // The hint card already explains an empty period; the note would repeat it.
    // The note waits until the parts that can fail have settled: it never flashes mid-load.
    if (summary.failed.any && summary.hintReady && hintCard == null) partialNoteItem()
    if (hintCard != null) item(key = "hint") { hintCard() }
    // Each card shows its own skeleton until its own parts arrive (architecture.md section 3).
    // The insights keep their slot with a skeleton until their parts settle and leave it with a
    // size animation when there is none, so the cards below never jump.
    insightsItem(summary)
    cardSlotItems(summary, page)
    // The activity types, Fitness and Weight cards (below the fold) appear once loaded or failed.
    for (card in BelowTheFold.entries) {
        if (card == BelowTheFold.Weight && !showWeight) continue
        when {
            !summary.failed.any(card.input) -> item(key = card.key) { card.Content(summary) }

            summary.showsFailure(card.input, page.unreachable) -> item(key = card.key) {
                FailedCard(stringResource(card.title), page.actions.onRefresh)
            }
        }
    }
    item(key = "footer") {
        Text(
            stringResource(R.string.trends_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(vertical = SaltboardSpacing.s),
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * The cards that keep their frame ([TrendsCardKind]), each in its slot, but for the ones left out
 * under a hint card that says the period could not be loaded ([TrendsSummary.leftOut]).
 */
private fun LazyListScope.cardSlotItems(summary: TrendsSummary, page: TrendsPageContext) {
    val shown = TrendsCardKind.entries.filter {
        (it != TrendsCardKind.Calendar || summary.period == TrendsPeriod.Month) &&
            !summary.leftOut(it, page.unreachable)
    }
    for (kind in shown) {
        // The recovery cards always keep their frames: "—" + "no readings this week" when empty.
        if (kind == shown.firstOrNull { it in RECOVERY_CARDS }) {
            item(key = "recovery-title") {
                SectionTitle(stringResource(R.string.trends_recovery_title))
            }
        }
        item(key = kind.name) {
            TrendsCardSlot(
                kind,
                summary,
                page.isCurrent,
                page.actions.onOpenDay,
                page.actions.onRefresh,
            )
        }
    }
}

/**
 * The cards below the fold, each reading one [input]: drawn once it has data, "Couldn't load
 * ‹[title]›" when it failed.
 */
private enum class BelowTheFold(
    val key: String,
    val input: TrendsInput,
    @StringRes val title: Int,
) {
    Types("types", TrendsInput.Activities, R.string.trends_activities_title),
    Fitness("fitness", TrendsInput.MaxMetrics, R.string.fitness_card_title),
    Weight("weight", TrendsInput.Weight, R.string.trends_weight_title),
    ;

    /** The card of [summary]; nothing until it has data. */
    @Composable
    fun Content(summary: TrendsSummary) {
        when (this) {
            Types -> ActivityTypesCard(summary)
            Fitness -> summary.fitness?.let { TrendsFitnessCard(it) }
            Weight -> WeightCard(summary)
        }
    }
}

/** The recovery cards, in their order on the page. */
private val RECOVERY_CARDS = listOf(
    TrendsCardKind.RestingHr,
    TrendsCardKind.Hrv,
    TrendsCardKind.BodyBattery,
    TrendsCardKind.Stress,
)

/**
 * The "partial data" note; it fades in and the cards below move down smoothly.
 */
private fun LazyListScope.partialNoteItem() {
    item(key = "partial") {
        val motion = MaterialTheme.motionScheme
        PartialNote(
            Modifier.animateItem(
                fadeInSpec = motion.defaultEffectsSpec(),
                placementSpec = motion.defaultSpatialSpec(),
                fadeOutSpec = motion.defaultEffectsSpec(),
            ),
        )
    }
}

/**
 * The insights slot while its parts load or when there is an insight; an empty slot leaves with
 * a fade while the cards below move up smoothly.
 */
private fun LazyListScope.insightsItem(summary: TrendsSummary) {
    if (!summary.insightsPending && summary.insights.isEmpty()) return
    item(key = "insights") {
        val motion = MaterialTheme.motionScheme
        InsightsSlot(
            summary,
            Modifier.animateItem(
                fadeInSpec = motion.defaultEffectsSpec(),
                placementSpec = motion.defaultSpatialSpec(),
                fadeOutSpec = motion.defaultEffectsSpec(),
            ),
        )
    }
}

/**
 * The insights card, or its skeleton ("Loading insights") while its parts load; a change of
 * height animates, so the cards below move smoothly.
 */
@Composable
private fun InsightsSlot(summary: TrendsSummary, modifier: Modifier) {
    val size = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    Box(modifier.animateContentSize(size)) {
        if (summary.insightsPending) {
            InsightsSkeleton(Modifier.loadingCard(stringResource(R.string.trends_loading_insights)))
        } else {
            InsightsCard(summary.insights)
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = SaltboardSpacing.s).semantics { heading() },
    )
}

@Composable
private fun PartialNote(modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.trends_partial),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth(),
    )
}
