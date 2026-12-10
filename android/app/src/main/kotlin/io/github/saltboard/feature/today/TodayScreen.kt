// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalShowWeight
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.RelativeDay
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.components.CountUp
import io.github.saltboard.core.ui.components.FailedCard
import io.github.saltboard.core.ui.components.FitnessCard
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.PeriodBarLabels
import io.github.saltboard.core.ui.components.PeriodBarState
import io.github.saltboard.core.ui.components.SaltboardDatePickerDialog
import io.github.saltboard.core.ui.components.SaltboardPeriodTopBar
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.fitnessChangeText
import io.github.saltboard.core.ui.freshnessText
import io.github.saltboard.core.ui.glass.SaltboardScreenContent
import io.github.saltboard.core.ui.glass.saltboardScaffoldInsets
import io.github.saltboard.core.ui.glass.withGlassChrome
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.rememberPageListState
import io.github.saltboard.core.ui.rememberPagedScrollMemory
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** How far back the day pager goes (product.md: 3 years). */
private const val MAX_DAYS_BACK = 3 * 366

/** While Today stays visible, stale data is refreshed this often (TODO "smart auto-refresh"). */
private const val VISIBLE_REFRESH_MILLIS = 10 * 60_000L

/**
 * TODAY (product.md "Today", docs/ux-period-navigation.md): pinned period top bar (date title opens the
 * picker, ⟲ ‹ › actions), a day pager (swipe right for earlier days), pull-to-refresh, and the cards in
 * priority order. Each card loads on its own: its skeleton until its parts arrive, hidden when they have
 * no data, an inline Retry when they failed (android/docs/architecture.md section 3).
 *
 * The same screen is the pushed Day screen of the Month calendar: [initialDate] is the day, [onBack] shows a
 * back arrow and no settings (the nav bar is hidden there). [reselectSignal] changes when the Today tab is tapped
 * again: it jumps to today, or scrolls to the top when already there.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScreen(
    onOpenActivity: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    initialDate: LocalDate? = null,
    onBack: (() -> Unit)? = null,
    reselectSignal: Int = 0,
    onOpenMetric: (DetailMetric, LocalDate, DetailRange) -> Unit = { _, _, _ -> },
    updateBanner: (@Composable () -> Unit)? = null,
) {
    val viewModel = saltboardViewModel(key = initialDate?.let { "day-$it" }) {
        TodayViewModel(
            it.repository,
            initialDate = initialDate,
            prefetcher = it.prefetcher,
            compute = it.dispatchers.compute,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Back in the foreground / tab shown: refetch what is stale; every 10 min while visible.
    AutoRefreshEffect(
        periodicMillis = VISIBLE_REFRESH_MILLIS,
        onRefreshIfStale = viewModel::refreshIfStale,
    )
    // Prefetch the neighbouring days only while this screen is visible.
    VisibilityEffect(onVisible = viewModel::onVisible, onHidden = viewModel::onHidden)
    val snackbar = remember { SnackbarHostState() }
    val errorText = state.content.error?.let { stringResource(it.messageRes()) }
    val retryLabel = stringResource(R.string.action_retry)
    val hasData = state.content.data != null
    LaunchedEffect(errorText) {
        if (errorText != null && hasData) {
            val result = snackbar.showSnackbar(errorText, actionLabel = retryLabel)
            if (result == SnackbarResult.ActionPerformed) viewModel.refresh()
        }
    }
    // Swiping or stepping to another day keeps the reader's place; only the tab bar resets it.
    val scrollMemory = rememberPagedScrollMemory()
    // Only react to taps made while this screen is shown (the counter survives tab switches).
    var handledReselect by rememberSaveable { mutableIntStateOf(reselectSignal) }
    LaunchedEffect(reselectSignal) {
        if (reselectSignal == handledReselect) return@LaunchedEffect
        handledReselect = reselectSignal
        scrollMemory.reset()
        if (viewModel.state.value.isToday) {
            scrollMemory.current?.animateScrollToItem(0)
        } else {
            viewModel.goToToday()
        }
    }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardPeriodTopBar(
                state = dayBarState(state),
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
                onSettings = if (onBack == null) onOpenSettings else null,
                scrollBehavior = scrollBehavior,
                onRefresh = viewModel::refresh,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            DayPager(
                state = state,
                scrollMemory = scrollMemory,
                // Today's tiles open their metric at 30D, keeping the shown date (docs/ux-metric-detail.md).
                onOpenMetric = { metric ->
                    onOpenMetric(
                        metric,
                        state.date,
                        if (metric.isFitnessEstimate) DetailRange.D90 else DetailRange.D30,
                    )
                },
                onShowDate = viewModel::showDate,
                onRefresh = viewModel::refresh,
                onOpenActivity = onOpenActivity,
                onToday = viewModel::goToToday,
                // The update card (ADR 0011) only on the Today tab, never on a pushed day.
                updateBanner = if (onBack == null) updateBanner else null,
            )
            // One refresh indicator at a time: a user pull shows the pull-to-refresh indicator only,
            // a refresh of shown data started by the app shows the wavy bar under the top bar.
            SaltboardRefreshBar(
                visible = state.content.isRefreshing && !state.isUserRefresh,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }

    if (showPicker) {
        SaltboardDatePickerDialog(
            selected = state.date,
            min = state.today.minusDays(MAX_DAYS_BACK.toLong()),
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

@Composable
private fun dayBarState(state: TodayUiState): PeriodBarState {
    val title = PeriodTitles.day(state.date, state.today)
    val relativeText = when (title.relative) {
        RelativeDay.Today -> stringResource(R.string.period_today)
        RelativeDay.Yesterday -> stringResource(R.string.period_yesterday)
        null -> null
    }
    return PeriodBarState(
        title = relativeText ?: title.date,
        subtitle = if (relativeText != null) title.date else stringResource(R.string.period_day),
        order = state.date.toEpochDay(),
        isCurrent = state.isToday,
        canGoBack = state.date.isAfter(state.today.minusDays(MAX_DAYS_BACK.toLong())),
        canGoForward = state.canGoForward,
        freshness = freshnessText(state.shownUpdatedAtMillis, state.offline),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPager(
    state: TodayUiState,
    scrollMemory: PagedScrollMemory,
    onOpenMetric: (DetailMetric) -> Unit,
    onShowDate: (LocalDate) -> Unit,
    onRefresh: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onToday: () -> Unit,
    updateBanner: (@Composable () -> Unit)? = null,
) {
    // The rings fill once per day: on the first show of today, not on swipes, scroll-back or refresh.
    var ringsFilledOn by rememberSaveable { mutableStateOf("") }
    val today = state.today
    fun pageOf(date: LocalDate) =
        ChronoUnit.DAYS.between(date, today).toInt().coerceIn(0, MAX_DAYS_BACK)
    val pagerState = rememberPagerState(initialPage = pageOf(state.date)) { MAX_DAYS_BACK + 1 }
    val currentToday by rememberUpdatedState(today)
    val showDate by rememberUpdatedState(onShowDate)

    // Swipe -> date.
    LaunchedEffect(pagerState) {
        snapshotFlow {
            pagerState.settledPage
        }.collect { page -> showDate(currentToday.minusDays(page.toLong())) }
    }
    // Arrows / picker / "Today" -> page.
    LaunchedEffect(state.date, today) {
        val target = pageOf(state.date)
        if (pagerState.currentPage != target && !pagerState.isScrollInProgress) {
            if (abs(pagerState.currentPage - target) <=
                3
            ) {
                pagerState.animateScrollToPage(target)
            } else {
                pagerState.scrollToPage(target)
            }
        }
    }

    SaltboardPullToRefreshBox(
        isRefreshing = state.content.isRefreshing && state.isUserRefresh,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        HorizontalPager(
            state = pagerState,
            reverseLayout = true,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val pageDate = today.minusDays(page.toLong())
            // Every page, the previews included, opens at the reader's place (PagedScrollMemory).
            val pageListState = scrollMemory.rememberPageListState(pageDate)
            if (pageDate == state.date) {
                DayContent(
                    state,
                    pageListState,
                    scrollMemory,
                    onOpenMetric,
                    onRefresh,
                    onOpenActivity,
                    onToday,
                    ringsFilledOn = ringsFilledOn,
                    onRingsFilled = { ringsFilledOn = it },
                    updateBanner = updateBanner,
                )
            } else {
                // A neighbouring day already built (prefetched or seen before) is drawn during the swipe;
                // only a day with nothing cached shows the skeleton.
                val neighbour = state.neighbours[pageDate]
                if (neighbour != null) {
                    DayContent(
                        state.neighbourPage(pageDate, neighbour),
                        pageListState,
                        null,
                        onOpenMetric,
                        onRefresh,
                        onOpenActivity,
                        onToday,
                        ringsFilledOn = ringsFilledOn,
                        onRingsFilled = { ringsFilledOn = it },
                    )
                } else {
                    TodayLoading(isToday = pageDate == today)
                }
            }
        }
    }
}

private fun abs(v: Int) = if (v < 0) -v else v

/**
 * One day's page: the skeleton until its first data, then the cards in [listState].
 *
 * @param scrollMemory set for the day on screen (not the swipe previews): records the reader's
 *   place for the next day.
 */
@Composable
private fun DayContent(
    state: TodayUiState,
    listState: LazyListState,
    scrollMemory: PagedScrollMemory?,
    onOpenMetric: (DetailMetric) -> Unit,
    onRefresh: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onToday: () -> Unit,
    ringsFilledOn: String,
    onRingsFilled: (String) -> Unit,
    updateBanner: (@Composable () -> Unit)? = null,
) {
    // Re-read on every composition: the morning card and the evening line depend on the wall clock.
    val now = LocalTime.now()
    val dayState = state.dayState(now)
    // Never an empty screen (docs/ux-empty-states.md section 1): the page skeleton until the first
    // part arrives, then the day's full layout with a skeleton per card still loading; an error
    // without any data still draws it, with "—" and a hint card.
    val model = state.content.data
        ?: state.content.error?.takeUnless { it.requiresLogin }?.let {
            TodayModelBuilder.unknown(state.date, it)
        }
    if (model == null) {
        TodayLoading(state.isToday)
        return
    }
    // Only real cards record the position: the one-card skeleton above would clamp it to 0.
    scrollMemory?.TrackPosition(listState)
    val day = state.date.toString()
    // Decided once per composition of this day's cards, so marking it played does not stop the
    // fill.
    val animateFill = remember(day) { state.isToday && ringsFilledOn != day }
    LaunchedEffect(day) { if (animateFill) onRingsFilled(day) }
    TodayUpdatedAnnouncement(day, dayState.hint)
    val countUp = rememberHintReplaced(day, dayState.hint)
    DayCards(
        model,
        state,
        dayState,
        now,
        animateFill,
        countUp,
        listState,
        onOpenMetric,
        onRefresh,
        onOpenActivity,
        onToday,
        updateBanner = updateBanner,
    )
}

/**
 * True once a refresh has replaced the hint card of [day] with data ([CountUp.replacesHint]): the
 * hero's numbers count up. Decided during composition, so the first frame without the hint already
 * starts from 0. Stays true until the hint state of the day changes again; a new day starts false.
 */
@Composable
private fun rememberHintReplaced(day: String, hint: DayHint?): Boolean {
    val last = remember(day) { HintHolder(hint) }
    return remember(day, hint) {
        val replaced = CountUp.replacesHint(last.hint, hint)
        last.hint = hint
        replaced
    }
}

/** The hint the day showed last, for [rememberHintReplaced]. */
private class HintHolder(var hint: DayHint?)

/**
 * Says "Today updated." once when a refresh replaces the hint card of [day] with data
 * (docs/ux-empty-states.md section 7). A hint that appears after a failed refresh is announced by
 * the snackbar instead. Uses the deprecated `announceForAccessibility`: there is no replacement for
 * a one-off polite announcement.
 */
@Suppress("DEPRECATION")
@Composable
private fun TodayUpdatedAnnouncement(day: String, hint: DayHint?) {
    val view = LocalView.current
    val text = stringResource(R.string.today_updated_announcement)
    var shownHint by remember(day) { mutableStateOf(hint) }
    LaunchedEffect(day, hint) {
        if (shownHint != null && hint == null) view.announceForAccessibility(text)
        shownHint = hint
    }
}

/**
 * The skeleton in the final layout (docs/ux-home.md section 7, docs/ux-empty-states.md section 2):
 * the same list padding, the same attribution header (with its surf band) and the same gaps as
 * [DayCards], so the rings do not move when the data arrives. [isToday] picks the TalkBack label of
 * the one loading node.
 */
@Composable
private fun TodayLoading(isToday: Boolean) {
    val label = stringResource(if (isToday) R.string.today_loading else R.string.today_loading_day)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = dayListPadding(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
    ) {
        item(key = "source") { DaySourceHeader() }
        item(key = "skeleton") { TodaySkeleton(Modifier.loadingCard(label)) }
    }
}

/**
 * Content padding of the day list. Shared by [DayCards] and [TodayLoading] so the skeleton and the
 * loaded cards start at the same height.
 */
@Composable
private fun dayListPadding(): PaddingValues = PaddingValues(
    start = SaltboardSpacing.gutter,
    end = SaltboardSpacing.gutter,
    top = DAY_LIST_TOP,
    bottom = SaltboardSpacing.l,
).withGlassChrome()

/** Space between the top bar and the attribution row. */
private val DAY_LIST_TOP = SaltboardSpacing.xs

/**
 * The data-source attribution above the fold, under the top bar (Garmin API Brand Guidelines):
 * plain text on `surface`; the surf art lives inside the hero card (docs/ux-art.md §6.1).
 * The one source of this header's height for both the loaded day and the skeleton.
 */
@Composable
private fun DaySourceHeader() {
    GarminSourceLabel()
}

/**
 * The day's cards in the fixed order of docs/ux-home.md (D1): above the fold the hero, the
 * hint/sleep slot, the vitals row and the activities; below it the insights, heart rate, Body
 * Battery & stress, Fitness, more vitals and weight. The hero and the vitals row are always drawn
 * (docs/ux-empty-states.md section 4); a whole-day hint card of [dayState] stands in for the sleep
 * card.
 */
@Composable
private fun DayCards(
    model: TodayModel,
    state: TodayUiState,
    dayState: DayDataState,
    now: LocalTime,
    animateFill: Boolean,
    countUp: Boolean,
    listState: LazyListState,
    onOpen: (DetailMetric) -> Unit,
    onRefresh: () -> Unit,
    onOpenActivity: (Long) -> Unit,
    onToday: () -> Unit,
    updateBanner: (@Composable () -> Unit)? = null,
) {
    val isToday = state.isToday
    val context = LocalContext.current
    val showTonight = TodayModelBuilder.showTonightLine(isToday, now)
    val missing = missingReason(dayState, isToday)
    val hint = dayState.hint
    // Without data and without a cache, the parts below the fold that failed stay hidden (one hint
    // is enough).
    val unreachable = dayState.isUnreachable
    val showWeight = LocalShowWeight.current
    val motion = MaterialTheme.motionScheme
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = dayListPadding(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
    ) {
        item(key = "source") { DaySourceHeader() }
        // Update recommended / available (ADR 0011): on today's page only, above the day's cards.
        if (isToday && updateBanner != null) {
            item(key = "update") {
                Box(
                    Modifier.animateItem(
                        fadeInSpec = motion.defaultEffectsSpec(),
                        placementSpec = motion.defaultSpatialSpec(),
                        fadeOutSpec = motion.defaultEffectsSpec(),
                    ),
                ) { updateBanner() }
            }
        }
        item(key = "hero") {
            if (model.heroLoading) {
                HeroSkeleton(Modifier.loadingCard(stringResource(R.string.today_loading_hero)))
            } else {
                HeroCard(
                    model.hero,
                    isToday = isToday,
                    animateFill = animateFill,
                    onOpen = onOpen,
                    missing = missing,
                    caloriesCaption = caloriesCaption(dayState, model.hero.calories, isToday),
                    zeroDay = hint != null,
                    stepsSyncing = isToday && state.stepsSyncing,
                    countUp = countUp,
                )
            }
        }
        when (sleepSlot(model, dayState)) {
            SleepSlot.Hint -> item(key = "hint") {
                // Leaves with a fade + size change when a refresh brings the data
                // (ux-empty-states.md 3).
                DayHintCard(
                    hint = checkNotNull(hint),
                    date = state.date,
                    rateLimitedUntilMillis =
                        (dayState as? DayDataState.RateLimitedNoCache)?.retryAtMillis,
                    onOpenGarminConnect = { openGarminConnectApp(context) },
                    onRetry = onRefresh,
                    onToday = onToday,
                    modifier = Modifier.animateItem(
                        fadeInSpec = motion.defaultEffectsSpec(),
                        placementSpec = motion.defaultSpatialSpec(),
                        fadeOutSpec = motion.defaultEffectsSpec(),
                    ),
                )
            }

            SleepSlot.MorningCard -> item(key = "sleep-not-synced") {
                SleepNotSyncedCard { openGarminConnectApp(context) }
            }

            SleepSlot.Skeleton -> item(key = "sleep") {
                SleepSkeleton(Modifier.loadingCard(stringResource(R.string.today_loading_sleep)))
            }

            SleepSlot.NoSleep -> item(key = "sleep-none") { NoSleepCard(isToday, onOpen) }

            SleepSlot.Card -> section("sleep", model.sleep, R.string.today_sleep_title, onRefresh) {
                SleepCard(it, showTonight, onOpen)
            }
        }
        item(key = "vitals") {
            if (model.vitalsLoading) {
                VitalsSkeleton(Modifier.loadingCard(stringResource(R.string.today_loading_vitals)))
            } else {
                VitalsRow(model.vitals, onOpen, missing)
            }
        }
        val latest = state.latestActivity
        when {
            dayState == DayDataState.NewUser -> item(key = "activities-none") {
                NoActivitiesYetCard()
            }

            model.activities is Section.Loading -> item(key = "activities") {
                ActivitiesSkeleton(
                    Modifier.loadingCard(stringResource(R.string.today_loading_activities)),
                )
            }

            model.activities is Section.Hidden && latest != null -> item(key = "latest-activity") {
                ActivitiesCard(
                    listOf(latest.row),
                    onOpenActivity,
                    title = stringResource(R.string.today_latest_activity),
                    subtitle = latest.date
                        ?.let { Format.date(it, DateSkeleton.DAY_TITLE) }
                        .orEmpty(),
                    showDayInRow = true,
                )
            }

            unreachable && model.activities is Section.Failed -> Unit

            else -> section(
                "activities",
                model.activities,
                R.string.today_activities_title,
                onRefresh,
            ) {
                ActivitiesCard(it, onOpenActivity, totals = model.activityTotals)
            }
        }
        if (model.insights.isNotEmpty()) {
            item(key = "insights") { InsightsCard(model.insights) }
        }
        section("hr", model.heartRate.shownOnly(unreachable), R.string.today_hr_title, onRefresh) {
            HeartRateCard(it, onOpen)
        }
        section(
            "bb-stress",
            model.bodyBatteryStress.shownOnly(unreachable),
            R.string.today_bb_stress_title,
            onRefresh,
        ) {
            BodyBatteryStressCard(it, onOpen)
        }
        state.fitness?.let { fitness ->
            item(key = "fitness") {
                // Today opens the fitness details at 90D (ux-fitness-metrics.md section 2.1).
                FitnessCard(
                    model = fitness,
                    changeText = { change -> fitnessChangeText(change, DetailRange.D90) },
                    onOpenVo2Max = { onOpen(DetailMetric.Vo2Max) },
                    onOpenFitnessAge = { onOpen(DetailMetric.FitnessAge) },
                )
            }
        }
        section(
            "more-vitals",
            model.moreVitals.shownOnly(unreachable),
            R.string.today_more_vitals_title,
            onRefresh,
        ) {
            MoreVitalsCard(it, onOpen)
        }
        section(
            "weight",
            if (showWeight) model.weight.shownOnly(unreachable) else Section.Hidden,
            R.string.today_weight_title,
            onRefresh,
        ) {
            WeightCard(it, onOpen)
        }
        item(key = "disclaimer") {
            Text(
                stringResource(R.string.today_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = SaltboardSpacing.xs),
            )
        }
    }
}

/**
 * One TalkBack node for a skeleton: "Loading sleep" for a card, "Loading today" for the page
 * (docs/ux-empty-states.md section 2). Its blocks are not read, and nothing is announced when
 * the card arrives.
 */
private fun Modifier.loadingCard(label: String): Modifier =
    clearAndSetSemantics { contentDescription = label }

/**
 * This section, or hidden when it failed while the whole day is unreachable (the hint card
 * explains).
 */
private fun <T> Section<T>.shownOnly(unreachable: Boolean): Section<T> =
    if (unreachable && this is Section.Failed) Section.Hidden else this

private fun <T> androidx.compose.foundation.lazy.LazyListScope.section(
    key: String,
    section: Section<T>,
    titleRes: Int,
    onRetry: () -> Unit,
    content: @Composable (T) -> Unit,
) {
    when (section) {
        // Below the fold a card appears in its fixed slot once loaded; above the fold the
        // callers draw the card's own skeleton instead.
        Section.Loading, Section.Hidden -> Unit

        is Section.Failed -> item(key = key) { FailedCard(stringResource(titleRes), onRetry) }

        is Section.Shown -> item(key = key) { content(section.value) }
    }
}
