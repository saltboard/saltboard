// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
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
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.glass.SaltboardScreenContent
import io.github.saltboard.core.ui.glass.saltboardScaffoldInsets
import io.github.saltboard.core.ui.glass.withGlassChrome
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
import io.github.saltboard.core.ui.unitWord
import io.github.saltboard.data.network.GarminException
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
        MetricDetailViewModel(metric, date, range, it.repository, prefetcher = it.prefetcher)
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
                        contentPadding = PaddingValues(SaltboardSpacing.gutter).withGlassChrome(),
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
            TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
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

/**
 * "Why is ‹metric› empty?" (docs/ux-empty-states.md section 6): a neutral, factual card for a
 * metric without any value in the shown year, with Open Garmin Connect. Never advice.
 */
@Composable
private fun WhyEmptyCard(metric: DetailMetric) {
    val body = whyEmptyRes(metric) ?: return
    val context = LocalContext.current
    SaltboardHintCard(
        title = stringResource(R.string.metric_why_empty_title, stringResource(metric.titleRes())),
        body = stringResource(body),
        icon = Icons.Outlined.Info,
        tone = SaltboardHintTone.Neutral,
    ) { SaltboardOpenGarminConnectButton({ openGarminConnectApp(context) }) }
}

/** The body of the "why" card, or null for metrics every Garmin watch records. */
@StringRes
private fun whyEmptyRes(metric: DetailMetric): Int? = when (metric) {
    DetailMetric.Hrv -> R.string.metric_why_empty_hrv
    DetailMetric.Spo2 -> R.string.metric_why_empty_spo2
    DetailMetric.Sleep -> R.string.metric_why_empty_sleep
    DetailMetric.Weight -> R.string.metric_why_empty_weight
    DetailMetric.Vo2Max -> R.string.metric_why_empty_vo2max
    DetailMetric.FitnessAge -> R.string.metric_why_empty_fitness_age
    else -> null
}

// ---------------------------------------------------------------- hero

/**
 * The metric's icon (design.md 10.1) at the start of the hero: the duo-tone glyph in
 * `onSecondaryContainer` on a 48 dp `Cookie9Sided` in `secondaryContainer`, like the activity
 * glyph. Decorative: the hero's own description names the metric.
 */
@Composable
private fun HeroGlyph(metric: DetailMetric) {
    Box(
        Modifier
            .size(48.dp)
            .clip(saltboardShape(SaltboardShape.Cookie9))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        MetricIcon(metric.glyph, tint = MaterialTheme.colorScheme.onSecondaryContainer, duo = true)
    }
}

/**
 * The hero row: the metric's glyph, the selected day's value with its lines and, when the Weight
 * hero's backwards search failed, its Retry ([onRetryWeighIn]) at the end. Retry is its own
 * button beside the hero's merged node, and no taller than the hero, so the hero keeps its height.
 */
@Composable
internal fun HeroRow(state: MetricDetailUiState, onRetryWeighIn: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m),
    ) {
        HeroGlyph(state.metric)
        Box(Modifier.weight(1f)) { Hero(state) }
        if (state.weightHeroLine == WeightHeroLine.Failed) WeighInRetryButton(onRetryWeighIn)
    }
}

@Composable
private fun Hero(state: MetricDetailUiState) {
    if (state.metric.isFitnessEstimate) {
        FitnessHero(state)
        return
    }
    val metric = state.metric
    // Counters show 0 for a day Garmin answered for; measurements show "—" and say why
    // (docs/ux-empty-states.md section 6).
    val dayLoaded = !state.historyLoading && state.failedChunks == 0 && state.error == null
    // Weight: the latest weigh-in on or before the selected day (LatestWeighIn).
    val weighIn = if (metric == DetailMetric.Weight) {
        MetricDetailMath.heroWeighIn(
            state.weighIns,
            state.date,
            metric.displayFactor(LocalUnitSystem.current),
        )
    } else {
        null
    }
    val value = MetricEmptyRules.heroValue(metric, heroValue(state, weighIn), dayLoaded)
    val outOfDate = weighIn?.outOfDate == true
    val baseline = MetricDetailMath.baseline(state.history.primary, state.date)
    val qualifier = qualifierText(state, value)
    // Weight: what stands under the value when there is no weigh-in (loading, none, failed).
    val weightLine = state.weightHeroLine
    val gap = heroGapLine(state, value, weightLine)
    // Weight: the weigh-in's own date (never implying it is the selected day) and its composition.
    val weightLines = if (weighIn != null && value != null) {
        weightHeroLines(weighIn, state.today)
    } else {
        emptyList()
    }
    // Units as words for TalkBack ("80.4 kilograms", design.md 8), never the symbol.
    val spokenUnit = unitSpoken(metric) ?: unitOf(metric)
    val spokenValue = if (value != null) {
        listOfNotNull(formatValue(metric, value), spokenUnit).joinToString(" ")
    } else {
        gap ?: stringResource(R.string.metric_no_data_day)
    }
    val description = buildList {
        add(stringResource(metric.titleRes()))
        add(spokenValue)
        addAll(weightLines)
        qualifier?.let { add(it) }
    }.joinToString(", ")
    Column(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Polite
            contentDescription = description
        },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
            Text(
                value?.let { formatValue(metric, it) }
                    ?: stringResource(R.string.today_value_missing),
                style = MaterialTheme.typography.displaySmall.metricNumber(),
                // Unknown (`—`) or an out-of-date weigh-in: muted, never a value of today.
                color = if (value == null || outOfDate) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.alignByBaseline(),
            )
            unitOf(metric)?.takeIf { value != null }?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
        }
        weightLines.forEachIndexed { i, line ->
            // The history icon marks an out-of-date weigh-in on its date line only.
            LastWeighInLine(line, i == 0 && outOfDate, MaterialTheme.typography.labelLarge)
        }
        if (weightLine == WeightHeroLine.Loading) {
            WeighInLinePlaceholder()
        } else if (gap != null) {
            Text(
                gap,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (qualifier != null) {
            Text(
                qualifier,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (value != null) {
            val change = MetricDetailMath.changeVsUsual(metric, value, baseline)
            if (change != null && baseline != null) {
                ChangeVsUsual(metric, change, baseline.mean)
            } else if (usesBaseline(metric)) {
                Text(
                    stringResource(R.string.metric_building_baseline),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The line under a "—" hero: the Weight hero's own words ([weightGapText]) when its search found
 * none or failed, else the usual reason (docs/ux-empty-states.md section 6); none while the value
 * loads or when there is a value.
 */
@Composable
private fun heroGapLine(
    state: MetricDetailUiState,
    value: Double?,
    weight: WeightHeroLine?,
): String? = when {
    weight == WeightHeroLine.None || weight == WeightHeroLine.Failed -> weightGapText(weight)
    value != null || state.historyLoading || weight == WeightHeroLine.Loading -> null
    else -> heroGapText(
        MetricEmptyRules.heroGap(
            state.metric,
            state.date,
            state.today,
            offline = state.error is GarminException.Network,
        ),
    )
}

/** The reason line under a "—" hero (docs/ux-empty-states.md section 6). */
@Composable
private fun heroGapText(gap: HeroGap): String = stringResource(
    when (gap) {
        HeroGap.NotSyncedYet -> R.string.metric_gap_not_synced
        HeroGap.NoReadingDay -> R.string.metric_gap_no_reading_day
        HeroGap.NoReadingNight -> R.string.metric_gap_no_reading_night
        HeroGap.Offline -> R.string.metric_gap_offline
    },
)

private fun heroValue(state: MetricDetailUiState, weighIn: HeroWeighIn?): Double? =
    when (state.metric) {
        DetailMetric.Weight -> weighIn?.weight
        else -> state.history.primary[state.date]
    }

private fun usesBaseline(metric: DetailMetric) = metric !in setOf(
    DetailMetric.Hrv,
    DetailMetric.Sleep,
    DetailMetric.Stress,
    DetailMetric.Weight,
) &&
    !metric.isFitnessEstimate

/** Garmin's own word where one exists (health.md: trust Garmin's classifications). */
@Composable
private fun qualifierText(state: MetricDetailUiState, value: Double?): String? =
    when (state.metric) {
        DetailMetric.Hrv -> when (state.history.labels[state.date]?.uppercase()) {
            "BALANCED" -> stringResource(R.string.hrv_balanced)
            "UNBALANCED" -> stringResource(R.string.hrv_unbalanced)
            "LOW" -> stringResource(R.string.hrv_low)
            "POOR" -> stringResource(R.string.hrv_poor)
            else -> if (value != null) stringResource(R.string.hrv_building) else null
        }

        DetailMetric.Sleep -> when (state.history.labels[state.date]?.uppercase()) {
            "EXCELLENT" -> stringResource(R.string.metric_sleep_excellent)
            "GOOD" -> stringResource(R.string.metric_sleep_good)
            "FAIR" -> stringResource(R.string.metric_sleep_fair)
            "POOR" -> stringResource(R.string.metric_sleep_poor)
            else -> null
        }

        DetailMetric.Stress -> value?.let {
            stringResource(
                when {
                    it <= 25 -> R.string.trends_stress_rest
                    it <= 50 -> R.string.trends_stress_low
                    it <= 75 -> R.string.trends_stress_medium
                    else -> R.string.trends_stress_high
                },
            )
        }

        else -> null
    }

@Composable
private fun ChangeVsUsual(metric: DetailMetric, change: Change, usual: Double) {
    val color = when (change.tone) {
        Tone.Good -> SaltboardTheme.colors.trendGood
        Tone.Attention -> SaltboardTheme.colors.trendWarn
        Tone.Neutral -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val usualText = formatValue(metric, usual)
    val word = when (change.direction) {
        Direction.Up -> stringResource(R.string.metric_above_usual, usualText)
        Direction.Down -> stringResource(R.string.metric_below_usual, usualText)
        Direction.Same -> stringResource(R.string.metric_same_as_usual, usualText)
    }
    val number = if (change.isPercent) {
        signed(
            change.delta,
            Format.integer(abs(change.delta)) + "%",
        )
    } else {
        formatDelta(metric, change.delta)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        Icon(
            when (change.direction) {
                Direction.Up -> Icons.Filled.ArrowUpward
                Direction.Down -> Icons.Filled.ArrowDownward
                Direction.Same -> Icons.Filled.Remove
            },
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Text(
            if (change.direction == Direction.Same) word else "$number · $word",
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            color = color,
        )
    }
}

// ---------------------------------------------------------------- day chart

/**
 * Data color of [metric]: the fixed series tokens, never dynamic secondary/tertiary, matching the Today
 * rings (intensity amber, Body Battery blue, everything else the brand teal).
 */
@Composable
private fun seriesColor(metric: DetailMetric): Color = when (metric) {
    DetailMetric.Intensity -> SaltboardTheme.colors.seriesIntensity
    DetailMetric.BodyBattery -> SaltboardTheme.colors.seriesBattery
    else -> SaltboardTheme.colors.seriesSteps
}

@Composable
private fun DayCard(metric: DetailMetric, chart: DayChart) {
    val unit = unitOf(metric).orEmpty()
    val is24Hour = is24HourClock()
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Text(
                stringResource(R.string.metric_day_title),
                style = MaterialTheme.typography.titleMedium,
            )
            when (chart) {
                is DayChart.Line -> {
                    val xMin = if (chart.fullDay) 0.0 else floor(chart.hours.first())
                    val xMax = if (chart.fullDay) 24.0 else kotlin.math.ceil(chart.hours.last())
                    val step = if (chart.fullDay) 6 else 2
                    val labels = (xMin.toInt()..xMax.toInt() step step).map { h ->
                        ChartLabel(h.toDouble(), Format.axisHour(h, is24Hour))
                    }
                    SaltboardLineChart(
                        x = chart.hours,
                        y = chart.values,
                        height = SaltboardSizes.chartOnDetail,
                        color = seriesColor(metric),
                        areaFill = chart.areaFill,
                        stepped = chart.stepped,
                        showPoints = chart.points,
                        xRange = xMin..xMax,
                        xLabels = labels,
                        unit = unit,
                        gapThreshold = if (metric == DetailMetric.HeartRate) 0.25 else null,
                        tooltip = { i ->
                            "${formatValue(
                                metric,
                                chart.values[i],
                            )} $unit · ${Format.hourOfDay(
                                chart.hours[i],
                                is24Hour,
                            )}".replace("  ", " ")
                        },
                        contentDescription = stringResource(
                            R.string.metric_day_desc,
                            stringResource(metric.titleRes()),
                            formatValue(metric, chart.values.min()),
                            formatValue(metric, chart.values.max()),
                        ),
                    )
                    chart.events.forEach { e ->
                        Text(
                            "${e.time?.let {
                                Format.timeOfDay(it, is24Hour)
                            } ?: ""}  ${eventName(e.type)} ${eventImpactText(e.impact)}".trim(),
                            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        )
                    }
                }

                is DayChart.StressSplit -> {
                    val c = MaterialTheme.colorScheme
                    val base = SaltboardTheme.colors.seriesSteps
                    val tones =
                        listOf(
                            lerp(base, c.surface, 0.7f),
                            lerp(base, c.surface, 0.5f),
                            lerp(base, c.surface, 0.25f),
                            base,
                        )
                    val values = listOf(chart.rest, chart.low, chart.medium, chart.high)
                    val names = listOf(
                        R.string.trends_stress_rest,
                        R.string.trends_stress_low,
                        R.string.trends_stress_medium,
                        R.string.trends_stress_high,
                    ).map {
                        stringResource(it)
                    }
                    val legend = names.zip(values).joinToString(" · ") { (n, v) ->
                        "$n ${Format.integer(v)}%"
                    }
                    SaltboardStackedBar(
                        values.zip(tones).map { (v, t) ->
                            SaltboardStackSegment(v, t)
                        },
                        height = 16.dp,
                        contentDescription = legend,
                    )
                    Text(
                        legend,
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                is DayChart.SleepNight -> {
                    val c = MaterialTheme.colorScheme
                    val segments = listOf(
                        Triple(
                            R.string.metric_stage_deep,
                            chart.deep,
                            SaltboardTheme.colors.seriesSteps,
                        ),
                        Triple(
                            R.string.metric_stage_light,
                            chart.light,
                            lerp(SaltboardTheme.colors.seriesSteps, c.surface, 0.6f),
                        ),
                        Triple(
                            R.string.metric_stage_rem,
                            chart.rem,
                            lerp(SaltboardTheme.colors.seriesSteps, c.surface, 0.35f),
                        ),
                        Triple(
                            R.string.metric_stage_awake,
                            chart.awake,
                            SaltboardTheme.colors.seriesBattery,
                        ),
                    )
                    val legend = segments.map { (name, seconds, _) ->
                        "${stringResource(name)} ${Format.duration(seconds)}"
                    }.joinToString(" · ")
                    SaltboardStackedBar(
                        segments.map {
                            SaltboardStackSegment(it.second.toDouble(), it.third)
                        },
                        height = 16.dp,
                        contentDescription = legend,
                    )
                    Text(
                        legend,
                        style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (chart.bedtime != null && chart.wake != null) {
                        Text(
                            stringResource(
                                R.string.metric_bed_wake,
                                Format.timeOfDay(chart.bedtime, is24Hour),
                                Format.timeOfDay(chart.wake, is24Hour),
                            ),
                            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun eventName(type: String): String = when (type.uppercase()) {
    "SLEEP" -> stringResource(R.string.metric_event_sleep)
    "RECOVERY" -> stringResource(R.string.metric_event_rest)
    "ACTIVITY" -> stringResource(R.string.metric_event_activity)
    "NAP" -> stringResource(R.string.metric_event_nap)
    else -> stringResource(R.string.metric_event_other)
}

// ---------------------------------------------------------------- range + history

/**
 * M3E connected button group (design.md §12): a row of ToggleButtons with the connected shapes, so the
 * checked range morphs to a pill. A segment tick on change; TalkBack reads it as a radio-style choice.
 */
@Composable
internal fun RangeSelector(
    ranges: List<DetailRange>,
    selected: DetailRange,
    onSelect: (DetailRange) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        ranges.forEachIndexed { i, range ->
            val long = stringResource(range.longRes())
            val isChecked = range == selected
            ToggleButton(
                checked = isChecked,
                onCheckedChange = {
                    if (!isChecked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(range)
                    }
                },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    ranges.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
                modifier = Modifier.weight(1f).semantics {
                    role = Role.RadioButton
                    this.selected = isChecked
                    contentDescription = long
                },
            ) {
                Text(stringResource(range.shortRes()), maxLines = 1)
            }
        }
    }
}

@StringRes
private fun DetailRange.shortRes(): Int = when (this) {
    DetailRange.D7 -> R.string.metric_range_7d
    DetailRange.D30 -> R.string.metric_range_30d
    DetailRange.D90 -> R.string.metric_range_90d
    DetailRange.Y1 -> R.string.metric_range_1y
    DetailRange.All -> R.string.metric_range_all
}

@StringRes
private fun DetailRange.longRes(): Int = when (this) {
    DetailRange.D7 -> R.string.metric_range_7d_long
    DetailRange.D30 -> R.string.metric_range_30d_long
    DetailRange.D90 -> R.string.metric_range_90d_long
    DetailRange.Y1 -> R.string.metric_range_1y_long
    DetailRange.All -> R.string.metric_range_all_long
}

/** X labels: day initials (7D), every 7th day (30D), month starts (90D), quarter starts (1Y weeks). */
private fun pointLabels(points: List<HistoryPoint>, range: DetailRange): List<String> {
    val locale = Format.locale()
    return points.mapIndexed { i, p ->
        when (range) {
            DetailRange.D7 -> p.start.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)

            DetailRange.D30 -> if ((points.size - 1 - i) % 7 ==
                0
            ) {
                Format.digits(p.start.dayOfMonth.toLong())
            } else {
                ""
            }

            DetailRange.D90 -> if (p.start.dayOfMonth ==
                1
            ) {
                p.start.month.getDisplayName(TextStyle.SHORT, locale)
            } else {
                ""
            }

            DetailRange.Y1, DetailRange.All -> {
                val prev = points.getOrNull(i - 1)
                val newMonth = prev == null || prev.end.month != p.end.month
                if (newMonth && (p.end.monthValue - 1) % 3 == 0 &&
                    i > 0
                ) {
                    p.end.month.getDisplayName(TextStyle.SHORT, locale)
                } else {
                    ""
                }
            }
        }
    }
}

/**
 * The History card's chart of [state]'s metric drawn as [chart]: Sleep's own chart with its
 * legend and score line, else bars (with the steps goal or the intensity 150 / week line), range
 * bars or a line. [onSelect] gets the index of the selected point in [points].
 */
@Composable
private fun HistoryChartOf(
    state: MetricDetailUiState,
    chart: HistoryChart,
    points: List<HistoryPoint>,
    labels: List<String>,
    highlight: Int?,
    band: ClosedFloatingPointRange<Double>?,
    tooltip: (Int) -> String,
    description: String,
    onSelect: (Int?) -> Unit,
) {
    val metric = state.metric
    val values = points.map { it.value }
    if (metric == DetailMetric.Sleep) {
        SleepHistoryChart(
            state = state,
            points = points,
            labels = labels,
            highlight = highlight,
            band = band,
            tooltip = tooltip,
            description = description,
            onSelect = onSelect,
        )
        SleepScoreLine(points, labels)
        return
    }
    when (chart) {
        HistoryChart.Bars -> {
            val (goal, goalLabel) = barGoal(state)
            SaltboardColumnChart(
                values = values,
                height = SaltboardSizes.chartOnDetail,
                color = seriesColor(metric),
                labels = labels,
                highlightIndex = highlight,
                goal = goal,
                goalLabel = goalLabel,
                yFormatter = { v -> io.github.saltboard.core.ui.chart.chartAxisNumber(v) },
                tooltip = tooltip,
                contentDescription = description,
                onSelect = onSelect,
                band = band,
            )
        }

        HistoryChart.RangeBars -> SaltboardRangeBarChart(
            lows = points.map { it.low },
            highs = values,
            height = SaltboardSizes.chartOnDetail,
            color = seriesColor(metric),
            labels = labels,
            highlightIndex = highlight,
            yRange = 0.0..100.0,
            tooltip = { i ->
                val unit = unitOf(metric).orEmpty()
                fun valueText(v: Double?) =
                    v?.let { "${formatValue(metric, it)} $unit".trim() } ?: "–"
                "${pointTitle(points[i])} · ${valueText(points[i].low)}–${valueText(values[i])}"
            },
            contentDescription = description,
            onSelect = onSelect,
        )

        HistoryChart.Line, HistoryChart.Points, HistoryChart.StepLine -> {
            val idx = values.indices.filter { values[it] != null }
            val secondaryIdx = if (metric == DetailMetric.Hrv || metric == DetailMetric.Spo2) {
                points.indices.filter { points[it].secondary != null }
            } else {
                emptyList()
            }
            SaltboardLineChart(
                x = idx.map { it.toDouble() },
                y = idx.map { values[it]!! },
                height = SaltboardSizes.chartOnDetail,
                color = seriesColor(metric),
                xRange = 0.0..(points.size - 1).coerceAtLeast(1).toDouble(),
                xLabels = labels.mapIndexedNotNull { i, t ->
                    if (t.isEmpty()) null else ChartLabel(i.toDouble(), t)
                },
                unit = unitOf(metric).orEmpty(),
                gapThreshold = if (chart == HistoryChart.Points) null else 1.5,
                band = band,
                showPoints = chart == HistoryChart.Points || idx.size <= 31,
                secondaryX = secondaryIdx.map { it.toDouble() },
                secondaryY = secondaryIdx.map { points[it].secondary!! },
                tooltip = { i -> tooltip(idx[i]) },
                contentDescription = description,
                onSelect = { i -> onSelect(idx.getOrNull(i)) },
            )
        }
    }
}

/**
 * The dashed line of a bar History chart and its label: the steps goal (the day's, else 10,000)
 * up to 90D, the intensity "150 / week" on 1Y, none for the other metrics.
 */
@Composable
private fun barGoal(state: MetricDetailUiState): Pair<Double?, String?> {
    val long = state.range.isLong
    return when (state.metric) {
        DetailMetric.Steps -> {
            val goal = if (long) null else state.history.goal[state.date] ?: STEP_GOAL_DEFAULT
            goal to stringResource(R.string.trends_goal)
        }

        DetailMetric.Intensity -> {
            val goal = if (long) WEEKLY_INTENSITY_GOAL else null
            goal to stringResource(R.string.metric_150_week, Format.integer(WEEKLY_INTENSITY_GOAL))
        }

        else -> null to null
    }
}

/** The steps goal line when Garmin sent no goal for the day. */
private const val STEP_GOAL_DEFAULT = 10_000.0

/** The intensity minutes a week the 1Y line marks (docs/health.md). */
private const val WEEKLY_INTENSITY_GOAL = 150.0

internal fun pointTitle(p: HistoryPoint): String {
    if (p.start == p.end) return Format.date(p.start, DateSkeleton.WEEKDAY_DAY_MONTH)
    val f = Format.formatter(DateSkeleton.DAY_MONTH)
    return "${p.start.format(f)} – ${p.end.format(f)}"
}

/**
 * History: title, the 7D/30D/90D/1Y selector right under it (it belongs to this chart), the
 * metric's [switch] when it has one, then the chart, a chart-sized placeholder while the range
 * loads, or the empty text. [chart] and [name] (the series TalkBack names) default to the
 * metric's; a switch passes the shown series' own.
 */
@Composable
internal fun HistoryCard(
    state: MetricDetailUiState,
    points: List<HistoryPoint>,
    hasValues: Boolean,
    onRange: (DetailRange) -> Unit,
    onShowDay: (LocalDate) -> Unit,
    switch: (@Composable () -> Unit)? = null,
    chart: HistoryChart = state.metric.chart,
    name: String? = null,
) {
    val metric = state.metric
    val unit = unitOf(metric).orEmpty()
    var selected by remember(points.size, state.range) { mutableStateOf<Int?>(null) }
    val labels = pointLabels(points, state.range)
    val highlight = MetricDetailMath.indexOf(points, state.date)
    fun valueText(v: Double?) = v?.let { "${formatValue(metric, it)} $unit".trim() } ?: "–"
    val tooltip: (
        Int,
    ) -> String = { i -> "${pointTitle(points[i])} · ${valueText(points[i].value)}" }
    val baseline = MetricDetailMath.baseline(state.history.primary, state.date)
    val band = MetricDetailMath.usualBand(metric, state.history, state.date, state.range)
    val description = historyDescription(metric, points, unit, band, name)

    val window = MetricDetailMath.window(state.date, state.range)
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            HistoryHeader(MetricDetailMath.rangeLabel(window, state.range))
            RangeSelector(metric.ranges, state.range, onRange)
            switch?.invoke()
            if (!hasValues) {
                // Grid lines, a centred chip and "—" stats (docs/ux-empty-states.md section 6).
                ChartPlaceholder(
                    loading = state.historyLoading,
                    emptyText = emptyRangeText(metric, state.range),
                    emptyHint = stringResource(R.string.metric_empty_range_hint)
                        .takeUnless { state.range.isLong },
                )
                if (!state.historyLoading) {
                    val dash = stringResource(R.string.today_value_missing)
                    StatsTiles(
                        listOf(
                            stringResource(R.string.metric_min) to dash,
                            stringResource(R.string.metric_avg) to dash,
                            stringResource(R.string.metric_max) to dash,
                        ),
                    )
                }
                return@Column
            }
            HistoryChartOf(
                state = state,
                chart = chart,
                points = points,
                labels = labels,
                highlight = highlight,
                band = band,
                tooltip = tooltip,
                description = description,
                onSelect = { selected = it },
            )
            historyLegend(metric, band)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (baseline == null && usesBaseline(metric) && metric == DetailMetric.HeartRate) {
                Text(
                    stringResource(R.string.metric_building_baseline),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Selected point + "Show day" (changes the selected date, the hero and the Day chart).
            selected?.let { i ->
                val p = points.getOrNull(i) ?: return@let
                SelectedPointRow(
                    tooltip(i),
                    MetricDetailMath.dayOf(p, state.today),
                    state.date,
                    onShowDay,
                )
            }
            // Min / Avg / Max belong to the range, so they sit inside its card (ux-metric-detail.md).
            MetricDetailMath.stats(window.days().map { state.history.primary[it] })?.let { stats ->
                val unitText = unitOf(metric)
                StatsTiles(
                    listOf(
                        stringResource(R.string.metric_min) to stats.min,
                        stringResource(R.string.metric_avg) to stats.avg,
                        stringResource(R.string.metric_max) to stats.max,
                    ).map { (label, v) ->
                        label to
                            listOfNotNull(formatValue(metric, v), unitText).joinToString(" ")
                    },
                )
            }
        }
    }
}

/** History card header: the title (a heading) and the resolved dates of the range at the end. */
@Composable
internal fun HistoryHeader(rangeText: String) {
    val title = stringResource(R.string.metric_history_title)
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            heading()
            contentDescription = "$title, $rangeText"
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(
            rangeText,
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The chart area while a range loads (a block of the chart's size) or when it has no data: the
 * chart's grid lines with a centred [emptyText] chip on `surface` and an optional [emptyHint]
 * under it (docs/ux-empty-states.md section 6).
 */
@Composable
internal fun ChartPlaceholder(
    loading: Boolean,
    emptyText: String = stringResource(R.string.metric_empty_range),
    emptyHint: String? = null,
) {
    if (loading) {
        ChartSkeleton()
    } else {
        val grid = MaterialTheme.colorScheme.outlineVariant
        Box(
            Modifier
                .fillMaxWidth()
                .height(SaltboardSizes.chartOnDetail)
                .drawBehind {
                    val stroke = 1.dp.toPx()
                    repeat(EMPTY_CHART_GRID_LINES) { i ->
                        val y = size.height * i / (EMPTY_CHART_GRID_LINES - 1)
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), stroke)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs)
                    .semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    emptyText,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                )
                if (emptyHint != null) {
                    Text(
                        emptyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Grid lines drawn in an empty chart area, top and bottom included. */
private const val EMPTY_CHART_GRID_LINES = 4

/** "No HRV readings in these 30 days"; "Nothing in the last year" for the long ranges. */
@Composable
private fun emptyRangeText(metric: DetailMetric, range: DetailRange): String = when (range) {
    DetailRange.Y1 -> stringResource(R.string.metric_empty_range_year)

    DetailRange.All -> stringResource(R.string.metric_empty_range_all)

    else -> stringResource(
        R.string.metric_empty_range_days,
        stringResource(metric.titleRes()),
        range.days,
    )
}

/** The scrubbed point's text and, when it is another day, "Show day". */
@Composable
internal fun SelectedPointRow(
    text: String,
    day: LocalDate,
    shownDate: LocalDate,
    onShowDay: (LocalDate) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            modifier = Modifier.weight(1f),
        )
        if (day != shownDate) {
            TextButton(onClick = { onShowDay(day) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.metric_show_day))
            }
        }
    }
}

/** Equal stats tiles (label over value) on `surfaceContainer`, inside the History card. */
@Composable
internal fun StatsTiles(tiles: List<Pair<String, String>>) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        tiles.forEach { (label, value) ->
            Column(
                Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SaltboardSpacing.s)
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AutoSizeNumber(value, style = MaterialTheme.typography.titleLarge.metricNumber())
            }
        }
    }
}

@Composable
private fun SleepScoreLine(points: List<HistoryPoint>, labels: List<String>) {
    val idx = points.indices.filter { points[it].secondary != null }
    if (idx.size < 2) return
    Text(
        stringResource(R.string.metric_sleep_score),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SaltboardLineChart(
        x = idx.map { it.toDouble() },
        y = idx.map { points[it].secondary!! },
        xRange = 0.0..(points.size - 1).coerceAtLeast(1).toDouble(),
        xLabels = labels.mapIndexedNotNull { i, t ->
            if (t.isEmpty()) null else ChartLabel(i.toDouble(), t)
        },
        gapThreshold = 1.5,
        tooltip = { i ->
            "${pointTitle(points[idx[i]])} · ${Format.integer(points[idx[i]].secondary)}"
        },
    )
}

/**
 * The History chart's legend under it: what the shaded usual [band] is (resting HR), or what
 * HRV's and SpO2's lines are; null when there is nothing to explain. Sleep draws its own
 * [ChartLegend] ([SleepHistoryChart]).
 */
@Composable
private fun historyLegend(metric: DetailMetric, band: ClosedFloatingPointRange<Double>?): String? =
    when (metric) {
        DetailMetric.HeartRate -> band?.let { stringResource(R.string.metric_legend_usual_band) }

        DetailMetric.Hrv -> stringResource(R.string.metric_legend_hrv)

        DetailMetric.Spo2 -> stringResource(R.string.metric_legend_spo2)

        else -> null
    }

/**
 * TalkBack summary of the History chart, with the usual [band] when one is drawn; [seriesName]
 * names the shown series when it is not the metric itself (Body Battery's overnight charge).
 */
@Composable
private fun historyDescription(
    metric: DetailMetric,
    points: List<HistoryPoint>,
    unit: String,
    band: ClosedFloatingPointRange<Double>?,
    seriesName: String? = null,
): String {
    val stats = MetricDetailMath.stats(points.map { it.value })
    val name = seriesName ?: stringResource(metric.titleRes())
    if (stats == null) return stringResource(R.string.trends_chart_desc_empty, name)
    val spokenUnit = unitSpoken(metric) ?: unit
    fun v(x: Double) = "${formatValue(metric, x)} $spokenUnit".trim()
    val summary = pluralStringResource(
        R.plurals.metric_history_desc,
        points.size,
        name,
        points.size,
        v(stats.avg),
        v(stats.min),
        v(stats.max),
    )
    return band?.let {
        describeUsualRange(summary, formatValue(metric, it.start), v(it.endInclusive))
    } ?: summary
}

// ---------------------------------------------------------------- stats + about

/**
 * What the metric is, Garmin's sleep-need explanation (sleep; the adjustment notes are on the
 * Sleep coach card) and the footer.
 */
@Composable
private fun AboutCard(metric: DetailMetric) {
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.metric_about_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(metric.aboutRes()), style = MaterialTheme.typography.bodyMedium)
            if (metric == DetailMetric.Sleep) {
                Text(
                    stringResource(R.string.metric_about_sleep_need),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (metric == DetailMetric.Weight) {
                Text(
                    stringResource(R.string.composition_about),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                stringResource(R.string.trends_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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

// ---------------------------------------------------------------- per-metric text

@StringRes
internal fun DetailMetric.titleRes(): Int = when (this) {
    DetailMetric.HeartRate -> R.string.metric_title_heart_rate
    DetailMetric.Hrv -> R.string.metric_title_hrv
    DetailMetric.BodyBattery -> R.string.metric_body_battery
    DetailMetric.Stress -> R.string.metric_stress
    DetailMetric.Spo2 -> R.string.metric_title_spo2
    DetailMetric.Sleep -> R.string.trends_sleep_title
    DetailMetric.Steps -> R.string.metric_steps
    DetailMetric.Intensity -> R.string.metric_intensity_minutes
    DetailMetric.ActiveKcal -> R.string.metric_active_kcal
    DetailMetric.Distance -> R.string.metric_distance
    DetailMetric.Weight -> R.string.trends_weight_title
    DetailMetric.Vo2Max -> R.string.fitness_vo2max
    DetailMetric.FitnessAge -> R.string.fitness_age
}

@StringRes
private fun DetailMetric.aboutRes(): Int = when (this) {
    DetailMetric.HeartRate -> R.string.metric_about_heart_rate
    DetailMetric.Hrv -> R.string.metric_about_hrv
    DetailMetric.BodyBattery -> R.string.metric_about_body_battery
    DetailMetric.Stress -> R.string.metric_about_stress
    DetailMetric.Spo2 -> R.string.metric_about_spo2
    DetailMetric.Sleep -> R.string.metric_about_sleep
    DetailMetric.Steps -> R.string.metric_about_steps
    DetailMetric.Intensity -> R.string.metric_about_intensity
    DetailMetric.ActiveKcal -> R.string.metric_about_active_kcal
    DetailMetric.Distance -> R.string.metric_about_distance
    DetailMetric.Weight -> R.string.metric_about_weight
    DetailMetric.Vo2Max -> R.string.fitness_about_vo2
    DetailMetric.FitnessAge -> R.string.fitness_about_age
}

@Composable
internal fun unitOf(metric: DetailMetric): String? = when (metric) {
    DetailMetric.HeartRate -> stringResource(R.string.unit_bpm)
    DetailMetric.Hrv -> stringResource(R.string.unit_ms)
    DetailMetric.Spo2 -> "%"
    DetailMetric.Intensity -> stringResource(R.string.unit_min)
    DetailMetric.ActiveKcal -> stringResource(R.string.unit_kcal)
    DetailMetric.Distance -> LocalUnitSystem.current.distanceUnit.symbol
    DetailMetric.Weight -> LocalUnitSystem.current.weightUnit.symbol
    DetailMetric.Vo2Max -> stringResource(R.string.unit_vo2max)
    DetailMetric.FitnessAge -> stringResource(R.string.fitness_unit_years)
    else -> null
}

/** Units spelled out for TalkBack (design.md 8). */
@Composable
internal fun unitSpoken(metric: DetailMetric): String? = when (metric) {
    DetailMetric.HeartRate -> stringResource(R.string.metric_unit_bpm_spoken)
    DetailMetric.Hrv -> stringResource(R.string.metric_unit_ms_spoken)
    DetailMetric.Spo2 -> stringResource(R.string.metric_unit_percent_spoken)
    DetailMetric.Intensity -> stringResource(R.string.metric_unit_min_spoken)
    DetailMetric.Distance -> unitWord(LocalUnitSystem.current.distanceUnit)
    DetailMetric.Weight -> unitWord(LocalUnitSystem.current.weightUnit)
    DetailMetric.Vo2Max -> stringResource(R.string.fitness_unit_vo2max_spoken)
    DetailMetric.FitnessAge -> stringResource(R.string.fitness_unit_years)
    else -> null
}

/** Sleep values are hours -> "7h 32m"; distance and weight 1 decimal; everything else integer. */
internal fun formatValue(metric: DetailMetric, value: Double): String = when (metric) {
    DetailMetric.Sleep -> Format.duration(value * 3600)

    DetailMetric.Distance, DetailMetric.Weight, DetailMetric.Vo2Max, DetailMetric.FitnessAge -> Format.decimal(
        value,
    )

    else -> Format.integer(value)
}

private fun signed(delta: Double, magnitude: String): String = when {
    delta > 0 -> "+$magnitude"
    delta < 0 -> "−$magnitude"
    else -> magnitude
}

/**
 * A Body Battery event's [impact] as a signed whole number in the locale's digits: `+12`, `−5`
 * (a true minus sign), `0`.
 */
internal fun eventImpactText(impact: Int): String =
    signed(impact.toDouble(), Format.integer(abs(impact)))

private fun formatDelta(metric: DetailMetric, delta: Double): String =
    signed(delta, formatValue(metric, abs(delta)))
