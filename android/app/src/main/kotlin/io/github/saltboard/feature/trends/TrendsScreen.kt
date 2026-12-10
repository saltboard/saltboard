// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.PeriodBarLabels
import io.github.saltboard.core.ui.components.PeriodBarState
import io.github.saltboard.core.ui.components.SaltboardDatePickerDialog
import io.github.saltboard.core.ui.components.SaltboardMonthPicker
import io.github.saltboard.core.ui.components.SaltboardPeriodTopBar
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.freshnessText
import io.github.saltboard.core.ui.glass.SaltboardScreenContent
import io.github.saltboard.core.ui.glass.saltboardScaffoldInsets
import io.github.saltboard.core.ui.glass.withGlassChrome
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.rememberPageListState
import io.github.saltboard.core.ui.rememberPagedScrollMemory
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.data.network.GarminException
import java.time.LocalDate
import java.time.YearMonth

/** How far a reselect/arrow jump animates; further jumps snap (no long carousel). */
private const val MAX_ANIMATED_PAGES = 3

/**
 * WEEK and MONTH (product.md "Week and Month", docs/ux-period-navigation.md): pinned period top bar
 * (title opens the picker, ⟲ ‹ › actions), a reversed pager (swipe right for older periods), insights, totals,
 * Month heat-grid (a day opens [onOpenDay]), steps, sleep, recovery, stress, activities by type, VO2max, weight.
 * Tapping the selected tab again ([reselectSignal] changes) jumps to the current period, or scrolls to the top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendsScreen(
    period: TrendsPeriod,
    onOpenSettings: () -> Unit,
    onOpenDay: (LocalDate) -> Unit = {},
    reselectSignal: Int = 0,
    onOpenMetric: (DetailMetric, LocalDate, DetailRange) -> Unit = { _, _, _ -> },
    onOpenActivities: (ActivityGroup, DateRange) -> Unit = { _, _ -> },
) {
    val viewModel = saltboardViewModel(key = "trends-${period.name}") {
        TrendsViewModel(
            period,
            it.repository,
            prefetcher = it.prefetcher,
            compute = it.dispatchers.compute,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Back in the foreground / tab shown: refetch the current period if its live days are stale.
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    // Prefetch the previous/next period only while this screen is visible.
    VisibilityEffect(onVisible = viewModel::onVisible, onHidden = viewModel::onHidden)
    val snackbar = remember { SnackbarHostState() }
    val error = state.content.error
    val errorText = error?.let { stringResource(it.messageRes()) }
    val retry = stringResource(R.string.action_retry)
    LaunchedEffect(error) {
        if (errorText != null && state.content.data != null) {
            val result = snackbar.showSnackbar(errorText, actionLabel = retry)
            if (result == SnackbarResult.ActionPerformed) viewModel.refresh()
        }
    }
    // Swiping or stepping to another period keeps the reader's place; only the tab bar resets it.
    val scrollMemory = rememberPagedScrollMemory()
    // Only react to taps made while this screen is shown (the counter survives tab switches).
    var handledReselect by rememberSaveable { mutableIntStateOf(reselectSignal) }
    LaunchedEffect(reselectSignal) {
        if (reselectSignal == handledReselect) return@LaunchedEffect
        handledReselect = reselectSignal
        scrollMemory.reset()
        if (viewModel.state.value.isCurrent) {
            scrollMemory.current?.animateScrollToItem(0)
        } else {
            viewModel.showToday()
        }
    }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    // A user pull (or a tap on "Updated …") shows the pull-to-refresh indicator only; an automatic refresh
    // (cache shown, network in flight) shows the wavy bar under the top bar.
    val refreshing = state.content.isRefreshing
    var userPull by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing, userPull) { if (!refreshing) userPull = false }
    val userRefresh = {
        userPull = true
        viewModel.refresh()
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardPeriodTopBar(
                state = barState(state),
                labels = barLabels(period),
                onOpenPicker = { showPicker = true },
                onPrevious = viewModel::previous,
                onNext = viewModel::next,
                onGoToCurrent = viewModel::showToday,
                onSettings = onOpenSettings,
                scrollBehavior = scrollBehavior,
                onRefresh = userRefresh,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            SaltboardPullToRefreshBox(
                isRefreshing = refreshing && userPull,
                onRefresh = userRefresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                PeriodPager(state = state, onShowPage = viewModel::showPage) { index ->
                    // A neighbouring period already built (prefetched or seen before) is drawn during the
                    // swipe; only a period with nothing cached shows the skeleton.
                    val pageRange = period.rangeForPage(index, state.today)
                    val neighbour = state.neighbours[pageRange]
                    // Every page, the previews included, opens at the reader's place.
                    val pageListState = scrollMemory.rememberPageListState(pageRange)
                    if (index == state.page) {
                        // Cards open their metric ending on the period's last day (or today): Week 7D, Month 30D.
                        val end = if (state.range.endInclusive.isAfter(
                                state.today,
                            )
                        ) {
                            state.today
                        } else {
                            state.range.endInclusive
                        }
                        val detailRange = if (period ==
                            TrendsPeriod.Week
                        ) {
                            DetailRange.D7
                        } else {
                            DetailRange.D30
                        }
                        // The fitness estimates have no 7D: Week opens them at 30D, Month at 90D (ux-fitness-metrics.md).
                        val fitnessRange = if (period ==
                            TrendsPeriod.Week
                        ) {
                            DetailRange.D30
                        } else {
                            DetailRange.D90
                        }
                        val open: (DetailMetric) -> Unit = { metric ->
                            onOpenMetric(
                                metric,
                                end,
                                if (metric.isFitnessEstimate) fitnessRange else detailRange,
                            )
                        }
                        val range = state.range
                        val openActivities: (
                            ActivityGroup,
                        ) -> Unit = { group -> onOpenActivities(group, range) }
                        CompositionLocalProvider(
                            LocalOpenMetric provides open,
                            LocalOpenActivities provides openActivities,
                        ) {
                            TrendsPage(
                                state,
                                pageListState,
                                viewModel::refresh,
                                viewModel::showToday,
                                onOpenDay,
                                scrollMemory = scrollMemory,
                            )
                        }
                    } else if (neighbour != null) {
                        TrendsPage(
                            state.neighbourPage(pageRange, neighbour),
                            pageListState,
                            viewModel::refresh,
                            viewModel::showToday,
                            onOpenDay,
                        )
                    } else {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                SaltboardSpacing.gutter,
                            ).withGlassChrome(),
                        ) {
                            item { PageSkeleton(period) }
                        }
                    }
                }
                SaltboardRefreshBar(
                    visible = refreshing && !userPull && state.content.data != null,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }

    if (showPicker) {
        val today = state.today
        val minDate = TrendsPeriod.minDate(today)
        when (period) {
            TrendsPeriod.Week -> SaltboardDatePickerDialog(
                selected = if (state.range.start.isBefore(minDate)) minDate else state.range.start,
                min = minDate,
                max = today,
                currentLabel = stringResource(R.string.period_this_week),
                onPick = {
                    showPicker = false
                    viewModel.showContaining(it)
                },
                onCurrent = {
                    showPicker = false
                    viewModel.showToday()
                },
                onDismiss = { showPicker = false },
            )

            TrendsPeriod.Month -> SaltboardMonthPicker(
                selected = YearMonth.from(state.range.start),
                min = YearMonth.from(minDate),
                max = YearMonth.from(today),
                onPick = {
                    showPicker = false
                    viewModel.showContaining(it.atDay(1))
                },
                onCurrent = {
                    showPicker = false
                    viewModel.showToday()
                },
                onDismiss = { showPicker = false },
            )
        }
    }
}

@Composable
private fun barState(state: TrendsUiState): PeriodBarState {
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

@Composable
private fun barLabels(period: TrendsPeriod): PeriodBarLabels = when (period) {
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

/** Reversed pager: page 0 = current period on the right, older periods to the left. */
@Composable
private fun PeriodPager(
    state: TrendsUiState,
    onShowPage: (Int) -> Unit,
    page: @Composable (index: Int) -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = state.page) { state.maxPage + 1 }
    val showPage by rememberUpdatedState(onShowPage)
    // Swipe -> period.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { showPage(it) }
    }
    // Arrows / picker / ⟲ / reselect -> page.
    LaunchedEffect(state.page) {
        val target = state.page
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            if (kotlin.math.abs(pagerState.currentPage - target) <= MAX_ANIMATED_PAGES) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }
    HorizontalPager(
        state = pagerState,
        reverseLayout = true,
        modifier = Modifier.fillMaxSize(),
    ) { index ->
        page(index)
    }
}

@Composable
private fun TrendsPage(
    state: TrendsUiState,
    listState: LazyListState,
    onRefresh: () -> Unit,
    onCurrent: () -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    scrollMemory: PagedScrollMemory? = null,
) {
    val error = state.content.error
    val summary = state.content.data
    val context = LocalContext.current
    // Never an empty screen (docs/ux-empty-states.md section 5): a period without data keeps its
    // cards' frames with one hint card on top.
    val hint = PeriodHint.classify(
        hasSummary = summary != null,
        isEmpty = summary?.isEmpty == true,
        isCurrent = state.isCurrent,
        loading = state.content.isLoading || state.content.isRefreshing,
        // A part that failed names the reason before the load has ended.
        error = error ?: summary?.failed?.error,
        failedAny = summary?.failed?.any == true,
        newUser = PeriodHint.isNewUser(summary?.baselineHasData, state.anyActivityEver),
        settled = summary?.hintReady ?: true,
    )
    val hintCard: (@Composable () -> Unit)? = hint?.let {
        {
            PeriodHintCard(
                hint = it,
                period = state.period,
                range = state.range,
                today = state.today,
                rateLimitedUntilMillis = state.rateLimitedUntilMillis.takeIf { t -> t > 0 },
                onOpenGarminConnect = { openGarminConnectApp(context) },
                onRetry = onRefresh,
                onCurrent = onCurrent,
            )
        }
    }
    // Skeletons and the hint alone are one or two items: they get their own list state, so the
    // page's state keeps the reader's place until the cards arrive.
    val shownState = if (summary == null) rememberLazyListState() else listState
    val showWeight = LocalShowWeight.current
    if (summary != null) scrollMemory?.TrackPosition(listState)
    LazyColumn(
        state = shownState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(SaltboardSpacing.gutter).withGlassChrome(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
    ) {
        when {
            summary == null && hintCard != null -> {
                item(key = "source") { GarminSourceLabel() }
                item(key = "hint") { hintCard() }
            }

            summary == null -> item(key = "skeletons") { PageSkeleton(state.period) }

            else -> trendsContent(
                summary,
                offline = error is GarminException.Network,
                isCurrent = state.isCurrent,
                hintCard = hintCard,
                onOpenDay = onOpenDay,
                showWeight = showWeight,
            )
        }
    }
}

/**
 * The period's cards. With [hintCard] (the whole period has no data) the hint sits under the
 * attribution and the totals, steps, sleep and recovery cards keep their frames with 0 and "—"
 * (docs/ux-empty-states.md section 5); [isCurrent] adds "Today so far" under the steps chart.
 */
private fun LazyListScope.trendsContent(
    summary: TrendsSummary,
    offline: Boolean,
    isCurrent: Boolean,
    hintCard: (@Composable () -> Unit)?,
    onOpenDay: (LocalDate) -> Unit,
    showWeight: Boolean = true,
) {
    val empty = summary.isEmpty
    // The hint card already explains an empty period; the banner and the note would repeat it.
    if (offline && hintCard == null) item(key = "offline") { OfflineBanner() }
    if (summary.failed.any && hintCard == null) item(key = "partial") { PartialNote() }
    // Data-source attribution above the fold (Garmin API Brand Guidelines).
    item(key = "source") { GarminSourceLabel() }
    if (hintCard != null) item(key = "hint") { hintCard() }
    // Each card shows its own skeleton until its own parts arrive (architecture.md section 3);
    // the insights, activity types, Fitness and Weight cards appear once loaded.
    item(key = "insights") { InsightsCard(summary.insights) }
    item(key = "totals") { TotalsSlot(summary, empty) }
    if (summary.period == TrendsPeriod.Month) {
        item(key = "heat") { CalendarSlot(summary, onOpenDay, empty) }
    }
    item(key = "steps") { StepsSlot(summary, isCurrent) }
    item(key = "sleep") { SleepSlot(summary, isCurrent) }
    // The recovery cards always keep their frames: "—" + "no readings this week" when empty.
    item(key = "recovery-title") {
        SectionTitle(stringResource(R.string.trends_recovery_title))
    }
    item(key = "rhr") {
        CardOrSkeleton(summary, TrendsInput.Days, R.string.trends_loading_resting_hr) {
            RestingHrCard(it)
        }
    }
    item(key = "hrv") {
        CardOrSkeleton(summary, TrendsInput.Hrv, R.string.trends_loading_hrv) { HrvCard(it) }
    }
    item(key = "bb") {
        CardOrSkeleton(summary, TrendsInput.Days, R.string.trends_loading_body_battery) {
            BodyBatteryCard(it)
        }
    }
    item(key = "stress") {
        CardOrSkeleton(summary, TrendsInput.Days, R.string.trends_loading_stress) {
            StressCard(it)
        }
    }
    item(key = "types") { ActivityTypesCard(summary) }
    summary.fitness?.let { item(key = "fitness") { TrendsFitnessCard(it) } }
    if (showWeight) item(key = "weight") { WeightCard(summary) }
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

/** A metric card's skeleton with its TalkBack node [label] ("Loading sleep"). */
@Composable
private fun CardSkeleton(@StringRes label: Int) {
    TrendCardSkeleton(Modifier.loadingCard(stringResource(label)))
}

/** [card] once its [input] has arrived, else its skeleton ([label] for TalkBack). */
@Composable
private fun CardOrSkeleton(
    summary: TrendsSummary,
    input: TrendsInput,
    @StringRes label: Int,
    card: @Composable (TrendsSummary) -> Unit,
) {
    if (summary.loading(input)) CardSkeleton(label) else card(summary)
}

/** The totals card, its skeleton, or its empty frame for a period without data ([empty]). */
@Composable
private fun TotalsSlot(summary: TrendsSummary, empty: Boolean) {
    when {
        summary.loading(TrendsInput.Days, TrendsInput.Activities) ->
            TotalsSkeleton(Modifier.loadingCard(stringResource(R.string.trends_loading_totals)))

        empty -> EmptyTotalsCard(summary)

        else -> TotalsCard(summary)
    }
}

/** The Month calendar or its skeleton. */
@Composable
private fun CalendarSlot(summary: TrendsSummary, onOpenDay: (LocalDate) -> Unit, empty: Boolean) {
    if (summary.loading(TrendsInput.Days, TrendsInput.Activities)) {
        CalendarSkeleton(
            summary.days,
            Modifier.loadingCard(stringResource(R.string.trends_loading_calendar)),
        )
    } else {
        HeatGridCard(summary, onOpenDay, showEmpty = empty)
    }
}

/** The steps card, its skeleton, or its empty frame ("Today so far" on the current period). */
@Composable
private fun StepsSlot(summary: TrendsSummary, isCurrent: Boolean) {
    when {
        summary.loading(TrendsInput.Days) -> CardSkeleton(R.string.trends_loading_steps)
        summary.steps.dailyAverage == null -> EmptyStepsCard(summary, isCurrent)
        else -> StepsCard(summary)
    }
}

/** The sleep card, its skeleton, or its empty frame. */
@Composable
private fun SleepSlot(summary: TrendsSummary, isCurrent: Boolean) {
    when {
        summary.loading(TrendsInput.Sleep) -> CardSkeleton(R.string.trends_loading_sleep)
        summary.sleep.hasData -> SleepCard(summary)
        else -> EmptySleepCard(isCurrent)
    }
}

/**
 * The page while nothing of its period has arrived: the card skeletons behind one TalkBack node
 * ("Loading this week"), as on Today (docs/ux-empty-states.md section 2).
 */
@Composable
private fun PageSkeleton(period: TrendsPeriod) {
    val label = when (period) {
        TrendsPeriod.Week -> stringResource(R.string.trends_loading_week)
        TrendsPeriod.Month -> stringResource(R.string.trends_loading_month)
    }
    SkeletonCards(Modifier.loadingCard(label))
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
private fun OfflineBanner() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(SaltboardSpacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        Icon(
            Icons.Filled.CloudOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(stringResource(R.string.error_offline), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PartialNote() {
    Text(
        stringResource(R.string.trends_partial),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    )
}
