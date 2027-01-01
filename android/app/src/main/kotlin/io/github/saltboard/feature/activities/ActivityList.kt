// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.SessionRow
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.components.BesideOrBelow
import io.github.saltboard.core.ui.components.CARD_LIST_GAP
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.SaltboardContainedLoadingIndicator
import io.github.saltboard.core.ui.components.SkeletonLine
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.WidePart
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.listText
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.session.ConnectedSessionOffer
import io.github.saltboard.core.ui.session.SessionOffer
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.startCased
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.ClearOfBars
import io.github.saltboard.core.ui.translucent.StuckUnderTopBar
import io.github.saltboard.core.ui.translucent.liftedOntoBar
import io.github.saltboard.core.ui.unbroken
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import java.time.YearMonth

/** What the rows of the list do; an activity and joined sessions open by their newest id. */
internal class ListActions(
    val openActivity: (Long) -> Unit,
    val openJoined: (Long) -> Unit,
    val join: (List<Long>) -> Unit,
    val keepApart: (List<Long>) -> Unit,
)

/**
 * The activities of [state], newest first: the totals of the whole list, then each month with its
 * own under a header that stays while its rows scroll by, and the end of the beach. With
 * translucent bars the header is a part of the top bar while it stays, together with what is
 * between the two, [above] px high.
 */
@Composable
internal fun ActivityList(
    state: ActivitiesUiState,
    listState: LazyListState,
    padding: PaddingValues,
    actions: ListActions,
    above: () -> Int,
) {
    // Short list: the end item grows to the bottom of the viewport, so the beach reaches the bottom
    // edge instead of stopping mid-screen.
    val endMinHeightPx by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            listEndMinHeightPx(
                viewportPx = info.viewportSize.height,
                paddingPx = info.beforeContentPadding + info.afterContentPadding,
                totalItems = info.totalItemsCount,
                firstVisibleIndex = listState.firstVisibleItemIndex,
                visible = info.visibleItemsInfo.map { (it.key == END_KEY) to it.size },
            )
        }
    }
    val density = LocalDensity.current
    val stuck = remember(listState, density) {
        derivedStateOf { stuckMonths(listState.monthHeaders(), listState.top(), above(), density) }
    }
    StuckUnderTopBar(remember(stuck) { derivedStateOf { stuck.value.zone } })
    // Scrolling up, a focused row must not end under the header of its month, which stays on top.
    ClearOfBars(
        stuck = {
            listState.monthHeaders().maxOfOrNull { it.size } ?: 0
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding,
        ) {
            item(key = "summary", contentType = "summary") { Summary(state.facets?.summary) }
            state.sections.forEach { section ->
                month(section, state.facets?.months?.get(section.month), actions) { stuck.value }
            }
            if (state.isLoadingMore) {
                item(key = "loading-more", contentType = "footer") { LoadingMore() }
            }
            // After the last page: the end line and the tonal "end of the beach" (docs/ux-art.md
            // §2).
            if (state.endReached && !state.isLoadingMore) {
                item(key = END_KEY, contentType = "end") {
                    ListEnd(
                        oldest = state.sections.lastOrNull()?.month,
                        filtered = !state.filter.isEmpty,
                        minHeightPx = endMinHeightPx,
                        bleedBottom = padding.calculateBottomPadding(),
                    )
                }
            }
        }
    }
}

/** The headers that the list shows, from the top. */
private fun LazyListState.monthHeaders(): List<HeaderPlace> = layoutInfo.visibleItemsInfo
    .filter { it.contentType == MONTH_HEADER }
    .sortedBy { it.index }
    .map { HeaderPlace(it.index, it.key, it.offset, it.size) }

private fun LazyListState.top() = ListTop(firstVisibleItemIndex, firstVisibleItemScrollOffset)

/**
 * The header and the rows of one month; [stuck] is read while the header is drawn. The keys stay
 * the same when a page, a newer activity or a join comes, so the list keeps its place.
 */
private fun LazyListScope.month(
    section: MonthSection,
    totals: ActivityTotals?,
    actions: ListActions,
    stuck: () -> StuckMonths,
) {
    val key = section.key
    stickyHeader(key = key, contentType = MONTH_HEADER) { _ ->
        MonthHeader(
            section.month,
            totals,
            Modifier.liftedOntoBar(
                solid = MaterialTheme.colorScheme.surface,
                pushedOut = { stuck().pushedOut(key) },
                lifted = { stuck().isLifted(key) },
            ),
        )
    }
    val rows = section.rows
    itemsIndexed(
        rows,
        key = { _, row -> row.key },
        contentType = { _, row -> row.contentType },
    ) { i, row ->
        // An offer touches the rows above and below it, which its line ties together.
        val tied = rows.isOfferBetweenItsRows(i)
        val gap = when {
            tied || rows.isOfferBetweenItsRows(i + 1) -> 0.dp
            i == rows.lastIndex -> SaltboardSpacing.cardGap
            else -> CARD_LIST_GAP
        }
        val gutter = SaltboardSpacing.gutter
        ListRow(row, tied, actions, Modifier.padding(start = gutter, end = gutter, bottom = gap))
    }
}

/** Stable across a join: the row of joined sessions keeps the key of its newest one. */
private val SessionRow.key: Any
    get() = if (this is SessionRow.Offer) "offer-${first.activityId}" else first.activityId

private val SessionRow.contentType: String
    get() = if (this is SessionRow.Offer) "offer" else "row"

/**
 * One [row] of a month: an activity, joined sessions or an offer to join, [tied] to the rows above
 * and below it or, with another sport below it, a card of its own.
 */
@Composable
private fun ListRow(row: SessionRow, tied: Boolean, actions: ListActions, modifier: Modifier) {
    val id = row.first.activityId
    when (row) {
        is SessionRow.Single ->
            ActivityRow(row.first, onClick = { actions.openActivity(id) }, modifier)

        is SessionRow.Joined -> ActivityRow(
            row.total,
            onClick = { actions.openJoined(id) },
            modifier,
            parts = row.parts.size,
            containerId = id,
        )

        is SessionRow.Offer -> if (tied) {
            ConnectedSessionOffer(
                typeKey = row.first.typeKey,
                count = row.ids.size,
                breakSeconds = row.breakSeconds,
                onJoin = { actions.join(row.ids) },
                onKeepApart = { actions.keepApart(row.ids) },
                lineStart = BADGE_MIDDLE,
                modifier = modifier,
            )
        } else {
            SessionOffer(
                typeKey = row.first.typeKey,
                count = row.ids.size,
                breakSeconds = row.breakSeconds,
                onJoin = { actions.join(row.ids) },
                onKeepApart = { actions.keepApart(row.ids) },
                modifier = modifier,
            )
        }
    }
}

/**
 * The totals of the whole list. Until they are known their line stays empty, so the rows do not
 * move when they come.
 */
@Composable
private fun Summary(totals: ActivityTotals?) = Box(
    Modifier.fillMaxWidth().padding(
        start = SaltboardSpacing.gutter,
        end = SaltboardSpacing.gutter,
        top = SaltboardSpacing.xxs,
    ),
) {
    if (totals != null) {
        ActivityTotalsLine(totals)
    } else {
        Text(
            " ",
            Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** "March 2020" in the user's locale, capitalised. */
internal fun monthLabel(month: YearMonth): String =
    startCased(Format.date(month, DateSkeleton.MONTH_YEAR))

/** "December 2026" with "13 activities, 13h 21m": the recorded activities, joined or not. */
@Composable
internal fun MonthHeader(
    month: YearMonth?,
    totals: ActivityTotals?,
    modifier: Modifier = Modifier,
) {
    val title = month?.let(::monthLabel).orEmpty()
    val count = totals?.let {
        pluralStringResource(
            R.plurals.act_filter_summary_count,
            it.count,
            Format.integer(it.count),
        )
    }
    val seconds = totals?.durationS?.takeIf { it > 0.0 }
    val shown = listOfNotNull(count, seconds?.let { unbroken(Format.activityDuration(it)) })
    val spoken = spokenParts(title, count, seconds?.let { spokenActivityDuration(it) })
    BesideOrBelow(
        wide = WidePart.Main,
        gap = SaltboardSpacing.xs,
        main = { WholeWordsText(title, MaterialTheme.typography.titleLarge) },
        aside = {
            if (shown.isNotEmpty()) {
                WholeWordsText(
                    listText(shown),
                    MaterialTheme.typography.bodyMedium.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        modifier = modifier
            // A tap on it stays off the row that lies under it.
            .pointerInput(Unit) {}
            .padding(horizontal = SaltboardSpacing.gutter, vertical = SaltboardSpacing.xs)
            .clearAndSetSemantics {
                heading()
                contentDescription = spoken
            },
    )
}

@Composable
private fun LoadingMore() {
    val label = stringResource(R.string.act_loading_more)
    Box(
        Modifier.fillMaxWidth().padding(SaltboardSpacing.m)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        SaltboardContainedLoadingIndicator()
    }
}

/**
 * The list while its first page loads: the header of a month and rows in the size they will have.
 */
@Composable
internal fun ActivityListSkeleton() {
    val label = loadingText(stringResource(R.string.nav_activities))
    Column(
        Modifier
            .fillMaxWidth()
            // More rows than fit: the last one is cut like that of the list.
            .verticalScroll(rememberScrollState(), enabled = false)
            .padding(horizontal = SaltboardSpacing.gutter)
            .loadingCard(label),
        verticalArrangement = Arrangement.spacedBy(CARD_LIST_GAP),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs)) {
            Text(" ", style = MaterialTheme.typography.bodyMedium)
            SkeletonLine(
                MaterialTheme.colorScheme.surfaceContainerHighest,
                MaterialTheme.typography.titleLarge,
                width = 160.dp,
            )
        }
        repeat(SKELETON_ROWS) {
            CardSkeleton(label, SaltboardTheme.topics.neutral, lines = 0) {
                ActivityRow(UsualActivity, onClick = null)
            }
        }
    }
}

/** The content type of the month headers, which stay on top of the list. */
private const val MONTH_HEADER = "header"
private const val SKELETON_ROWS = 7

/** Usual values, for the size of a loading row. */
private val UsualActivity = ActivityListItem(
    activityId = 0,
    activityType = ActivityType(typeKey = "running"),
    startTimeLocal = "2026-01-10 12:00:00",
    duration = 3_600.0,
    distance = 10_000.0,
    averageSpeed = 2.8,
)

/** Key of the end-of-list item (its height is left out of [listEndMinHeightPx]'s sum). */
private const val END_KEY = "end"
