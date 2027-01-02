// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.components.AddWeighInHint
import io.github.saltboard.core.ui.components.BarPeriod
import io.github.saltboard.core.ui.components.BarPeriodActions
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.PagerHeading
import io.github.saltboard.core.ui.components.RefreshMessages
import io.github.saltboard.core.ui.components.SaltboardDatePickerDialog
import io.github.saltboard.core.ui.components.SaltboardMainTopBar
import io.github.saltboard.core.ui.components.SaltboardPeriodPager
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.cardSection
import io.github.saltboard.core.ui.components.dayBarLabels
import io.github.saltboard.core.ui.components.rememberPagerHeading
import io.github.saltboard.core.ui.components.rememberTopBarScroll
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.haptics.linkOut
import io.github.saltboard.core.ui.haptics.periodTap
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.rememberPageListState
import io.github.saltboard.core.ui.rememberPagedScrollMemory
import io.github.saltboard.core.ui.rememberSourceStatus
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.di.saltboardViewModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * METRIC DETAIL (docs/ux-metric-detail.md): hero value with Garmin's qualifier or the change vs
 * usual, the Day chart (intraday), the History card (a 7D/30D/90D/1Y range selector under its
 * title, then the chart ending on the selected date with a "Show day" action), min/avg/max of the
 * range and an explanation. Pushed on the current tab's stack. The days page through the shared
 * period pager ([SaltboardPeriodPager], as Today): a swipe, the arrows and the picker change the
 * day; the neighbouring days are drawn from memory and the cache.
 *
 * @param caloriesView what the calories open with; the choice then holds while the screen is open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricDetailScreen(
    metric: DetailMetric,
    date: LocalDate,
    range: DetailRange,
    onBack: () -> Unit,
    caloriesView: CaloriesView = CaloriesView.All,
) {
    val viewModel = saltboardViewModel(key = "metric-${metric.name}-$date-${range.name}") {
        MetricDetailViewModel(
            metric,
            date,
            range,
            it.repository,
            clock = it.clock,
            prefetcher = it.prefetcher,
            vo2Depth = it.vo2HistoryDepth,
        )
    }
    val loaded by viewModel.state.collectAsStateWithLifecycle()
    // Distance and weight in the user's units (docs/ux-units.md 4); everything below reads [state].
    val units = LocalUnitSystem.current
    var calories by rememberSaveable { mutableStateOf(caloriesView) }
    val state = remember(loaded, units, calories) { loaded.inUnits(units).inView(calories) }
    val showWeight = LocalShowWeight.current
    // Back on screen: refetch only what the cache policy calls stale (today's, yesterday's data).
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    // Prefetch the neighbouring days only while this screen is visible.
    VisibilityEffect(onVisible = viewModel::onVisible, onHidden = viewModel::onHidden)
    // Swiping or stepping to another day keeps the reader's place.
    val scrollMemory = rememberPagedScrollMemory()
    // The History switches' choices (Weight composition, Body Battery view), the same on every
    // day (not kept on leaving).
    var composition by rememberSaveable { mutableStateOf(CompositionMetric.Weight) }
    var batteryView by rememberSaveable { mutableStateOf(BodyBatteryView.DailyRange) }
    val choices = HistoryChoices(
        composition = composition,
        onComposition = { composition = it },
        bodyBattery = batteryView,
        onBodyBattery = { batteryView = it },
        calories = calories,
        onCalories = { calories = it },
    )
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val heading = rememberPagerHeading()
    val tapDay = periodTap { viewModel.state.value.date }
    val topBarScroll = rememberTopBarScroll()
    // A failed pull: what is on the page stays, the snackbar says why (architecture.md §3).
    val snackbar = remember { SnackbarHostState() }
    RefreshMessages(
        error = state.reportedError,
        offline = state.offline,
        explained = state.showsFailure,
        snackbar = snackbar,
        onRetry = viewModel::refresh,
    )

    Scaffold(
        contentWindowInsets = saltboardScaffoldInsets(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            SaltboardMainTopBar(
                title = stringResource(metric.titleRes()),
                subtitle = dateText(state.date, state.today),
                period = BarPeriod(
                    order = state.date.toEpochDay(),
                    isCurrent = state.isToday,
                    canGoBack = heading.canGoBack(state.maxPage, state.canGoBack),
                    canGoForward = heading.canGoForward(!state.isToday),
                    labels = dayBarLabels(state.date),
                    actions = BarPeriodActions(
                        onOpenPicker = { showPicker = true },
                        onPrevious = heading.arrow(viewModel::showPage, viewModel::previousDay),
                        onNext = heading.arrow(viewModel::showPage, viewModel::nextDay),
                        onGoToCurrent = viewModel::goToToday,
                    ),
                ),
                onBack = onBack,
                scroll = topBarScroll,
            )
        },
    ) { padding ->
        SaltboardScreenContent(padding) {
            SaltboardPullToRefreshBox(
                isRefreshing = state.historyLoading && state.hasHistory,
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
                topBarScroll = topBarScroll,
            ) {
                DayPager(state, heading, scrollMemory, viewModel::showPage) { page, listState ->
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            SaltboardSpacing.gutter,
                        ).withTranslucentChrome(),
                        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
                    ) {
                        detailContent(page, viewModel, choices, showWeight)
                    }
                }
                // An automatic refresh shows the wavy bar, never the pull spinner over the content.
                SaltboardRefreshBar(
                    visible = state.revalidating,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            }
        }
    }

    if (showPicker) {
        SaltboardDatePickerDialog(
            selected = state.date,
            min = state.oldest,
            max = state.today,
            currentLabel = stringResource(R.string.period_today),
            onPick = {
                showPicker = false
                tapDay { viewModel.showDate(it) }
            },
            onCurrent = {
                showPicker = false
                tapDay(viewModel::goToToday)
            },
            onDismiss = { showPicker = false },
        )
    }
}

/**
 * The days of the screen in the shared period pager, today on page 0 at the end. Each page is
 * [page] of its day ([MetricDetailUiState.page]: the shown day, or a neighbour drawn from memory)
 * in its own list, which opens at the reader's place ([PagedScrollMemory]); a swipe shows the day
 * it settles on ([onShowPage]).
 */
@Composable
private fun DayPager(
    state: MetricDetailUiState,
    heading: PagerHeading,
    scrollMemory: PagedScrollMemory,
    onShowPage: (Int) -> Unit,
    page: @Composable (MetricDetailUiState, LazyListState) -> Unit,
) {
    val today = state.today
    fun pageOf(date: LocalDate) =
        ChronoUnit.DAYS.between(date, today).toInt().coerceIn(0, state.maxPage)
    SaltboardPeriodPager(
        page = pageOf(state.date),
        pageCount = state.maxPage + 1,
        onSettle = onShowPage,
        modifier = Modifier.fillMaxSize(),
        heading = heading,
    ) { index ->
        val day = today.minusDays(index.toLong())
        val listState = scrollMemory.rememberPageListState(day)
        // Only the shown day records the reader's place, not the swipe previews.
        if (day == state.date) scrollMemory.TrackPosition(listState)
        page(state.page(day), listState)
    }
}

@Composable
private fun dateText(date: LocalDate, today: LocalDate): String {
    val title = PeriodTitles.day(date, today)
    return title.relative?.let { "${stringResource(it.word)} · ${title.date}" } ?: title.date
}

/**
 * The cards of one day's page; [choices] are the History switches' choices, [showWeight] the
 * "Show weight" setting.
 */
private fun LazyListScope.detailContent(
    state: MetricDetailUiState,
    viewModel: MetricDetailViewModel,
    choices: HistoryChoices,
    showWeight: Boolean,
) {
    val metric = state.metric
    // Data-source attribution right under the screen title (Garmin API Brand Guidelines).
    item(key = "source") {
        // Each chart loads its own days, so there is no one age to show.
        val status = rememberSourceStatus(null, state.offline, refreshing = false)
        DataSourceLine(status, viewModel::refresh)
    }
    if (metric == DetailMetric.Calories) {
        item(key = "calories-view") { CaloriesViewRow(choices.calories, choices.onCalories) }
    }
    item(key = "hero") { HeroRow(state, viewModel::retryWeighInSearch) }
    addWeighInHint(state)
    cardSection(
        key = "day",
        section = state.daySection,
        titleRes = metric.titleRes(),
        onRetry = viewModel::retry,
        loading = { SkeletonCards(it) },
    ) { day, modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap)) {
            day.chart?.let { DayCard(metric, it) }
            day.coach?.let { SleepCoachCard(it, state.date) }
        }
    }
    // VO2max: the word is explained before its long history.
    val aboutFirst = metric == DetailMetric.Vo2Max
    if (aboutFirst) item(key = "about") { AboutCard(metric) }
    partialRow(state, viewModel::retry)
    historyItems(state, viewModel, choices, showWeight)
    val whyEmpty = MetricEmptyRules.showWhyEmpty(
        metric,
        state.range,
        state.historyLoading,
        state.failedChunks,
        hasAnyValue = state.hasHistory,
    )
    if (whyEmpty) item(key = "why-empty") { WhyEmptyCard(metric) }
    if (!aboutFirst) item(key = "about") { AboutCard(metric) }
}

/** "Some days couldn't load" with Retry ([onRetry]) when days of the history are missing. */
private fun LazyListScope.partialRow(state: MetricDetailUiState, onRetry: () -> Unit) {
    if (!state.showsPartialHistory) return
    item(key = "partial") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    if (state.metric == DetailMetric.FitnessAge) {
                        R.string.fitness_partial
                    } else {
                        R.string.metric_partial
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onRetry,
                shapes = saltboardButtonShapes(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.action_retry))
            }
        }
    }
}

/**
 * The History card of the metric and what belongs to it (fitness age factors, the Weight
 * composition change). [choices] are the History switches' choices, held by the screen; without
 * [showWeight] the fitness age factors have no body fat or BMI row.
 */
private fun LazyListScope.historyItems(
    state: MetricDetailUiState,
    viewModel: MetricDetailViewModel,
    choices: HistoryChoices,
    showWeight: Boolean,
) {
    val metric = state.metric
    // The range selector, the chart and the range's stats live in one History card
    // (ux-metric-detail.md), so the card stays (loading / empty) when a range has no values.
    if (metric.isFitnessEstimate) {
        item(key = "history") {
            FitnessHistoryCard(
                state,
                viewModel::setRange,
                viewModel::setVo2Sport,
                viewModel::showDate,
                viewModel::showEarlierVo2,
            )
        }
        if (metric == DetailMetric.FitnessAge) {
            val factors = FitnessMath.factors(state.shownFitnessAge(), showWeight)
            if (factors.isNotEmpty()) item(key = "factors") { FitnessFactorsCard(factors) }
        }
    } else if (metric == DetailMetric.Weight) {
        // Weight, body fat and muscle (ux-metric-detail.md "Weight").
        item(key = "history") {
            WeightHistoryCard(
                state,
                choices.composition,
                choices.onComposition,
                viewModel::setRange,
                viewModel::showDate,
            )
        }
        item(key = "composition-change") { CompositionChangeCard(state) }
    } else if (metric == DetailMetric.BodyBattery) {
        item(key = "history") {
            BodyBatteryHistoryCard(
                state,
                choices.bodyBattery,
                choices.onBodyBattery,
                viewModel::setRange,
                viewModel::showDate,
            )
        }
    } else {
        val points = MetricDetailMath.series(
            metric,
            state.history,
            state.date,
            state.range,
            state.uncountedDay,
        )
        val hasValues = points.any { it.value != null }
        item(key = "history") {
            HistoryCard(state, points, hasValues, viewModel::setRange, viewModel::showDate)
        }
    }
}

/** Weight: "Add a weigh-in in Garmin Connect" under the hero when [showsAddWeighInHint]. */
private fun LazyListScope.addWeighInHint(state: MetricDetailUiState) {
    if (!showsAddWeighInHint(state)) return
    item(key = "add-weigh-in") {
        AddWeighInHint(onClick = linkOut { openGarminConnectApp(it) })
    }
}
