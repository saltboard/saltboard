// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.localTime
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.PeriodKind
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.SourceStatus
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.components.BarPeriod
import io.github.saltboard.core.ui.components.BarPeriodActions
import io.github.saltboard.core.ui.components.CountUp
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.RefreshMessages
import io.github.saltboard.core.ui.components.SaltboardDatePickerDialog
import io.github.saltboard.core.ui.components.SaltboardMainTopBar
import io.github.saltboard.core.ui.components.SaltboardPeriodPager
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.announcePolitely
import io.github.saltboard.core.ui.components.dayBarLabels
import io.github.saltboard.core.ui.components.loadingCard
import io.github.saltboard.core.ui.components.rememberTopBarScroll
import io.github.saltboard.core.ui.components.showBar
import io.github.saltboard.core.ui.rememberPageListState
import io.github.saltboard.core.ui.rememberPagedScrollMemory
import io.github.saltboard.core.ui.rememberSourceStatus
import io.github.saltboard.core.ui.session.SessionNotices
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.di.saltboardViewModel
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** How far back the day pager goes (product.md: 3 years). */
private const val MAX_DAYS_BACK = 3 * 366

/** While Today stays visible, stale data is refreshed this often (smart auto-refresh). */
private const val VISIBLE_REFRESH_MILLIS = 10 * 60_000L

/**
 * TODAY (product.md "Today", docs/ux-period-navigation.md): the top bar (its title opens the
 * picker, ‹ › change the day), a day pager (swipe right for earlier days), pull-to-refresh, and the cards in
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
    onOpenJoined: (Long) -> Unit,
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
            it.outings,
            initialDate = initialDate,
            clock = it.clock,
            prefetcher = it.prefetcher,
            compute = it.dispatchers.compute,
            showWeight = it.preferences.showWeight,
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
    val edits = viewModel.sessionEdits
    val notice by edits.notice.collectAsStateWithLifecycle()
    SessionNotices(notice, snackbar, edits::undo, edits::noticeShown, onOpenJoined)
    val unreachable = state.dayState(LocalAppClock.current.localTime()).isUnreachable
    RefreshMessages(
        error = state.content.error,
        offline = state.offline,
        explained = unreachable || state.content.data == null,
        snackbar = snackbar,
        onRetry = viewModel::refresh,
    )
    // Swiping or stepping to another day keeps the reader's place; only the tab bar resets it.
    val scrollMemory = rememberPagedScrollMemory()
    // Only react to taps made while this screen is shown (the counter survives tab switches).
    var handledReselect by rememberSaveable { mutableIntStateOf(reselectSignal) }
    val topBarScroll = rememberTopBarScroll()
    LaunchedEffect(reselectSignal) {
        if (reselectSignal == handledReselect) return@LaunchedEffect
        handledReselect = reselectSignal
        scrollMemory.reset()
        topBarScroll?.showBar()
        if (viewModel.state.value.isToday) {
            scrollMemory.current?.animateScrollToItem(0)
        } else {
            viewModel.goToToday()
        }
    }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val oldest = state.today.minusDays(MAX_DAYS_BACK.toLong())

    Scaffold(
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            val title = PeriodTitles.dayBar(state.date, state.today)
            SaltboardMainTopBar(
                title = title.firstLine(),
                subtitle = title.detail,
                period = BarPeriod(
                    order = state.date.toEpochDay(),
                    kind = PeriodKind.Day,
                    isCurrent = state.isToday,
                    canGoBack = state.date.isAfter(oldest),
                    canGoForward = state.canGoForward,
                    labels = dayBarLabels(state.date),
                    actions = BarPeriodActions(
                        onOpenPicker = { showPicker = true },
                        onPrevious = viewModel::previousDay,
                        onNext = viewModel::nextDay,
                        onGoToCurrent = viewModel::goToToday,
                    ),
                ),
                onBack = onBack,
                onSettings = if (onBack == null) onOpenSettings else null,
                scroll = topBarScroll,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            DayPager(
                state = state,
                scrollMemory = scrollMemory,
                topBarScroll = topBarScroll,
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
                onOpenActivity = { id ->
                    if (state.isJoined(id)) onOpenJoined(id) else onOpenActivity(id)
                },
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
            min = oldest,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPager(
    state: TodayUiState,
    scrollMemory: PagedScrollMemory,
    topBarScroll: TopAppBarScrollBehavior?,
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

    SaltboardPullToRefreshBox(
        isRefreshing = state.content.isRefreshing && state.isUserRefresh,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        topBarScroll = topBarScroll,
    ) {
        SaltboardPeriodPager(
            page = pageOf(state.date),
            pageCount = MAX_DAYS_BACK + 1,
            onSettle = { page -> onShowDate(today.minusDays(page.toLong())) },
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
                    TodayLoading(isToday = pageDate == today, onRefresh)
                }
            }
        }
    }
}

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
    val now = LocalAppClock.current.localTime()
    val dayState = state.dayState(now)
    // Never an empty screen (docs/ux-empty-states.md section 1): the page skeleton until the first
    // part arrives, then the day's full layout with a skeleton per card still loading; an error
    // without any data still draws it, with "—" and a hint card.
    val model = state.content.data
        ?: state.content.error?.takeUnless { it.requiresLogin }?.let {
            TodayModelBuilder.unknown(state.date, it)
        }
    if (model == null) {
        TodayLoading(state.isToday, onRefresh)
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
 * [RefreshMessages] instead.
 */
@Composable
private fun TodayUpdatedAnnouncement(day: String, hint: DayHint?) {
    val view = LocalView.current
    val text = stringResource(R.string.today_updated_announcement)
    var shownHint by remember(day) { mutableStateOf(hint) }
    LaunchedEffect(day, hint) {
        if (shownHint != null && hint == null) view.announcePolitely(text)
        shownHint = hint
    }
}

/**
 * The skeleton in the final layout (docs/ux-home.md section 7, docs/ux-empty-states.md section 2):
 * the same list padding, the same attribution line and the same gaps as
 * [DayCards], so the rings do not move when the data arrives. [isToday] picks the TalkBack label of
 * the one loading node.
 */
@Composable
private fun TodayLoading(isToday: Boolean, onRefresh: () -> Unit) {
    val label = stringResource(if (isToday) R.string.today_loading else R.string.today_loading_day)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = dayListPadding(),
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
    ) {
        item(key = "source") { DataSourceLine(status = null, onRefresh) }
        item(key = "skeleton") { TodaySkeleton(Modifier.loadingCard(label)) }
    }
}

/**
 * What the attribution line says about the shown day next to its source; nothing about a day that
 * could not be loaded, which the hint card explains.
 */
@Composable
internal fun daySourceStatus(state: TodayUiState, dayState: DayDataState): SourceStatus? =
    rememberSourceStatus(
        state.shownUpdatedAtMillis,
        state.offline,
        refreshing = state.content.isRefreshing,
    ).takeUnless { dayState.isUnreachable }

/**
 * Content padding of the day list. Shared by [DayCards] and [TodayLoading] so the skeleton and the
 * loaded cards start at the same height.
 */
@Composable
internal fun dayListPadding(): PaddingValues = PaddingValues(
    start = SaltboardSpacing.gutter,
    end = SaltboardSpacing.gutter,
    top = DAY_LIST_TOP,
    bottom = SaltboardSpacing.l,
).withTranslucentChrome()

/**
 * Space between the top bar and the attribution line: the wavy refresh bar runs in it and never
 * covers the age of the data (Week and Month: the list's own padding).
 */
private val DAY_LIST_TOP = SaltboardSpacing.m
