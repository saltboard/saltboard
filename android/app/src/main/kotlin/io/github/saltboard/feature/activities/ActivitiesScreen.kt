// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.LocalAppClock
import io.github.saltboard.core.ui.art.SurferOutlinedIcon
import io.github.saltboard.core.ui.components.DataSourceLine
import io.github.saltboard.core.ui.components.RefreshMessages
import io.github.saltboard.core.ui.components.SaltboardMainTopBar
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardStateView
import io.github.saltboard.core.ui.components.rememberTopBarScroll
import io.github.saltboard.core.ui.components.stateIcon
import io.github.saltboard.core.ui.fullScreenMessageRes
import io.github.saltboard.core.ui.haptics.choosing
import io.github.saltboard.core.ui.rememberSourceStatus
import io.github.saltboard.core.ui.session.SessionNotices
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.translucent.LocalTranslucentChrome
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.di.saltboardViewModel

/**
 * ACTIVITIES (docs/ux-activities.md): newest first, a chip per sport, the months with their totals,
 * a row in the colour of its sport for each activity; infinite paging and pull-to-refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivitiesScreen(
    onOpenActivity: (Long) -> Unit,
    onOpenJoined: (Long) -> Unit,
    filter: ActivityFilter? = null,
    onBack: (() -> Unit)? = null,
) {
    // A filtered list (from Trends) is pushed with a back arrow and its own ViewModel;
    // the tab (filter == null) starts with the last filter of the session, seeded from the stored
    // one (docs/ux-period-navigation.md 6).
    val viewModel = saltboardViewModel(key = filter?.let { "activities-$it" }) {
        ActivitiesViewModel(
            it.repository,
            it.activityIndex,
            it.outings,
            filter,
            storeFilter = { f ->
                it.preferences.setActivitiesFilter(ActivityFilterPersistence.encode(f))
            },
            clock = it.clock,
            compute = it.dispatchers.compute,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Back in the foreground / tab shown: new activities once the list is stale (cache policy).
    AutoRefreshEffect(onRefreshIfStale = viewModel::refreshIfStale)
    var openSheet by rememberSaveable { mutableStateOf<FilterSheet?>(null) }
    var customRange by rememberSaveable { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val retry = stringResource(R.string.action_retry)
    val edits = viewModel.sessionEdits
    val notice by edits.notice.collectAsStateWithLifecycle()
    SessionNotices(notice, snackbar, edits::undo, edits::noticeShown, onOpenJoined)
    val listState = rememberLazyListState()
    val listActions = remember(viewModel, onOpenActivity, onOpenJoined) {
        ListActions(onOpenActivity, onOpenJoined, edits::join, edits::keepApart)
    }
    val filterActions = remember(viewModel) {
        FilterActions(
            open = { openSheet = it },
            showSport = viewModel::showSport,
            clearAll = viewModel::clearAll,
        )
    }

    // Another choice is another list: it starts at the top, with its totals.
    var shownFilter by remember { mutableStateOf(state.filter) }
    LaunchedEffect(state.filter) {
        if (shownFilter != state.filter) {
            shownFilter = state.filter
            listState.scrollToItem(0)
        }
    }

    // Load the next page when the last visible row is within 5 of the end.
    val nearEnd by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 5
        }
    }
    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd) viewModel.loadMore() }

    val topBarScroll = rememberTopBarScroll()
    // A user pull (or a tap on the attribution line) shows the pull-to-refresh indicator only; an
    // automatic refresh shows the wavy bar.
    var userPull by remember { mutableStateOf(false) }
    LaunchedEffect(state.isRefreshing, userPull) { if (!state.isRefreshing) userPull = false }
    val userRefresh = {
        userPull = true
        viewModel.refresh()
    }
    RefreshMessages(
        error = state.error,
        offline = state.offline,
        explained = state.items.isEmpty(),
        snackbar = snackbar,
        onRetry = userRefresh,
    )

    Scaffold(
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardMainTopBar(
                title = stringResource(R.string.activities_title),
                subtitle = stringResource(R.string.activities_newest_first),
                onBack = onBack,
                scroll = topBarScroll,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            // Translucent bars: the filter row stays below the top bar; only the list runs under
            // the tab bar.
            val chrome = LocalTranslucentChrome.current
            Column(Modifier.fillMaxSize().padding(top = chrome.top)) {
                CompositionLocalProvider(LocalTranslucentChrome provides chrome.copy(top = 0.dp)) {
                    // Data-source attribution right under the title, outside the list: the same
                    // place whether the list loads, failed, is empty or shows its totals line
                    // (Garmin API Brand Guidelines, #191).
                    // Tight above the chips (they keep their own touch margin): about 20 dp in all.
                    val status = rememberSourceStatus(
                        state.updatedAtMillis,
                        state.offline,
                        refreshing = state.isRefreshing || state.revalidating,
                    )
                    DataSourceLine(
                        // Without a row there is no saved data to speak of.
                        status.takeUnless { state.items.isEmpty() },
                        onRefresh = userRefresh,
                        Modifier.padding(
                            start = SaltboardSpacing.gutter,
                            end = SaltboardSpacing.gutter,
                            top = SaltboardSpacing.xxs,
                        ),
                    )
                    ActivityFilterBar(
                        filter = state.filter,
                        facets = state.facets,
                        actions = filterActions,
                    )
                    SaltboardPullToRefreshBox(
                        isRefreshing = state.isRefreshing && userPull,
                        onRefresh = userRefresh,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        topBarScroll = topBarScroll,
                    ) {
                        when {
                            state.isLoading && state.items.isEmpty() && state.error == null ->
                                ActivityListSkeleton()

                            // The rows are built a moment after the first activities arrive.
                            state.items.isNotEmpty() && state.sections.isEmpty() ->
                                ActivityListSkeleton()

                            state.items.isEmpty() && state.error != null -> ScrollableState {
                                val error = state.error
                                SaltboardStateView(
                                    icon = error.stateIcon(),
                                    text = stringResource(
                                        error?.fullScreenMessageRes()
                                            ?: R.string.error_refresh_failed,
                                    ),
                                    actionLabel = retry,
                                    onAction = viewModel::refresh,
                                )
                            }

                            state.items.isEmpty() -> ScrollableState {
                                if (state.filter.isEmpty) {
                                    SaltboardStateView(
                                        icon = SurferOutlinedIcon,
                                        text = stringResource(R.string.activities_empty),
                                        postcard = true,
                                    )
                                } else {
                                    SaltboardStateView(
                                        icon = Icons.Outlined.FilterAltOff,
                                        text = stringResource(R.string.activities_filter_empty),
                                        actionLabel = stringResource(
                                            R.string.act_filter_clear_filters,
                                        ),
                                        onAction = choosing(action = viewModel::clearAll),
                                        postcard = true,
                                    )
                                }
                            }

                            else -> ActivityList(
                                state = state,
                                listState = listState,
                                padding = PaddingValues(0.dp).withTranslucentChrome(),
                                actions = listActions,
                            )
                        }
                        SaltboardRefreshBar(
                            visible = (state.isRefreshing && !userPull) || state.revalidating,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }
            }
        }
    }

    when (openSheet) {
        FilterSheet.Sports -> SportsFilterSheet(
            filter = state.filter,
            facets = state.facets,
            onToggleGroup = viewModel::toggleGroup,
            onToggleType = viewModel::toggleType,
            onClear = viewModel::clearTypes,
            onDismiss = { openSheet = null },
        )

        FilterSheet.Period -> PeriodFilterSheet(
            filter = state.filter,
            facets = state.facets,
            onPick = viewModel::setPeriod,
            onCustom = { customRange = true },
            onDismiss = { openSheet = null },
        )

        null -> Unit
    }
    if (customRange) {
        CustomRangeDialog(
            current = (state.filter.period as? ActivityPeriod.Custom)?.dates,
            minYear = state.facets?.years?.minOfOrNull { it.year }
                ?: LocalAppClock.current.today().year,
            onPick = { range ->
                customRange = false
                viewModel.setPeriod(ActivityPeriod.Custom(range))
            },
            onDismiss = { customRange = false },
        )
    }
}

/** Centered state view inside a scrollable container, so pull-to-refresh still works. */
@Composable
private fun ScrollableState(content: @Composable () -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(0.dp).withTranslucentChrome(),
    ) {
        item {
            Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) { content() }
        }
    }
}
