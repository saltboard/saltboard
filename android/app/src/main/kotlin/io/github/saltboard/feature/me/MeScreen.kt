// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.art.MeFilledIcon
import io.github.saltboard.core.ui.components.CARD_LIST_GAP
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.DisclaimerLine
import io.github.saltboard.core.ui.components.PICTURE_SIZE
import io.github.saltboard.core.ui.components.QuietLink
import io.github.saltboard.core.ui.components.RefreshMessages
import io.github.saltboard.core.ui.components.SaltboardHintActionButton
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardMainTopBar
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRateLimitedHintCard
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardRetryIcon
import io.github.saltboard.core.ui.components.WeightRow
import io.github.saltboard.core.ui.components.cardListPadding
import io.github.saltboard.core.ui.components.cardSection
import io.github.saltboard.core.ui.components.moving
import io.github.saltboard.core.ui.components.rememberTopBarScroll
import io.github.saltboard.core.ui.components.showBar
import io.github.saltboard.core.ui.rememberSourceStatus
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.di.saltboardViewModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What the cards of Me open, and [near] when one of those further down comes into view. */
internal class MeActions(
    val open: (DetailMetric, DetailRange) -> Unit,
    val allMetrics: () -> Unit,
    val openSport: (ActivityGroup) -> Unit,
    val refresh: () -> Unit,
    val near: (MeCard) -> Unit = {},
)

/**
 * ME (docs/ux-me.md): how the person is doing over the years. VO2max with its chart, fitness age
 * and resting heart rate, what the last weeks changed, what lies below a reference, the last month
 * among the person's own, the weight, the way to every metric, the sports of earlier times, and in
 * the first weeks what the watch still has to learn. The settings and the build's channel are in its top bar, and only
 * there. Tapping the selected tab again ([reselectSignal] changes) scrolls to the top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MeScreen(
    onOpenSettings: () -> Unit,
    onOpenAllMetrics: () -> Unit,
    onOpenMetric: (DetailMetric, LocalDate, DetailRange) -> Unit,
    onOpenSport: (ActivityGroup) -> Unit,
    reselectSignal: Int = 0,
) {
    val viewModel = saltboardViewModel {
        val index = it.activityIndex
        MeViewModel(
            it.repository,
            MePast(it.vo2HistoryDepth) {
                index.load()
                index.index.value
            },
            clock = it.clock,
            prefetcher = it.prefetcher,
            compute = it.dispatchers.compute,
            showWeight = it.preferences.showWeight,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    VisibilityEffect(onVisible = viewModel::onVisible, onHidden = viewModel::onHidden)
    val listState = rememberLazyListState()
    val topBarScroll = rememberTopBarScroll()
    ReselectEffect(reselectSignal, listState, topBarScroll)
    MeScreenContent(
        state = state,
        listState = listState,
        topBarScroll = topBarScroll,
        actions = MeActions(
            open = { metric, range -> onOpenMetric(metric, state.today, range) },
            allMetrics = onOpenAllMetrics,
            openSport = onOpenSport,
            refresh = viewModel::refresh,
            near = viewModel::onNear,
        ),
        onOpenSettings = onOpenSettings,
    )
}

/** A tap on the selected tab: back to the top. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReselectEffect(
    signal: Int,
    listState: LazyListState,
    topBarScroll: TopAppBarScrollBehavior?,
) {
    // Only react to taps made while this screen is shown (the counter survives tab switches).
    var handled by rememberSaveable { mutableIntStateOf(signal) }
    LaunchedEffect(signal) {
        if (signal == handled) return@LaunchedEffect
        handled = signal
        topBarScroll?.showBar()
        listState.animateScrollToItem(0)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MeScreenContent(
    state: MeUiState,
    listState: LazyListState,
    topBarScroll: TopAppBarScrollBehavior?,
    actions: MeActions,
    onOpenSettings: () -> Unit,
) {
    val snackbar = remember { SnackbarHostState() }
    val unreachable = state.model.unreachable
    RefreshMessages(
        error = state.error,
        offline = state.offline,
        explained = unreachable != null,
        snackbar = snackbar,
        onRetry = actions.refresh,
    )
    Scaffold(
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardMainTopBar(
                title = stringResource(R.string.nav_me),
                subtitle = state.model.since?.let { sinceText(it, state.today) },
                picture = { Person() },
                onSettings = onOpenSettings,
                scroll = topBarScroll,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            SaltboardPullToRefreshBox(
                isRefreshing = state.isRefreshing && state.isUserRefresh,
                onRefresh = actions.refresh,
                modifier = Modifier.fillMaxSize(),
                topBarScroll = topBarScroll,
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = cardListPadding(),
                    verticalArrangement = Arrangement.spacedBy(CARD_LIST_GAP),
                ) {
                    item(key = "source") {
                        val status = rememberSourceStatus(
                            state.updatedAtMillis,
                            state.offline,
                            refreshing = state.isRefreshing,
                        )
                        DataSourceLine(status.takeIf { unreachable == null }, actions.refresh)
                    }
                    if (unreachable == null) {
                        cards(state, actions)
                    } else {
                        item(key = "hint") {
                            UnreachableCard(
                                unreachable,
                                state.rateLimitedUntilMillis.takeIf { it > 0 },
                                actions.refresh,
                                Modifier.moving(this),
                            )
                        }
                    }
                    item(key = "all-metrics") {
                        QuietLink(
                            Icons.AutoMirrored.Rounded.TrendingUp,
                            stringResource(R.string.me_all_metrics),
                            stringResource(R.string.me_all_metrics_detail),
                            actions.allMetrics,
                            Modifier.moving(this),
                        )
                    }
                    if (state.model.pastSports.isNotEmpty()) {
                        item(key = "not-recently") {
                            PastSportsRows(
                                state.model.pastSports,
                                actions.openSport,
                                Modifier.moving(this),
                            )
                        }
                    }
                    item(key = "disclaimer") { DisclaimerLine(Modifier.moving(this)) }
                }
            }
            // A pull shows its own indicator.
            SaltboardRefreshBar(
                visible = state.isRefreshing && !state.isUserRefresh,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}

/** The cards in the fixed order of docs/ux-me.md section 2. */
private fun LazyListScope.cards(state: MeUiState, actions: MeActions) {
    val model = state.model
    cardSection(
        "hero",
        model.hero,
        R.string.fitness_vo2max,
        actions.refresh,
        loading = { HeroSkeleton(it) },
    ) { hero, modifier ->
        when (hero) {
            is Vo2Hero -> Vo2Card(hero, state.today, actions.open, modifier)
            is StepsHero -> StepsHeroCard(hero.steps, actions.open, modifier)
        }
    }
    tiles(model, actions)
    model.learning?.let { learning ->
        item(key = "learning") { LearningCard(learning, Modifier.moving(this)) }
    }
    cardSection(
        "changes",
        model.changes,
        R.string.me_changes_title,
        actions.refresh,
        loading = { modifier ->
            InView(MeCard.Changes, actions)
            MeChangesSkeleton(modifier)
        },
    ) { changes, modifier ->
        InView(MeCard.Changes, actions)
        MeChangesCard(changes, actions.open, modifier)
    }
    if (model.belowReference.isNotEmpty()) {
        item(key = "reference") {
            BelowReferenceCard(model.belowReference, actions.open, Modifier.moving(this))
        }
    }
    cardSection(
        "own-months",
        model.ownMonths,
        R.string.me_months_title,
        actions.refresh,
        loading = { modifier ->
            InView(MeCard.OwnMonths, actions)
            OwnMonthsSkeleton(modifier)
        },
    ) { months, modifier ->
        InView(MeCard.OwnMonths, actions)
        OwnMonthsCard(months, modifier)
    }
    cardSection(
        "weight",
        model.weight,
        R.string.today_weight_title,
        actions.refresh,
    ) { weight, modifier ->
        val open = { actions.open(DetailMetric.Weight, DetailRange.D30) }
        WeightRow(weight, state.today, open, modifier)
    }
}

/**
 * Says that [card] is composed: the list does that for the cards in the window and, while it is
 * scrolled, for the next one.
 */
@Composable
private fun InView(card: MeCard, actions: MeActions) {
    LaunchedEffect(card) { actions.near(card) }
}

/** The person: a glyph on the colour of the sea. */
@Composable
private fun Person() {
    val water = SaltboardTheme.topics.of(Topic.Water).block
    Box(
        Modifier.size(PICTURE_SIZE).clip(SaltboardCorners.Circle).background(water.container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            MeFilledIcon,
            contentDescription = null,
            tint = water.content,
            modifier = Modifier.size(24.dp),
        )
    }
}

/** "Since May 2022"; a start in the last weeks names its day: "Since December 8". */
@Composable
private fun sinceText(start: LocalDate, today: LocalDate): String {
    val recent = ChronoUnit.DAYS.between(start, today) <= DAY_NAMED_DAYS
    return if (recent) {
        stringResource(R.string.me_since_day, Format.date(start, DateSkeleton.DAY_MONTH_LONG))
    } else {
        stringResource(R.string.me_since_month, Format.monthYearInText(start))
    }
}

/** Nothing could be loaded and nothing is on the phone: why, and the one Retry of the page. */
@Composable
private fun UnreachableCard(
    error: GarminException,
    rateLimitedUntilMillis: Long?,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    val offline = error is GarminException.Network
    if (error is GarminException.RateLimited) {
        SaltboardRateLimitedHintCard(rateLimitedUntilMillis, onRetry, modifier)
        return
    }
    SaltboardHintCard(
        title = stringResource(
            if (offline) R.string.hint_offline_title else R.string.hint_failed_title,
        ),
        body = stringResource(
            if (offline) R.string.hint_offline_body_me else R.string.hint_failed_body,
        ),
        icon = if (offline) Icons.Outlined.CloudOff else Icons.Outlined.ErrorOutline,
        tone = SaltboardHintTone.Neutral,
        modifier = modifier,
    ) {
        SaltboardHintActionButton(
            stringResource(R.string.action_retry),
            onRetry,
            icon = SaltboardRetryIcon,
        )
    }
}

/** A start this many days back or less names its day. */
private const val DAY_NAMED_DAYS = 90
