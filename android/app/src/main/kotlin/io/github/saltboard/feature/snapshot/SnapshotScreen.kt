// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.snapshot

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardTopAppBar
import io.github.saltboard.core.ui.glass.SaltboardScreenContent
import io.github.saltboard.core.ui.glass.saltboardScaffoldInsets
import io.github.saltboard.core.ui.glass.saltboardSheetContainerColor
import io.github.saltboard.core.ui.glass.saltboardSheetShape
import io.github.saltboard.core.ui.glass.withGlassChrome
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.data.repository.SnapshotRepository
import java.time.LocalDate

/**
 * The Snapshot tab (docs/ux-snapshot-tab.md §1): where the slow signals are now and which
 * way they move against the user's own usual. Not date-scoped: no ‹ ›, no period title. Order:
 * attribution, window toggle, Fitness, Sleep, Recovery, Weight, footer.
 *
 * @param onOpenMetric opens a metric's detail ending today: 1Y for Months, 90D for Weeks.
 * @param reselectSignal bumps when the tab is tapped again: scroll back to the top.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnapshotScreen(
    onOpenSettings: () -> Unit,
    onOpenMetric: (DetailMetric, LocalDate, DetailRange) -> Unit = { _, _, _ -> },
    reselectSignal: Int = 0,
) {
    val viewModel = saltboardViewModel(key = "snapshot") {
        SnapshotViewModel(
            snapshots = SnapshotRepository(it.repository),
            windowFlow = it.preferences.snapshotWindow,
            showWeight = it.preferences.showWeight,
            saveWindow = it.preferences::setSnapshotWindow,
            conditions = it.prefetchConditions,
            compute = it.dispatchers.compute,
        )
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    VisibilityEffect(onVisible = viewModel::onVisible, onHidden = viewModel::onHidden)
    val snackbar = remember { SnackbarHostState() }
    val errorText = state.error?.let { stringResource(it.messageRes()) }
    val retry = stringResource(R.string.action_retry)
    LaunchedEffect(state.error) {
        if (errorText != null && state.model != null) {
            val result = snackbar.showSnackbar(errorText, actionLabel = retry)
            if (result == SnackbarResult.ActionPerformed) viewModel.refresh()
        }
    }
    val listState = rememberLazyListState()
    var handledReselect by rememberSaveable { mutableIntStateOf(reselectSignal) }
    LaunchedEffect(reselectSignal) {
        if (reselectSignal == handledReselect) return@LaunchedEffect
        handledReselect = reselectSignal
        listState.animateScrollToItem(0)
    }
    var userPull by remember { mutableStateOf(false) }
    LaunchedEffect(state.isRefreshing) { if (!state.isRefreshing) userPull = false }
    var showInfo by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val today = LocalDate.now()
    val range = if (state.window == SnapshotWindow.WEEKS) DetailRange.D90 else DetailRange.Y1
    val open: OpenMetric = { metric -> onOpenMetric(metric, today, range) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = saltboardScaffoldInsets(),
        topBar = {
            SaltboardTopAppBar(
                title = stringResource(R.string.nav_snapshot),
                onSettings = onOpenSettings,
                scrollBehavior = scrollBehavior,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        SaltboardScreenContent(padding) {
            SaltboardPullToRefreshBox(
                isRefreshing = state.isRefreshing && userPull,
                onRefresh = {
                    userPull = true
                    viewModel.refresh()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(SaltboardSpacing.gutter).withGlassChrome(),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
                ) {
                    item(key = "source") { GarminSourceLabel() }
                    item(key = "window") { WindowToggle(state.window, viewModel::selectWindow) }
                    val model = state.model
                    if (model == null || model.allLoading) {
                        // Every card is loading: one TalkBack node for the screen.
                        item(key = "loading") {
                            SnapshotLoading(state.window, state.showWeight, today)
                        }
                    } else {
                        val retry = { card: SnapshotCardKind -> viewModel.retry(card) }
                        item(key = "fitness") {
                            SnapshotFitnessCard(model, today, open) {
                                retry(SnapshotCardKind.FITNESS)
                            }
                        }
                        item(key = "sleep") {
                            SnapshotSleepCard(model, today, open) { retry(SnapshotCardKind.SLEEP) }
                        }
                        item(key = "recovery") {
                            SnapshotRecoveryCard(
                                model,
                                today,
                                open,
                                onInfo = { showInfo = true },
                                onRetry = { retry(SnapshotCardKind.RECOVERY) },
                            )
                        }
                        item(key = "weight") {
                            SnapshotWeightCard(
                                model,
                                today,
                                open,
                                onAddWeighIn = { openGarminConnectApp(context) },
                                onRetry = { retry(SnapshotCardKind.WEIGHT) },
                            )
                        }
                        item(key = "footer") {
                            Text(
                                stringResource(R.string.trends_footer),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.fillMaxWidth().padding(
                                    vertical = SaltboardSpacing.s,
                                ),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
    if (showInfo) RecoveryInfoSheet { showInfo = false }
}

/**
 * Every card's skeleton, read by TalkBack as one node, "Loading snapshot", until a card has data
 * (docs/ux-empty-states.md §2); then each loading card is its own node.
 */
@Composable
internal fun SnapshotLoading(window: SnapshotWindow, showWeight: Boolean, today: LocalDate) {
    val loading = stringResource(R.string.snapshot_loading)
    val model = SnapshotSamples.loading(window, showWeight)
    Column(
        Modifier.clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.cardGap),
    ) {
        SnapshotFitnessCard(model, today, null) {}
        SnapshotSleepCard(model, today, null) {}
        SnapshotRecoveryCard(model, today, null, onInfo = {}, onRetry = {})
        SnapshotWeightCard(model, today, null, onAddWeighIn = {}, onRetry = {})
    }
}

/**
 * `Weeks · Months` (M3E connected button group, single select): every card changes at once and the
 * choice is remembered. TalkBack: "Window, Months, selected".
 */
@Composable
private fun WindowToggle(selected: SnapshotWindow, onSelect: (SnapshotWindow) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val group = stringResource(R.string.snapshot_window)
    Row(
        Modifier.fillMaxWidth().selectableGroup().semantics { contentDescription = group },
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        SnapshotWindow.entries.forEachIndexed { i, window ->
            val checked = window == selected
            val label = stringResource(
                if (window ==
                    SnapshotWindow.WEEKS
                ) {
                    R.string.snapshot_weeks
                } else {
                    R.string.snapshot_months
                },
            )
            ToggleButton(
                checked = checked,
                onCheckedChange = {
                    if (!checked) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        onSelect(window)
                    }
                },
                shapes = if (i == 0) {
                    ButtonGroupDefaults.connectedLeadingButtonShapes()
                } else {
                    ButtonGroupDefaults.connectedTrailingButtonShapes()
                },
                modifier = Modifier.weight(1f).semantics {
                    role = Role.RadioButton
                    this.selected = checked
                },
            ) {
                Text(label)
            }
        }
    }
}

/** Neutral causes of a raised resting HR and the footer; no thresholded doctor prompt (§D.3 X7). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecoveryInfoSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = saltboardSheetShape(),
        containerColor = saltboardSheetContainerColor(),
    ) {
        Column(
            Modifier.padding(horizontal = SaltboardSpacing.l).padding(bottom = SaltboardSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            Text(
                stringResource(R.string.snapshot_recovery_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.snapshot_rhr_info),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(R.string.snapshot_hrv_info),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                stringResource(R.string.trends_footer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
