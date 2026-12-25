// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.PeriodKind
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.components.BarPeriod
import io.github.saltboard.core.ui.components.BarPeriodActions
import io.github.saltboard.core.ui.components.PagerHeading
import io.github.saltboard.core.ui.components.RefreshMessages
import io.github.saltboard.core.ui.components.SaltboardDatePickerDialog
import io.github.saltboard.core.ui.components.SaltboardMainTopBar
import io.github.saltboard.core.ui.components.SaltboardMonthPicker
import io.github.saltboard.core.ui.components.SaltboardPeriodPager
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.rememberPagerHeading
import io.github.saltboard.core.ui.components.rememberTopBarScroll
import io.github.saltboard.core.ui.components.showBar
import io.github.saltboard.core.ui.haptics.periodTap
import io.github.saltboard.core.ui.rememberPageListState
import io.github.saltboard.core.ui.rememberPagedScrollMemory
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.di.saltboardViewModel
import java.time.LocalDate
import java.time.YearMonth

/**
 * TRENDS (product.md "Trends", docs/ux-period-navigation.md): one week or one month, with the
 * choice between the two under the attribution line. The top bar (title opens the picker, ‹ ›
 * change the period), a reversed pager (swipe right for older periods), the steps as the strong card
 * (a day opens [onOpenDay]), four tiles, the comparison with the period before, the sports, sleep,
 * recovery and the weight. Tapping the selected tab again ([reselectSignal] changes) jumps to the current period, or
 * scrolls to the top.
 *
 * @param length the length to open with; the screen's own choice counts from then on.
 * @param onLength the user chose another length: the app opens Trends with it next time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrendsScreen(
    length: TrendsPeriod,
    onLength: (TrendsPeriod) -> Unit,
    onOpenDay: (LocalDate) -> Unit = {},
    reselectSignal: Int = 0,
    onOpenMetric: (DetailMetric, LocalDate, DetailRange) -> Unit = { _, _, _ -> },
    onOpenActivities: (ActivityGroup?, DateRange) -> Unit = { _, _ -> },
) {
    val viewModel = saltboardViewModel {
        TrendsViewModel(
            length,
            it.repository,
            clock = it.clock,
            prefetcher = it.prefetcher,
            compute = it.dispatchers.compute,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Back in the foreground / tab shown: refetch the current period if its live days are stale.
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    // Prefetch around the shown period only while this screen is visible.
    VisibilityEffect(onVisible = viewModel::onVisible, onHidden = viewModel::onHidden)
    val snackbar = remember { SnackbarHostState() }
    // Swiping or stepping to another period keeps the reader's place; only the tab bar resets it.
    val scrollMemory = rememberPagedScrollMemory()
    val topBarScroll = rememberTopBarScroll()
    val heading = rememberPagerHeading()
    val tapPeriod = periodTap { viewModel.state.value.range }
    val tapCurrent = { tapPeriod(viewModel::showToday) }
    ReselectEffect(reselectSignal, viewModel, tapCurrent, scrollMemory, topBarScroll)
    var showPicker by rememberSaveable { mutableStateOf(false) }
    // A user pull (a tap on the attribution line, a Retry) shows the pull-to-refresh indicator only;
    // an automatic refresh (cache shown, network in flight) shows the wavy bar under the top bar.
    val refreshing = state.content.isRefreshing
    var userPull by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing, userPull) { if (!refreshing) userPull = false }
    val userRefresh = {
        userPull = true
        viewModel.refresh()
    }
    RefreshMessages(
        error = state.content.error,
        offline = state.offline,
        explained = state.content.data == null || PeriodHint.of(state)?.isError == true,
        snackbar = snackbar,
        onRetry = userRefresh,
    )
    val actions = TrendsPageActions(
        onRefresh = userRefresh,
        onCurrent = tapCurrent,
        onLength = {
            viewModel.showLength(it)
            onLength(it)
        },
        onOpenDay = onOpenDay,
    )

    Scaffold(
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            val title = barTitle(state)
            SaltboardMainTopBar(
                title = title.firstLine(),
                subtitle = title.detail,
                period = BarPeriod(
                    order = state.range.start.toEpochDay(),
                    // Both, so the arrows stay where they are when the length changes.
                    kinds = listOf(PeriodKind.Week, PeriodKind.Month),
                    isCurrent = state.isCurrent,
                    canGoBack = heading.canGoBack(state.maxPage, state.canGoBack),
                    canGoForward = heading.canGoForward(state.canGoForward),
                    labels = barLabels(state),
                    actions = BarPeriodActions(
                        onOpenPicker = { showPicker = true },
                        onPrevious = heading.arrow(viewModel::showPage, viewModel::previous),
                        onNext = heading.arrow(viewModel::showPage, viewModel::next),
                        onGoToCurrent = viewModel::showToday,
                    ),
                ),
                scroll = topBarScroll,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            SaltboardPullToRefreshBox(
                isRefreshing = refreshing && userPull,
                onRefresh = userRefresh,
                modifier = Modifier.fillMaxSize(),
                topBarScroll = topBarScroll,
            ) {
                TrendsPager(
                    state,
                    viewModel,
                    heading,
                    scrollMemory,
                    actions,
                    onOpenMetric,
                    onOpenActivities,
                )
                SaltboardRefreshBar(
                    visible = refreshing && !userPull && state.content.data != null,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }

    if (showPicker) {
        TrendsPicker(
            state,
            onPick = { tapPeriod { viewModel.showContaining(it) } },
            onCurrent = tapCurrent,
            onDismiss = { showPicker = false },
        )
    }
}

/** A tap on the selected tab: the current period of the shown length, or the top of its list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReselectEffect(
    signal: Int,
    viewModel: TrendsViewModel,
    onCurrent: () -> Unit,
    scrollMemory: PagedScrollMemory,
    topBarScroll: TopAppBarScrollBehavior?,
) {
    // Only react to taps made while this screen is shown (the counter survives tab switches).
    var handled by rememberSaveable { mutableIntStateOf(signal) }
    LaunchedEffect(signal) {
        if (signal == handled) return@LaunchedEffect
        handled = signal
        scrollMemory.reset()
        topBarScroll?.showBar()
        if (viewModel.state.value.isCurrent) {
            scrollMemory.current?.animateScrollToItem(0)
        } else {
            onCurrent()
        }
    }
}

/** The pages of the shown length; a change of the length changes them in place. */
@Composable
private fun TrendsPager(
    state: TrendsUiState,
    viewModel: TrendsViewModel,
    heading: PagerHeading,
    scrollMemory: PagedScrollMemory,
    actions: TrendsPageActions,
    onOpenMetric: (DetailMetric, LocalDate, DetailRange) -> Unit,
    onOpenActivities: (ActivityGroup?, DateRange) -> Unit,
) {
    SaltboardPeriodPager(
        page = state.page,
        pageCount = state.maxPage + 1,
        // A page that settles while the length changes is a page of the old length.
        onSettle = { page ->
            if (viewModel.state.value.period == state.period) viewModel.showPage(page)
        },
        modifier = Modifier.fillMaxSize(),
        heading = heading,
        series = state.period,
    ) { index ->
        // Every page, the previews included, opens at the reader's place. The place belongs to the
        // page, not to its period: after a change of the length the list finds its first card
        // again in the other period.
        val pageListState = scrollMemory.rememberPageListState("page")
        if (index == state.page) {
            CompositionLocalProvider(
                LocalOpenMetric provides { onOpenMetric(it, state.lastDay, state.detailRange(it)) },
                LocalOpenActivities provides { group -> onOpenActivities(group, state.range) },
            ) {
                TrendsPage(state, pageListState, actions, scrollMemory)
            }
        } else {
            // A neighbouring period already built (prefetched or seen before) is drawn during the
            // swipe; a period with nothing cached shows its cards' skeletons.
            val range = state.period.rangeForPage(index, state.today)
            val neighbour = state.neighbourPage(range, state.neighbours[range])
            TrendsPage(neighbour, pageListState, actions)
        }
    }
}

/** The day the metric details of the shown period end on: its last one, or today. */
private val TrendsUiState.lastDay: LocalDate
    get() = if (range.endInclusive.isAfter(today)) today else range.endInclusive

/**
 * The range a card opens [metric] with: Week 7D and Month 30D. The fitness estimates have no 7D:
 * Week opens them at 30D, Month at 90D (ux-fitness-metrics.md).
 */
private fun TrendsUiState.detailRange(metric: DetailMetric): DetailRange = when (period) {
    TrendsPeriod.Week -> if (metric.isFitnessEstimate) DetailRange.D30 else DetailRange.D7
    TrendsPeriod.Month -> if (metric.isFitnessEstimate) DetailRange.D90 else DetailRange.D30
}

/** The picker of the shown length; every choice closes it. */
@Composable
private fun TrendsPicker(
    state: TrendsUiState,
    onPick: (LocalDate) -> Unit,
    onCurrent: () -> Unit,
    onDismiss: () -> Unit,
) {
    val today = state.today
    val minDate = TrendsPeriod.minDate(today)
    val current = {
        onDismiss()
        onCurrent()
    }
    when (state.period) {
        TrendsPeriod.Week -> SaltboardDatePickerDialog(
            selected = if (state.range.start.isBefore(minDate)) minDate else state.range.start,
            min = minDate,
            max = today,
            currentLabel = stringResource(R.string.period_this_week),
            onPick = {
                onDismiss()
                onPick(it)
            },
            onCurrent = current,
            onDismiss = onDismiss,
        )

        TrendsPeriod.Month -> SaltboardMonthPicker(
            selected = YearMonth.from(state.range.start),
            min = YearMonth.from(minDate),
            max = YearMonth.from(today),
            onPick = {
                onDismiss()
                onPick(it.atDay(1))
            },
            onCurrent = current,
            onDismiss = onDismiss,
        )
    }
}
