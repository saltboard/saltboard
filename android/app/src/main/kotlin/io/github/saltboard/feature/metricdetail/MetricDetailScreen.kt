// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.HistoryChart
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.RelativeDay
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.SaltboardColumnChart
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.SaltboardRangeBarChart
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.components.AddWeighInHint
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.PeriodBarLabels
import io.github.saltboard.core.ui.components.PeriodBarState
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardDatePickerDialog
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.SaltboardPeriodPager
import io.github.saltboard.core.ui.components.SaltboardPeriodTopBar
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.rememberPageListState
import io.github.saltboard.core.ui.rememberPagedScrollMemory
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.core.ui.unitWord
import io.github.saltboard.data.error.GarminException
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor

/**
 * METRIC DETAIL (docs/ux-metric-detail.md): hero value with Garmin's qualifier or the change vs usual, the Day
 * chart (intraday), the History card (a 7D/30D/90D/1Y range selector under its title, then the chart ending on
 * the selected date with a "Show day" action), min/avg/max of the range and an explanation. Pushed on the current tab's stack.
 * The days page through the shared period pager ([SaltboardPeriodPager], as Today): a swipe, the
 * arrows and the picker change the day; the neighbouring days are drawn from memory and the cache.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MetricDetailScreen(
    metric: DetailMetric,
    date: LocalDate,
    range: DetailRange,
    onBack: () -> Unit,
) {
    val viewModel = saltboardViewModel(key = "metric-${metric.name}-$date-${range.name}") {
        MetricDetailViewModel(
            metric,
            date,
            range,
            it.repository,
            clock = it.clock,
            prefetcher = it.prefetcher,
        )
    }
    val loaded by viewModel.state.collectAsStateWithLifecycle()
    // Distance and weight in the user's units (docs/ux-units.md 4); everything below reads [state].
    val units = LocalUnitSystem.current
    val state = remember(loaded, units) { loaded.inUnits(units) }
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
    )
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    // A failed pull of the Day card: the card stays, the snackbar says why (architecture.md §3).
    val snackbar = remember { SnackbarHostState() }
    val dayError = state.dayError
    val dayErrorText = dayError?.let { stringResource(it.messageRes()) }
    val retry = stringResource(R.string.action_retry)
    LaunchedEffect(dayError) {
        if (dayErrorText != null) {
            val result = snackbar.showSnackbar(dayErrorText, actionLabel = retry)
            if (result == SnackbarResult.ActionPerformed) viewModel.refresh()
        }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            SaltboardPeriodTopBar(
                state = PeriodBarState(
                    title = stringResource(metric.titleRes()),
                    subtitle = dateText(state.date, state.today),
                    order = state.date.toEpochDay(),
                    isCurrent = state.isToday,
                    canGoBack = state.canGoBack,
                    canGoForward = !state.isToday,
                    announcesSubtitle = true,
                ),
                labels = PeriodBarLabels(
                    openPicker = stringResource(R.string.period_choose_day),
                    previous = stringResource(R.string.period_previous_day),
                    next = stringResource(R.string.period_next_day),
                    goToCurrent = stringResource(R.string.period_go_to_today),
                ),
                onOpenPicker = { showPicker = true },
                onPrevious = viewModel::previousDay,
                onNext = viewModel::nextDay,
                onGoToCurrent = viewModel::goToToday,
                onBack = onBack,
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        SaltboardScreenContent(padding) {
            SaltboardPullToRefreshBox(
                isRefreshing = state.historyLoading && state.history.primary.isNotEmpty(),
                onRefresh = viewModel::refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                DayPager(state, scrollMemory, viewModel::showDate) { page, listState ->
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            SaltboardSpacing.gutter,
                        ).withTranslucentChrome(),
                        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
                    ) {
                        detailContent(page, viewModel, choices)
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
                viewModel.showDate(it)
            },
            onCurrent = {
                showPicker = false
                viewModel.goToToday()
            },
            onDismiss = { showPicker = false },
        )
    }
}

/**
 * The days of the screen in the shared period pager, today on page 0 at the end. Each page is
 * [page] of its day ([MetricDetailUiState.page]: the shown day, or a neighbour drawn from memory)
 * in its own list, which opens at the reader's place ([PagedScrollMemory]); a swipe shows the day
 * it settles on ([onShowDate]).
 */
@Composable
private fun DayPager(
    state: MetricDetailUiState,
    scrollMemory: PagedScrollMemory,
    onShowDate: (LocalDate) -> Unit,
    page: @Composable (MetricDetailUiState, LazyListState) -> Unit,
) {
    val today = state.today
    val pageCount = ChronoUnit.DAYS.between(state.oldest, today).toInt() + 1
    fun pageOf(date: LocalDate) =
        ChronoUnit.DAYS.between(date, today).toInt().coerceIn(0, pageCount - 1)
    SaltboardPeriodPager(
        page = pageOf(state.date),
        pageCount = pageCount,
        onSettle = { onShowDate(today.minusDays(it.toLong())) },
        modifier = Modifier.fillMaxSize(),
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
    return when (title.relative) {
        RelativeDay.Today -> "${stringResource(R.string.period_today)} · ${title.date}"
        RelativeDay.Yesterday -> "${stringResource(R.string.period_yesterday)} · ${title.date}"
        null -> title.date
    }
}

/** The cards of one day's page; [choices] are the History switches' choices. */
private fun LazyListScope.detailContent(
    state: MetricDetailUiState,
    viewModel: MetricDetailViewModel,
    choices: HistoryChoices,
) {
    val metric = state.metric
    // Data-source attribution right under the screen title (Garmin API Brand Guidelines).
    item(key = "source") { GarminSourceLabel() }
    item(key = "hero") { HeroRow(state, viewModel::retryWeighInSearch) }
    addWeighInHint(state)
    if (state.dayLoading) {
        item(key = "day-loading") { SkeletonCards() }
    } else {
        state.dayChart?.let { chart -> item(key = "day") { DayCard(metric, chart) } }
        state.sleepCoach?.let { coach ->
            item(key = "sleep-coach") { SleepCoachCard(coach, state.date) }
        }
    }
    if (state.error is GarminException.Network) item(key = "offline") { OfflineBanner() }
    partialRow(state, viewModel::retry)
    historyItems(state, viewModel, choices)
    val whyEmpty = MetricEmptyRules.showWhyEmpty(
        metric,
        state.range,
        state.historyLoading,
        state.failedChunks,
        hasAnyValue = state.history.primary.isNotEmpty(),
    )
    if (whyEmpty) item(key = "why-empty") { WhyEmptyCard(metric) }
    item(key = "about") { AboutCard(metric) }
}

/** "Some days couldn't load" with Retry ([onRetry]) when history chunks failed. */
private fun LazyListScope.partialRow(state: MetricDetailUiState, onRetry: () -> Unit) {
    if (state.failedChunks == 0 || state.historyLoading) return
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
 * composition change). [choices] are the History switches' choices, held by the screen.
 */
private fun LazyListScope.historyItems(
    state: MetricDetailUiState,
    viewModel: MetricDetailViewModel,
    choices: HistoryChoices,
) {
    val metric = state.metric
    // The range selector, the chart and the range's stats live in one History card (ux-metric-detail.md), so the
    // card stays (loading / empty) when a range has no values.
    if (metric.isFitnessEstimate) {
        item(key = "history") {
            FitnessHistoryCard(
                state,
                viewModel::setRange,
                viewModel::setVo2Sport,
                viewModel::showDate,
            )
        }
        if (metric == DetailMetric.FitnessAge) {
            val latest = MetricDetailMath.latestOnOrBefore(state.history.primary, state.date)?.first
            val factors = FitnessMath.factors(latest?.let { state.fitnessAges[it] })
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
        val points = MetricDetailMath.series(metric, state.history, state.date, state.range)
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
        val context = LocalContext.current
        AddWeighInHint(onClick = { openGarminConnectApp(context) })
    }
}
